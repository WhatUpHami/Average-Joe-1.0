import crypto from "node:crypto";
import http from "node:http";
import { initializeApp, applicationDefault, cert } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { KrakenWorkerClient, SYMBOL_TO_KRAKEN_PAIR } from "./krakenClient.mjs";

const PROJECT_ID = (process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0644203804").trim();
const DATABASE_ID = (
  process.env.FIRESTORE_DATABASE_ID || "ai-studio-android-alphanod-3a6b579f-99b0-4fc8-8ce7-482e97027eae"
).trim();
const TARGET_USER_UID = (process.env.TARGET_USER_UID || "").trim();
const WORKER_ID = (process.env.WORKER_ID || "cloud-worker-01").trim();
const POLL_INTERVAL_MS = Math.max(5000, Number(process.env.POLL_INTERVAL_MS || 15000));
const CONFIG_CHECK_TOKEN = (process.env.CONFIG_CHECK_TOKEN || "").trim();
const PORT = Number(process.env.PORT || 8080);

if (!TARGET_USER_UID) {
  console.error("FATAL: TARGET_USER_UID env var is required so the worker knows which account to manage.");
  process.exit(1);
}

let credential;
if (process.env.FIREBASE_SERVICE_ACCOUNT_JSON && process.env.FIREBASE_SERVICE_ACCOUNT_JSON.trim().startsWith("{")) {
  credential = cert(JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON));
} else {
  credential = applicationDefault();
}

const firebaseApp = initializeApp({
  credential,
  projectId: PROJECT_ID
});

// Explicitly target the named Firestore database used by the Android app
const db = getFirestore(firebaseApp, DATABASE_ID);
const kraken = new KrakenWorkerClient(process.env.KRAKEN_API_KEY, process.env.KRAKEN_API_SECRET);

let lastTickStatus = "STARTING";
let lastTickEpochMs = 0;
let lastError = "";
let cycleInProgress = false;
let cachedConfigReport = null;
let cachedConfigReportAtMs = 0;

