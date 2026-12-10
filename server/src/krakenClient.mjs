import crypto from "node:crypto";

const KRAKEN_BASE_URL = "https://api.kraken.com";

export const SYMBOL_TO_KRAKEN_PAIR = {
  BTC: "XBTUSD",
  ETH: "ETHUSD",
  SOL: "SOLUSD",
  XRP: "XRPUSD",
  ADA: "ADAUSD",
  DOGE: "DOGEUSD",
  AVAX: "AVAXUSD",
  LINK: "LINKUSD",
  DOT: "DOTUSD",
  LTC: "LTCUSD",
  BCH: "BCHUSD",
  UNI: "UNIUSD",
  AAVE: "AAVEUSD",
  ATOM: "ATOMUSD",
  NEAR: "NEARUSD",
  XLM: "XLMUSD",
  ALGO: "ALGOUSD",
  FIL: "FILUSD",
  ICP: "ICPUSD",
  MATIC: "POLUSD"
};

export function normalizeSpotAsset(rawAsset) {
  if (!rawAsset || typeof rawAsset !== "string") return null;
  const upper = rawAsset.toUpperCase();
  if (
    upper.includes(".") ||
    upper.endsWith("2") ||
    upper.endsWith(".S") ||
    upper.endsWith(".F") ||
    upper.endsWith(".HOLD") ||
    upper.endsWith(".M")
  ) {
    return null;
  }
  const aliasMap = {
    ZUSD: "USD",
    USD: "USD",
    ZEUR: "EUR",
    EUR: "EUR",
    ZGBP: "GBP",
    GBP: "GBP",
    ZJPY: "JPY",
    JPY: "JPY",
    ZCAD: "CAD",
    CAD: "CAD",
    XXBT: "BTC",
    XBT: "BTC",
    XETH: "ETH",
    XXRP: "XRP",
    XLTC: "LTC",
    XXLM: "XLM",
    XXDG: "DOGE",
    XDG: "DOGE"
  };
  if (aliasMap[upper]) return aliasMap[upper];
  if (upper.length === 4 && (upper.startsWith("X") || upper.startsWith("Z"))) {
    return upper.slice(1);
  }
  return upper;
}

export class KrakenWorkerClient {
  constructor(apiKey, apiSecret) {
    this.apiKey = (apiKey || "").trim();
    this.apiSecret = (apiSecret || "").trim();
    this.lastNonce = 0n;
    // Strict FIFO async mutex so no two private Kraken requests collide on nonce
    this.privateChain = Promise.resolve();
    this.pairSpecsCache = new Map();
  }

  hasCredentials() {
    return this.apiKey.length > 0 && this.apiSecret.length > 0;
  }

  nextNonce() {
    const nowMicros = BigInt(Date.now()) * 1000n;
    this.lastNonce = nowMicros > this.lastNonce ? nowMicros : this.lastNonce + 1n;
    return this.lastNonce.toString();
  }

  signPrivatePath(apiPath, nonce, postBody) {
    const secretBuffer = Buffer.from(this.apiSecret, "base64");
    const sha256 = crypto.createHash("sha256").update(nonce + postBody, "utf8").digest();
    const message = Buffer.concat([Buffer.from(apiPath, "utf8"), sha256]);
    return crypto.createHmac("sha512", secretBuffer).update(message).digest("base64");
  }

  enqueuePrivate(taskFn) {
    const run = this.privateChain.then(taskFn, taskFn);
    this.privateChain = run.catch(() => {});
    return run;
  }

  async publicGet(path, params = {}) {
    const query = new URLSearchParams(params).toString();
    const url = `${KRAKEN_BASE_URL}${path}${query ? `?${query}` : ""}`;
    const res = await fetch(url, { method: "GET" });
    if (!res.ok) {
      throw new Error(`Kraken public HTTP ${res.status} on ${path}`);
    }
    const json = await res.json();
    if (Array.isArray(json.error) && json.error.length > 0) {
      throw new Error(`Kraken public API error: ${json.error.join("; ")}`);
    }
    return json.result || {};
  }

