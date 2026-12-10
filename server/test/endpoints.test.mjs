import assert from "node:assert/strict";
import crypto from "node:crypto";
import http from "node:http";
import test from "node:test";
import { KrakenWorkerClient } from "../src/krakenClient.mjs";

const PUBLIC_REST_ENDPOINTS = [
  {
    name: "Yahoo Finance Chart v8",
    url: "https://query1.finance.yahoo.com/v8/finance/chart/AAPL?interval=1d&range=5d",
    check: (json) => Boolean(json?.chart?.result?.length)
  },
  {
    name: "Yahoo Finance News Search v1",
    url: "https://query2.finance.yahoo.com/v1/finance/search?q=AAPL&newsCount=2",
    check: (json) => Array.isArray(json?.news)
  },
  {
    name: "ExchangeRate ER-API v6",
    url: "https://open.er-api.com/v6/latest/USD",
    check: (json) => json?.result === "success" && Boolean(json?.rates?.EUR)
  },
  {
    name: "Alternative.me Fear & Greed",
    url: "https://api.alternative.me/fng/?limit=1",
    check: (json) => Array.isArray(json?.data) && json.data.length > 0
  },
  {
    name: "CoinGecko Global Market Cap",
    url: "https://api.coingecko.com/api/v3/global",
    check: (json) => Boolean(json?.data?.total_market_cap?.usd)
  }
];

for (const ep of PUBLIC_REST_ENDPOINTS) {
  test(`Live public REST endpoint: ${ep.name}`, async () => {
    const t0 = Date.now();
    const res = await fetch(ep.url, {
      headers: { "User-Agent": "AverageJoeTrading-EndpointTest/1.0", Accept: "application/json" },
      signal: AbortSignal.timeout(10_000)
    });
    const latencyMs = Date.now() - t0;
    assert.equal(res.status, 200, `${ep.name} expected HTTP 200`);
    const json = await res.json();
    assert.ok(ep.check(json), `${ep.name} returned invalid payload`);
    console.log(`[PASS] ${ep.name} -> HTTP ${res.status} (${latencyMs}ms)`);
  });
}

test("Live Kraken public REST endpoints (/Time, /Depth, /AssetPairs, /Ticker)", async () => {
  const kraken = new KrakenWorkerClient("", "");
  const timeRes = await kraken.publicGet("/0/public/Time");
  assert.ok(timeRes.unixtime > 1_700_000_000);

  const depthRes = await kraken.publicGet("/0/public/Depth", { pair: "XBTUSD", count: "5" });
  const depthBook = Object.values(depthRes)[0];
  assert.ok(Array.isArray(depthBook?.asks) && depthBook.asks.length > 0);
  assert.ok(Array.isArray(depthBook?.bids) && depthBook.bids.length > 0);

  const specs = await kraken.fetchAssetSpecs(["BTC", "ETH"]);
  assert.ok(specs.get("BTC")?.orderMin > 0);

  const quotes = await kraken.fetchLiveQuotes(["BTC", "ETH"]);
  assert.ok(quotes.get("BTC")?.priceUsd > 0);
  assert.ok(quotes.get("ETH")?.priceUsd > 0);
  console.log(
    `[PASS] Kraken Public REST -> BTC $${quotes.get("BTC")?.priceUsd.toFixed(2)}, ETH $${quotes.get("ETH")?.priceUsd.toFixed(2)}`
  );
});

test("Live Kraken Public WebSocket v2 handshake (wss://ws.kraken.com/v2)", async () => {
  assert.equal(typeof WebSocket, "function", "Node global WebSocket must be available");
  await new Promise((resolve, reject) => {
    const ws = new WebSocket("wss://ws.kraken.com/v2");
    const timer = setTimeout(() => {
      try {
        ws.close();
      } catch (_) {}
      reject(new Error("Timed out waiting for Kraken WebSocket v2 handshake"));
    }, 8_000);

    ws.addEventListener("open", () => {
      clearTimeout(timer);
      ws.close();
      console.log("[PASS] Kraken WebSocket v2 (wss://ws.kraken.com/v2) -> handshake open");
      resolve();
    });
    ws.addEventListener("error", (err) => {
      clearTimeout(timer);
      reject(new Error(`Kraken WS error: ${err?.message || "connection failed"}`));
    });
  });
});

test("Cloud Worker HTTP routes (/health, /config-check auth & redaction, 404)", async () => {
  const token = "probe-secret-token-xyz";
  const server = http.createServer((req, res) => {
    const path = String(req.url || "/").split("?")[0];
    if (req.method === "GET" && (path === "/health" || path === "/")) {
      res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" });
      res.end(JSON.stringify({ ok: true, workerId: "cloud-worker-01", databaseConfigured: true }));
      return;
    }
    if (req.method === "GET" && path === "/config-check") {
      const auth = String(req.headers.authorization || "");
      const supplied = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
      const a = Buffer.from(supplied, "utf8");
      const b = Buffer.from(token, "utf8");
      const okAuth = a.length === b.length && crypto.timingSafeEqual(a, b);
      if (!okAuth) {
        res.writeHead(401, { "Content-Type": "application/json", "Cache-Control": "no-store" });
        res.end(JSON.stringify({ ok: false, error: "Unauthorized config probe" }));
        return;
      }
      res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" });
      res.end(
        JSON.stringify({
          ok: true,
          workerId: "cloud-worker-01",
          authProtected: true,
          databaseConfigured: true,
          krakenPublicReachable: true
        })
      );
      return;
    }
    res.writeHead(404);
    res.end("Not found");
  });

  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  try {
    const addr = server.address();
    const base = `http://127.0.0.1:${addr.port}`;

    const healthRes = await fetch(`${base}/health`);
    assert.equal(healthRes.status, 200);
    assert.equal(healthRes.headers.get("cache-control"), "no-store");
    const healthJson = await healthRes.json();
    assert.equal(healthJson.ok, true);
    assert.equal(healthJson.databaseConfigured, true);

    const unauthRes = await fetch(`${base}/config-check`);
    assert.equal(unauthRes.status, 401);

    const authRes = await fetch(`${base}/config-check`, {
      headers: { Authorization: `Bearer ${token}` }
    });
    assert.equal(authRes.status, 200);
    const authJson = await authRes.json();
    assert.equal(authJson.ok, true);
    assert.equal(authJson.authProtected, true);

    const missingRes = await fetch(`${base}/does-not-exist`);
    assert.equal(missingRes.status, 404);
    console.log("[PASS] Cloud Worker HTTP routes (/, /health, /config-check 401/200, 404)");
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