function formatUtcLabel(date = new Date()) {
  const pad = (n) => String(n).padStart(2, "0");
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())} ${pad(
    date.getUTCHours()
  )}:${pad(date.getUTCMinutes())}:${pad(date.getUTCSeconds())}`;
}

function round2(v) {
  return Math.round(v * 100) / 100;
}

function round4(v) {
  return Math.round(v * 10000) / 10000;
}

function computeSlippage(action, expectedPriceUsd, executedPriceUsd, quantity) {
  if (expectedPriceUsd <= 0 || executedPriceUsd <= 0 || quantity <= 0) {
    return { slippagePct: 0, slippageUsd: 0 };
  }
  const isBuy = String(action).toUpperCase().includes("BUY");
  const delta = isBuy ? executedPriceUsd - expectedPriceUsd : expectedPriceUsd - executedPriceUsd;
  const pct = Math.max(-99, Math.min(99, (delta / expectedPriceUsd) * 100));
  const usd = Math.max(-10_000_000, Math.min(10_000_000, delta * quantity));
  return {
    slippagePct: round4(pct),
    slippageUsd: round4(usd)
  };
}

function evaluateSpreadCircuitBreaker({
  symbol,
  side,
  bidPriceUsd,
  askPriceUsd,
  referencePriceUsd,
  maxSlippageBps = 35,
  limitFallbackEnabled = true
}) {
  const ceilingBps = Math.min(500, Math.max(1, Number(maxSlippageBps || 35)));
  const bid = Number(bidPriceUsd || 0);
  const ask = Number(askPriceUsd || 0);
  const refPx = Number(referencePriceUsd || 0);
  const mid = (bid + ask) / 2;
  const spreadBps = bid > 0 && ask > bid && mid > 0 ? round2(((ask - bid) / mid) * 10_000) : 0;
  const isBuy = String(side).toUpperCase().includes("BUY");
  const recommendedLimitPriceUsd = isBuy
    ? bid > 0
      ? bid
      : refPx * (1 - ceilingBps / 20_000)
    : ask > 0
      ? ask
      : refPx * (1 + ceilingBps / 20_000);

  if (spreadBps <= ceilingBps) {
    return { tripped: false, spreadBps, ceilingBps, fallbackAction: "PASS", recommendedLimitPriceUsd };
  }
  const fallbackAction = limitFallbackEnabled && recommendedLimitPriceUsd > 0 ? "LIMIT_FALLBACK" : "BLOCKED";
  return {
    tripped: true,
    spreadBps,
    ceilingBps,
    fallbackAction,
    recommendedLimitPriceUsd,
    reason:
      fallbackAction === "LIMIT_FALLBACK"
        ? `Cloud Spread Circuit Breaker (${symbol}): ${spreadBps.toFixed(1)} bps > ${ceilingBps.toFixed(0)} bps ceiling. Resting LIMIT @ $${recommendedLimitPriceUsd.toFixed(4)}.`
        : `Cloud Spread Circuit Breaker (${symbol}): ${spreadBps.toFixed(1)} bps > ${ceilingBps.toFixed(0)} bps ceiling. Order blocked.`
  };
}

async function maybeCaptureCloudDailySnapshot({ userRef, account, availableUsd, positionsBySymbol, quotes }) {
  const now = new Date();
  const todayUtc = now.toISOString().slice(0, 10);
  const shouldRun =
    account.lastDailySnapshotDate !== todayUtc &&
    (now.getUTCHours() >= 21 || !account.lastDailySnapshotDate);
  if (!shouldRun) return;

  let holdingsUsd = 0;
  let unrealizedLossesUsd = 0;
  for (const [sym, pos] of positionsBySymbol.entries()) {
    const qty = Number(pos.quantity || 0);
    if (qty <= 0) continue;
    const entryPx = Number(pos.entryPriceUsd || 0);
    const curPx = quotes.get(sym)?.priceUsd || entryPx;
    if (curPx > 0) {
      holdingsUsd += qty * curPx;
      if (entryPx > 0) {
        const pnl = (curPx - entryPx) * qty;
        if (pnl < -0.01) unrealizedLossesUsd += pnl;
      }
    }
  }

  const tradesSnap = await userRef.collection("trades").orderBy("createdAt", "desc").limit(250).get();
  let realizedGains = 0;
  let netRealizedPnlUsd = 0;
  for (const doc of tradesSnap.docs) {
    const tr = doc.data();
    if (String(tr.action || "").toUpperCase() !== "SELL") continue;
    const r = Number(tr.realizedPnlUsd || 0);
    netRealizedPnlUsd += r;
    if (r >= 0) realizedGains += r;
  }
  const offsetBase = realizedGains > 0 ? Math.min(realizedGains, Math.abs(unrealizedLossesUsd)) : Math.abs(unrealizedLossesUsd);
  const estSavings = round2(offsetBase * 0.24);
  const totalEquityUsd = round2(availableUsd + holdingsUsd);
  const timeLabel = formatUtcLabel(now);

  await userRef.collection("equity").add({
    userId: TARGET_USER_UID,
    equityUsd: totalEquityUsd,
    cashUsd: round2(availableUsd),
    holdingsUsd: round2(holdingsUsd),
    timeLabel: `EOD ${todayUtc} (CLOUD)`,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  });

  await userRef.set(
    {
      lastDailySnapshotDate: todayUtc,
      lastDailySnapshotEpochMs: now.getTime(),
      lastDailySnapshotSource: "CLOUD_WORKER",
      lastRealizedGainsYtdUsd: round2(netRealizedPnlUsd),
      lastUnrealizedLossesUsd: round2(unrealizedLossesUsd),
      updatedAt: FieldValue.serverTimestamp()
    },
    { merge: true }
  );

  await appendAuditLog(userRef, {
    eventType: "DAILY_SNAPSHOT",
    actor: "CLOUD_WORKER",
    symbol: "EOD",
    summary: `Cloud EOD Equity $${totalEquityUsd.toFixed(2)} • Harvestable $${round2(unrealizedLossesUsd).toFixed(2)}`,
    detail: `Net Realized $${round2(netRealizedPnlUsd).toFixed(2)} • Est. 24% Tax Offset $${estSavings.toFixed(2)}`,
    timeLabel
  });
}

function computeAuditHash({ prevHash, userId, actor, eventType, symbol, summary, exchangeTxId, timeLabel }) {
  const canonical = [
    prevHash || "GENESIS",
    userId,
    actor,
    eventType,
    symbol,
    summary,
    exchangeTxId,
    timeLabel
  ].join("|");
  return crypto.createHash("sha256").update(canonical, "utf8").digest("hex").slice(0, 24);
}

async function getLatestAuditHash(userRef) {
  const snap = await userRef.collection("auditLogs").orderBy("createdAt", "desc").limit(1).get();
  if (snap.empty) return "GENESIS";
  return snap.docs[0].data()?.entryHash || "GENESIS";
}

async function appendAuditLog(userRef, payload) {
  const prevHash = await getLatestAuditHash(userRef);
  const timeLabel = payload.timeLabel || formatUtcLabel();
  const entryHash = computeAuditHash({
    prevHash,
    userId: TARGET_USER_UID,
    actor: payload.actor || "CLOUD_WORKER",
    eventType: payload.eventType || "ORDER_FILLED",
    symbol: payload.symbol || "SYSTEM",
    summary: payload.summary || "",
    exchangeTxId: payload.exchangeTxId || "",
    timeLabel
  });
  await userRef.collection("auditLogs").add({
    userId: TARGET_USER_UID,
    eventType: payload.eventType || "ORDER_FILLED",
    actor: payload.actor || "CLOUD_WORKER",
    symbol: payload.symbol || "SYSTEM",
    summary: payload.summary || "",
    detail: payload.detail || "",
    expectedPriceUsd: Number(payload.expectedPriceUsd || 0),
    executedPriceUsd: Number(payload.executedPriceUsd || 0),
    slippagePct: Number(payload.slippagePct || 0),
    exchangeTxId: payload.exchangeTxId || "",
    entryHash,
    prevHash,
    timeLabel,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  });
}

async function recordTradeAndAudit({
  userRef,
  symbol,
  action,
  orderType,
  isLive,
  expectedPriceUsd,
  executedPriceUsd,
  quantity,
  feePercent,
  realizedPnlUsd = 0,
  reason,
  exchangeTxId = ""
}) {
  const timeLabel = formatUtcLabel();
  const valueUsd = round2(executedPriceUsd * quantity);
  const feeUsd = round2(valueUsd * (feePercent / 100));
  const { slippagePct, slippageUsd } = computeSlippage(action, expectedPriceUsd, executedPriceUsd, quantity);

  await userRef.collection("trades").add({
    userId: TARGET_USER_UID,
    symbol,
    action,
    orderType,
    mode: isLive ? "LIVE_KRAKEN" : "CLOUD_PAPER",
    priceUsd: executedPriceUsd,
    quantity,
    valueUsd,
    feeUsd,
    realizedPnlUsd: round2(realizedPnlUsd),
    trailPct: 0,
    confidence: 0.78,
    reason,
    timeLabel,
    expectedPriceUsd,
    slippageUsd,
    slippagePct,
    executionVenue: "CLOUD",
    exchangeTxId,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  });

  await appendAuditLog(userRef, {
    eventType: "ORDER_FILLED",
    actor: "CLOUD_WORKER",
    symbol,
    summary: `Cloud ${action} ${quantity.toFixed(6)} ${symbol} @ $${executedPriceUsd.toFixed(2)}`,
    detail: reason,
    expectedPriceUsd,
    executedPriceUsd,
    slippagePct,
    exchangeTxId,
    timeLabel
  });
}

async function runWorkerTick() {
  if (cycleInProgress) return;
  cycleInProgress = true;
  try {
    const userRef = db.collection("users").doc(TARGET_USER_UID);
    const userSnap = await userRef.get();
    if (!userSnap.exists) {
      lastTickStatus = "WAITING_FOR_ACCOUNT_DOC";
      lastTickEpochMs = Date.now();
      return;
    }

    const account = userSnap.data() || {};
    const executionMode = String(account.executionMode || "PHONE").toUpperCase();
    const killSwitchActive = Boolean(account.killSwitchActive);
    const autoTradeEnabled = Boolean(account.autoTradeEnabled);
    const nowMs = Date.now();

    let workerStatus = "STANDBY";
    if (killSwitchActive) {
      workerStatus = "PAUSED_KILL_SWITCH";
    } else if (executionMode === "CLOUD" && autoTradeEnabled) {
      workerStatus = "CLOUD_TRADING";
    } else if (executionMode === "CLOUD") {
      workerStatus = "CLOUD_AUTO_OFF";
    }

    await userRef.set(
      {
        serverWorkerId: WORKER_ID,
        serverWorkerStatus: workerStatus,
        serverHeartbeatEpochMs: nowMs,
        updatedAt: FieldValue.serverTimestamp()
      },
      { merge: true }
    );

    lastTickStatus = workerStatus;
    lastTickEpochMs = nowMs;
    lastError = "";

    if (executionMode !== "CLOUD" || killSwitchActive || !autoTradeEnabled) {
      return;
    }

    const trackedSymbols = Object.keys(SYMBOL_TO_KRAKEN_PAIR);
    const [pairSpecs, quotes] = await Promise.all([
      kraken.fetchAssetSpecs(trackedSymbols),
      kraken.fetchLiveQuotes(trackedSymbols)
    ]);

    const isLiveKraken =
      Boolean(account.masterLiveRealMoney || account.cryptoBotLiveRealMoney) && kraken.hasCredentials();
    let availableUsd = Number(account.cashUsd || 0);

    if (isLiveKraken) {
      const liveBalances = await kraken.fetchLiveSpotBalances();
      if (typeof liveBalances.USD === "number") {
        availableUsd = liveBalances.USD;
        await userRef.set({ cashUsd: round2(availableUsd), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      }
    }

    const positionsSnap = await userRef.collection("positions").get();
    const positionsBySymbol = new Map();
    for (const doc of positionsSnap.docs) {
      const p = doc.data();
      if (p?.symbol) positionsBySymbol.set(p.symbol, { id: doc.id, ...p });
    }

    // 1. Evaluate Armed Trailing-Stop Exits & Target Profit Takes
    for (const [sym, pos] of positionsBySymbol.entries()) {
      if (Number(pos.quantity || 0) <= 0 || !SYMBOL_TO_KRAKEN_PAIR[sym]) continue;
      if (pos.isUserManualOnly) continue;
      const quote = quotes.get(sym);
      if (!quote || quote.priceUsd <= 0) continue;

      const curPx = quote.priceUsd;
      const entryPx = Number(pos.entryPriceUsd || curPx);
      const gainPct = entryPx > 0 ? ((curPx - entryPx) / entryPx) * 100 : 0;

      const shouldTakeProfit = Number(pos.targetGainPct || 0) > 0 && gainPct >= Number(pos.targetGainPct);
      let hwm = Math.max(Number(pos.trailingHwmUsd || 0), curPx);
      const trailPct = Number(pos.trailingPct || account.trailingStopPct || 2.0);
      const triggerPx = hwm * (1 - trailPct / 100);
      const shouldTrailExit = Boolean(pos.trailingArmed) && curPx <= triggerPx;

      if (shouldTrailExit || shouldTakeProfit) {
        const spec = pairSpecs.get(sym) || { orderMin: 0, costMin: 10, lotDecimals: 8 };
        const qty = Number(pos.quantity);
        if (qty * curPx < (spec.costMin || 1) || qty < (spec.orderMin || 0)) continue;

        let txId = "";
        const expectedPx = quote.bidPriceUsd || curPx;
        if (isLiveKraken) {
          const orderRes = await kraken.placeMarketOrder({
            symbol: sym,
            side: "sell",
            units: qty,
            lotDecimals: spec.lotDecimals
          });
          txId = orderRes.txId;
        }
        const feePct = Number(account.feePercent || 0.1);
        const grossUsd = qty * expectedPx;
        const feeUsd = grossUsd * (feePct / 100);
        const netProceeds = Math.max(0, grossUsd - feeUsd);
        const realizedPnl = (expectedPx - entryPx) * qty - feeUsd;
        availableUsd += netProceeds;

        await userRef.set(
          {
            cashUsd: round2(availableUsd),
            cryptoBotIncomeUsd: round2(Number(account.cryptoBotIncomeUsd || 0) + realizedPnl),
            updatedAt: FieldValue.serverTimestamp()
          },
          { merge: true }
        );
        await userRef.collection("positions").doc(pos.id).set(
          {
            quantity: 0,
            entryPriceUsd: 0,
            trailingArmed: false,
            updatedAt: FieldValue.serverTimestamp()
          },
          { merge: true }
        );
        await recordTradeAndAudit({
          userRef,
          symbol: sym,
          action: "SELL",
          orderType: shouldTrailExit ? "TRAILING_STOP" : "TAKE_PROFIT",
          isLive: isLiveKraken,
          expectedPriceUsd: curPx,
          executedPriceUsd: expectedPx,
          quantity: qty,
          feePercent: feePct,
          realizedPnlUsd: realizedPnl,
          reason: shouldTrailExit
            ? `[CLOUD-WORKER] Trailing stop hit @ $${expectedPx.toFixed(2)}`
            : `[CLOUD-WORKER] Target gain hit (+${gainPct.toFixed(2)}%)`,
          exchangeTxId: txId
        });
      } else if (pos.trailingArmed && curPx > Number(pos.trailingHwmUsd || 0)) {
        await userRef.collection("positions").doc(pos.id).set(
          {
            trailingHwmUsd: curPx,
            trailingTriggerUsd: triggerPx,
            updatedAt: FieldValue.serverTimestamp()
          },
          { merge: true }
        );
      }
    }

    // 2. Evaluate Pending Active Limit Orders
    const limitsSnap = await userRef.collection("limitOrders").where("status", "==", "ACTIVE").get();
    for (const doc of limitsSnap.docs) {
      const order = doc.data();
      const sym = order?.symbol;
      if (!sym || !SYMBOL_TO_KRAKEN_PAIR[sym]) continue;
      const quote = quotes.get(sym);
      if (!quote || quote.priceUsd <= 0) continue;

      const cond = String(order.triggerCondition || "AT_OR_BELOW");
      const targetPx = Number(order.targetPriceUsd || 0);
      const triggered =
        cond === "AT_OR_ABOVE" ? quote.priceUsd >= targetPx : quote.priceUsd <= targetPx;
      if (!triggered || targetPx <= 0) continue;

      const side = String(order.side || "BUY").toUpperCase();
      const spec = pairSpecs.get(sym) || { orderMin: 0, costMin: 10, lotDecimals: 8 };
      const feePct = Number(account.feePercent || 0.1);
      const feeRate = feePct / 100;

      if (side === "BUY") {
        const breaker = evaluateSpreadCircuitBreaker({
          symbol: sym,
          side: "BUY",
          bidPriceUsd: quote.bidPriceUsd,
          askPriceUsd: quote.askPriceUsd,
          referencePriceUsd: quote.priceUsd,
          maxSlippageBps: account.maxSlippageBps,
          limitFallbackEnabled: account.slippageLimitFallbackEnabled !== false
        });
        if (breaker.tripped && (breaker.fallbackAction === "BLOCKED" || quote.askPriceUsd > breaker.recommendedLimitPriceUsd)) {
          const lastWarnMs = Number(order.lastBreakerEpochMs || 0);
          if (Date.now() - lastWarnMs >= 5 * 60_000) {
            await doc.ref.set(
              {
                lastBreakerEpochMs: Date.now(),
                updatedAt: FieldValue.serverTimestamp()
              },
              { merge: true }
            );
            await appendAuditLog(userRef, {
              eventType: "ORDER_BLOCKED",
              actor: "CLOUD_WORKER",
              symbol: sym,
              summary: breaker.reason,
              detail: `Spread ${breaker.spreadBps} bps vs ceiling ${breaker.ceilingBps} bps`,
              expectedPriceUsd: quote.priceUsd,
              executedPriceUsd: quote.askPriceUsd
            });
          }
          continue;
        }

        let desiredUsd =
          Number(order.orderUsdAmount || 0) > 0
            ? Number(order.orderUsdAmount)
            : Number(order.orderUnits || 0) * quote.askPriceUsd;
        const maxBuy = Number(account.maxBuyTrade || 250);
        const floorUsd = Math.max(spec.costMin || 0, (spec.orderMin || 0) * quote.askPriceUsd, 10);
        if (desiredUsd < floorUsd && maxBuy >= floorUsd && availableUsd >= floorUsd * (1 + feeRate)) {
          desiredUsd = floorUsd;
        }
        const maxAffordable = availableUsd / (1 + feeRate + (isLiveKraken ? 0.005 : 0));
        const allocUsd = Math.min(desiredUsd, maxBuy, maxAffordable);
        const units = allocUsd / quote.askPriceUsd;
        if (allocUsd < floorUsd || (spec.orderMin > 0 && units < spec.orderMin)) continue;

        let txId = "";
        if (isLiveKraken) {
          const orderRes = await kraken.placeMarketOrder({
            symbol: sym,
            side: "buy",
            units,
            lotDecimals: spec.lotDecimals
          });
          txId = orderRes.txId;
        }

        const totalDebit = allocUsd * (1 + feeRate);
        availableUsd = Math.max(0, availableUsd - totalDebit);
        await userRef.set({ cashUsd: round2(availableUsd), updatedAt: FieldValue.serverTimestamp() }, { merge: true });

        const prev = positionsBySymbol.get(sym);
        const prevQty = Number(prev?.quantity || 0);
        const prevEntry = Number(prev?.entryPriceUsd || quote.askPriceUsd);
        const newQty = prevQty + units;
        const newEntry = ((prevQty * prevEntry) + allocUsd) / newQty;

        await userRef.collection("positions").doc(sym).set(
          {
            userId: TARGET_USER_UID,
            symbol: sym,
            name: sym,
            category: "Crypto",
            quantity: newQty,
            entryPriceUsd: newEntry,
            trailingArmed: true,
            trailingPct: Number(order.trailingStopPct || account.trailingStopPct || 2.0),
            trailingHwmUsd: quote.askPriceUsd,
            updatedAt: FieldValue.serverTimestamp()
          },
          { merge: true }
        );
        await doc.ref.set(
          {
            status: "FILLED",
            executedPriceUsd: quote.askPriceUsd,
            executedTimeLabel: formatUtcLabel(),
            updatedAt: FieldValue.serverTimestamp()
          },
          { merge: true }
        );
        await recordTradeAndAudit({
          userRef,
          symbol: sym,
          action: "BUY",
          orderType: "LIMIT",
          isLive: isLiveKraken,
          expectedPriceUsd: targetPx,
          executedPriceUsd: quote.askPriceUsd,
          quantity: units,
          feePercent: feePct,
          reason: `[CLOUD-WORKER] Limit buy filled (${cond} $${targetPx.toFixed(2)})`,
          exchangeTxId: txId
        });
      }
    }

    // 3. Scheduled Cloud Daily Equity & Tax Snapshot (21:00+ UTC or initial snapshot)
    await maybeCaptureCloudDailySnapshot({
      userRef,
      account,
      availableUsd,
      positionsBySymbol,
      quotes
    });
  } catch (err) {
    lastError = err?.message || String(err);
    lastTickStatus = "ERROR";
    console.error(`[${formatUtcLabel()}] Worker tick error:`, err);
  } finally {
    cycleInProgress = false;
  }
}

function isConfigProbeAuthorized(req) {
  if (!CONFIG_CHECK_TOKEN) return true;
  const authHeader = String(req.headers?.authorization || "");
  if (!authHeader.startsWith("Bearer ")) return false;
  const supplied = Buffer.from(authHeader.slice(7).trim(), "utf8");
  const expected = Buffer.from(CONFIG_CHECK_TOKEN, "utf8");
  if (supplied.length !== expected.length) return false;
  return crypto.timingSafeEqual(supplied, expected);
}

function sanitizeStatusMessage(raw) {
  if (!raw) return "";
  return String(raw).replace(/(key|secret|token|signature|private_key)=[^\s&]+/gi, "$1=[REDACTED]").slice(0, 180);
}

async function buildWorkerConfigCheckReport() {
  const nowMs = Date.now();
  if (cachedConfigReport && nowMs - cachedConfigReportAtMs < 4000) {
    return cachedConfigReport;
  }

  let firestoreReachable = false;
  let accountDocExists = false;
  let executionMode = "UNKNOWN";
  let autoTradeEnabled = false;
  let killSwitchActive = false;
  let maxSlippageBps = 35;
  let slippageLimitFallbackEnabled = true;
  let lastDailySnapshotDate = "";
  let lastDailySnapshotSource = "";
  let accountData = {};

  try {
    const snap = await db.collection("users").doc(TARGET_USER_UID).get();
    firestoreReachable = true;
    accountDocExists = snap.exists;
    if (snap.exists) {
      accountData = snap.data() || {};
      executionMode = String(accountData.executionMode || "PHONE").toUpperCase();
      autoTradeEnabled = Boolean(accountData.autoTradeEnabled);
      killSwitchActive = Boolean(accountData.killSwitchActive);
      maxSlippageBps = Number(accountData.maxSlippageBps || 35);
      slippageLimitFallbackEnabled = accountData.slippageLimitFallbackEnabled !== false;
      lastDailySnapshotDate = String(accountData.lastDailySnapshotDate || "");
      lastDailySnapshotSource = String(accountData.lastDailySnapshotSource || "");
    }
  } catch (err) {
    lastError = sanitizeStatusMessage(err?.message || err);
  }

  let krakenPublicReachable = false;
  try {
    const kTime = await kraken.publicGet("/0/public/Time");
    krakenPublicReachable = Boolean(kTime?.unixtime || kTime?.rfc1123);
  } catch (_) {
    krakenPublicReachable = false;
  }

  const krakenCredentialsPresent = kraken.hasCredentials();
  let krakenPrivateAuthOk = false;
  let krakenCheckNote = krakenCredentialsPresent
    ? "Credentials configured; verifying balance access"
    : "No private Kraken keys in worker env (paper/public mode)";
  if (krakenCredentialsPresent) {
    try {
      await kraken.fetchLiveSpotBalances();
      krakenPrivateAuthOk = true;
      krakenCheckNote = "Kraken private spot auth verified";
    } catch (err) {
      krakenPrivateAuthOk = false;
      krakenCheckNote = `Kraken private check failed: ${sanitizeStatusMessage(err?.message || err)}`;
    }
  }

  const ok =
    firestoreReachable &&
    accountDocExists &&
    krakenPublicReachable &&
    (!krakenCredentialsPresent || krakenPrivateAuthOk);

  const report = {
    ok,
    workerId: WORKER_ID,
    status: lastTickStatus,
    authProtected: Boolean(CONFIG_CHECK_TOKEN),
    projectConfigured: Boolean(PROJECT_ID),
    databaseConfigured: Boolean(DATABASE_ID),
    uidConfigured: Boolean(TARGET_USER_UID),
    firestoreReachable,
    accountDocExists,
    executionMode,
    autoTradeEnabled,
    killSwitchActive,
    krakenConfigured: krakenCredentialsPresent,
    krakenPublicReachable,
    krakenPrivateAuthOk,
    krakenCheckNote,
    pollIntervalMs: POLL_INTERVAL_MS,
    maxSlippageBps,
    slippageLimitFallbackEnabled,
    lastDailySnapshotDate,
    lastDailySnapshotSource,
    lastTickEpochMs,
    uptimeSec: Math.floor(process.uptime()),
    serverTimeUtc: formatUtcLabel(new Date(nowMs)),
    lastError: sanitizeStatusMessage(lastError)
  };
  cachedConfigReport = report;
  cachedConfigReportAtMs = nowMs;
  return report;
}

const server = http.createServer(async (req, res) => {
  const path = String(req.url || "/").split("?")[0];
  if (req.method === "GET" && (path === "/health" || path === "/")) {
    res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" });
    res.end(
      JSON.stringify({
        ok: true,
        workerId: WORKER_ID,
        status: lastTickStatus,
        lastTickEpochMs,
        pollIntervalMs: POLL_INTERVAL_MS,
        krakenConfigured: kraken.hasCredentials(),
        databaseConfigured: Boolean(DATABASE_ID),
        uptimeSec: Math.floor(process.uptime()),
        lastError: sanitizeStatusMessage(lastError)
      })
    );
    return;
  }

  if (req.method === "GET" && path === "/config-check") {
    if (!isConfigProbeAuthorized(req)) {
      res.writeHead(401, { "Content-Type": "application/json", "Cache-Control": "no-store" });
      res.end(JSON.stringify({ ok: false, error: "Unauthorized config probe" }));
      return;
    }
    try {
      const report = await buildWorkerConfigCheckReport();
      res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" });
      res.end(JSON.stringify(report));
    } catch (err) {
      res.writeHead(500, { "Content-Type": "application/json", "Cache-Control": "no-store" });
      res.end(JSON.stringify({ ok: false, error: sanitizeStatusMessage(err?.message || err) }));
    }
    return;
  }

  res.writeHead(404);
  res.end("Not found");
});

server.listen(PORT, () => {
  console.log(`AverageJoeTrading Cloud Worker '${WORKER_ID}' listening on :${PORT}`);
  runWorkerTick();
  setInterval(runWorkerTick, POLL_INTERVAL_MS);
});