  async privatePost(path, params = {}) {
    if (!this.hasCredentials()) {
      throw new Error("KRAKEN_API_KEY / KRAKEN_API_SECRET not set");
    }
    return this.enqueuePrivate(async () => {
      const nonce = this.nextNonce();
      const form = new URLSearchParams({ nonce, ...params }).toString();
      const signature = this.signPrivatePath(path, nonce, form);
      const res = await fetch(`${KRAKEN_BASE_URL}${path}`, {
        method: "POST",
        headers: {
          "API-Key": this.apiKey,
          "API-Sign": signature,
          "Content-Type": "application/x-www-form-urlencoded; charset=utf-8"
        },
        body: form
      });
      if (!res.ok) {
        throw new Error(`Kraken private HTTP ${res.status} on ${path}`);
      }
      const json = await res.json();
      if (Array.isArray(json.error) && json.error.length > 0) {
        throw new Error(`Kraken private error: ${json.error.join("; ")}`);
      }
      return json.result || {};
    });
  }

  async fetchAssetSpecs(symbols) {
    const pairs = symbols
      .map((s) => SYMBOL_TO_KRAKEN_PAIR[s])
      .filter(Boolean);
    if (pairs.length === 0) return this.pairSpecsCache;
    const result = await this.publicGet("/0/public/AssetPairs", {
      pair: pairs.join(",")
    });
    for (const [sym, krakenPair] of Object.entries(SYMBOL_TO_KRAKEN_PAIR)) {
      const entry =
        result[krakenPair] ||
        Object.values(result).find(
          (v) => v?.altname === krakenPair || v?.wsname?.replace("/", "") === krakenPair
        );
      if (entry) {
        this.pairSpecsCache.set(sym, {
          pairName: entry.altname || krakenPair,
          orderMin: Number(entry.ordermin || 0),
          costMin: Number(entry.costmin || 0),
          lotDecimals: Number(entry.lot_decimals ?? 8)
        });
      }
    }
    return this.pairSpecsCache;
  }

  async fetchLiveQuotes(symbols) {
    const pairs = symbols
      .map((s) => SYMBOL_TO_KRAKEN_PAIR[s])
      .filter(Boolean);
    if (pairs.length === 0) return new Map();
    const result = await this.publicGet("/0/public/Ticker", {
      pair: pairs.join(",")
    });
    const quotes = new Map();
    for (const sym of symbols) {
      const target = SYMBOL_TO_KRAKEN_PAIR[sym];
      if (!target) continue;
      const ticker =
        result[target] ||
        Object.entries(result).find(([k]) => k.includes(sym === "BTC" ? "XBT" : sym))?.[1];
      if (!ticker) continue;
      const last = Number(ticker.c?.[0] || 0);
      const ask = Number(ticker.a?.[0] || last);
      const bid = Number(ticker.b?.[0] || last);
      const open = Number(ticker.o || last);
      const vwap = Number(ticker.p?.[1] || last);
      const volume24h = Number(ticker.v?.[1] || 0);
      const changePct = open > 0 ? ((last - open) / open) * 100 : 0;
      quotes.set(sym, {
        symbol: sym,
        priceUsd: last,
        askPriceUsd: ask,
        bidPriceUsd: bid,
        vwap24hUsd: vwap,
        volume24h,
        change24hPct: changePct
      });
    }
    return quotes;
  }

  async fetchLiveSpotBalances() {
    const raw = await this.privatePost("/0/private/Balance");
    const spot = {};
    for (const [assetKey, qtyStr] of Object.entries(raw)) {
      const normalized = normalizeSpotAsset(assetKey);
      if (!normalized) continue;
      const qty = Number(qtyStr || 0);
      if (Number.isFinite(qty) && qty > 0) {
        spot[normalized] = (spot[normalized] || 0) + qty;
      }
    }
    return spot;
  }

  formatVolume(units, lotDecimals = 8) {
    const factor = 10 ** Math.max(0, Math.min(8, lotDecimals));
    const rounded = Math.floor(units * factor) / factor;
    return rounded.toFixed(Math.max(0, Math.min(8, lotDecimals))).replace(/\.?0+$/, "");
  }

  async placeMarketOrder({ symbol, side, units, lotDecimals = 8 }) {
    const pair = SYMBOL_TO_KRAKEN_PAIR[symbol];
    if (!pair) {
      throw new Error(`Unsupported Kraken pair for ${symbol}`);
    }
    const volume = this.formatVolume(units, lotDecimals);
    const res = await this.privatePost("/0/private/AddOrder", {
      pair,
      type: side.toLowerCase(), // "buy" or "sell"
      ordertype: "market",
      volume
    });
    const txId = Array.isArray(res.txid) && res.txid.length > 0 ? String(res.txid[0]) : "";
    const descr = res.descr?.order ? String(res.descr.order) : `${side} ${volume} ${pair}`;
    return { txId, descr, executedVolume: Number(volume) };
  }
}
