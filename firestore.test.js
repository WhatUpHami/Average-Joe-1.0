const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_1";
const BOB_UID = "bob_trader_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function buildAccountPayload(uid, now) {
  return {
    userId: uid,
    displayCurrency: "USD",
    cashUsd: 10000.0,
    cashEur: 0.0,
    cashGbp: 0.0,
    cashJpy: 0.0,
    cashCad: 0.0,
    lockedGainsVaultUsd: 0.0,
    startingBalanceUsd: 10000.0,
    dailyStartEquityUsd: 10000.0,
    dailyDate: "2026-12-04",
    minConfidence: 0.62,
    minRrRatio: 1.35,
    riskPerTradePct: 2.0,
    stopLossPct: 2.5,
    trailingStopEnabled: true,
    trailingStopPct: 2.0,
    autoSellEnabled: true,
    autoSellTargetPct: 4.0,
    feePercent: 0.1,
    maxBuyTrade: 2500.0,
    maxSellTrade: 2500.0,
    dailyLossLimit: 500.0,
    autoTradeEnabled: false,
    killSwitchActive: false,
    pushAlertsEnabled: true,
    biometricLockEnabled: false,
    jointBotAccountEnabled: false,
    cryptoBotCashUsd: 200.0,
    expertBotCashUsd: 200.0,
    jointBotCashUsd: 0.0,
    cryptoBotIncomeUsd: 0.0,
    expertBotIncomeUsd: 0.0,
    cryptoProceedsPoolUsd: 0.0,
    createdAt: now,
    updatedAt: now,
  };
}

function buildPositionPayload(uid, symbol, now) {
  return {
    userId: uid,
    symbol: symbol,
    name: "Apple Inc.",
    category: "TECH & AI",
    quantity: 10.0,
    entryPriceUsd: 215.5,
    customStopLossPct: 0.0,
    customTrailingStopPct: 0.0,
    trailingArmed: true,
    trailingPct: 2.0,
    trailingHwmUsd: 220.0,
    trailingTriggerUsd: 215.6,
    aiAction: "BUY",
    aiConfidence: 0.78,
    aiRiskPct: 2.2,
    aiRewardPct: 4.5,
    aiRewardToRisk: 2.05,
    aiSuggestedUsd: 900.0,
    aiPlan: "Accumulate on pullback above EMA-12.",
    aiRiskNote: "Watch macro tech volatility.",
    aiReason: "RSI 58 with bullish MACD crossover.",
    aiTime: "10:45:00",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(buildAccountPayload(ALICE_UID, now)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("positions").get());
});

test("UserAccount: owner create, partial update, cross-user denial, and shadow field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildAccountPayload(ALICE_UID, created))
  );

  // Partial update of cash and display currency
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayCurrency: "EUR",
      cashUsd: 8500.0,
      cashEur: 1400.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unified wallet & reset to zero (startingBalanceUsd = 0.0) + AI control fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cashUsd: 0.0,
      startingBalanceUsd: 0.0,
      dailyStartEquityUsd: 0.0,
      customPaperCashUsd: 0.0,
      aiBotStartingBalanceUsd: 0.0,
      cryptoBotCashUsd: 0.0,
      expertBotCashUsd: 0.0,
      expertCryptoBotCashUsd: 0.0,
      jointBotCashUsd: 0.0,
      vaultReservePct: 0.0,
      aiAssessmentEnabled: true,
      aiFullControlEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Negative bot cash balance or negative crypto proceeds pool must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      jointBotCashUsd: -10.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cryptoProceedsPoolUsd: -1.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      cashUsd: 0.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost/shadow key or invalid currency
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayCurrency: "INVALID",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 10% Gains Vault reserve can be credited on profit, but cannot go negative
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cashUsd: 8680.0,
      lockedGainsVaultUsd: 20.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lockedGainsVaultUsd: -5.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("PortfolioPosition: create, partial update, list query, and @DocumentId key exclusion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const posRef = aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("AAPL");
  await assertSucceeds(posRef.set(buildPositionPayload(ALICE_UID, "AAPL", created)));

  // Partial update when trailing stop ratchets HWM
  await assertSucceeds(
    posRef.update({
      trailingHwmUsd: 225.0,
      trailingTriggerUsd: 220.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Subcollection list query by owner succeeds; cross-user list fails
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("positions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("positions").get());

  // Reject extra 'id' field in create payload
  const badPayload = { ...buildPositionPayload(ALICE_UID, "NVDA", created), id: "NVDA" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("NVDA").set(badPayload)
  );
});

test("TradeRecord, PriceAlert, and EquityPoint: valid Kotlin payloads succeed and tampered payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // TradeRecord create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("trades").doc("trade_1").set({
      userId: ALICE_UID,
      symbol: "AAPL",
      action: "BUY",
      orderType: "MARKET+TRAIL",
      mode: "PAPER",
      priceUsd: 215.5,
      quantity: 4.0,
      valueUsd: 862.0,
      feeUsd: 0.86,
      realizedPnlUsd: 0.0,
      trailPct: 2.0,
      confidence: 0.81,
      reason: "AI R:R 2.1x setup +TS -2.0%",
      timeLabel: "2026-12-04 10:45:00",
      createdAt: created,
      updatedAt: created,
    })
  );

  // PriceAlert create & update
  const alertRef = aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1");
  await assertSucceeds(
    alertRef.set({
      userId: ALICE_UID,
      symbol: "NVDA",
      conditionType: "PRICE_ABOVE",
      threshold: 145.0,
      active: true,
      triggeredCount: 0,
      lastTriggeredLabel: "Never",
      note: "Breakout alert",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    alertRef.update({
      triggeredCount: 1,
      lastTriggeredLabel: "10:48:00",
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // EquityPoint create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("equity").doc("pt_1").set({
      userId: ALICE_UID,
      equityUsd: 10240.5,
      cashUsd: 8500.0,
      holdingsUsd: 1740.5,
      timeLabel: "10:48:00",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("equity").doc("pt_bad").set({
      userId: ALICE_UID,
      equityUsd: 10240.5,
      cashUsd: 8500.0,
      holdingsUsd: 1740.5,
      timeLabel: "10:48:00",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("LimitOrder: create, fill update, terminal FILLED lock, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const orderRef = aliceDb.collection("users").doc(ALICE_UID).collection("limitOrders").doc("ord_1");
  await assertSucceeds(
    orderRef.set({
      userId: ALICE_UID,
      symbol: "AAPL",
      side: "BUY",
      triggerCondition: "AT_OR_BELOW",
      targetPriceUsd: 210.0,
      orderUsdAmount: 250.0,
      orderUnits: 0.0,
      sellAll: false,
      trailingStopPct: 2.0,
      status: "ACTIVE",
      note: "Dip buy AAPL at $210",
      executedPriceUsd: 0.0,
      executedTimeLabel: "Pending",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query by owner succeeds; cross-user list denied
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("limitOrders").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("limitOrders").get());

  // Cross-user update denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("limitOrders").doc("ord_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner fills limit order
  await assertSucceeds(
    orderRef.update({
      status: "FILLED",
      executedPriceUsd: 209.75,
      executedTimeLabel: "2026-12-04 11:05:00",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Once FILLED, subsequent updates fail (terminal state locked)
  await assertFails(
    orderRef.update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can delete completed order
  await assertSucceeds(orderRef.delete());
});

test("UserAccount Cloud Mode & AuditLogEntry: immutable hash-chained logs, slippage telemetry, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildAccountPayload(ALICE_UID, created))
  );

  // Switch execution mode to CLOUD and update heartbeat
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      executionMode: "CLOUD",
      serverWorkerId: "cloud-runner-1",
      serverWorkerStatus: "ONLINE • Monitoring Kraken WS/REST",
      serverHeartbeatEpochMs: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid executionMode enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      executionMode: "INVALID_MODE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create valid AuditLogEntry with slippage telemetry and SHA-256 hash chain
  const auditRef = aliceDb.collection("users").doc(ALICE_UID).collection("auditLogs").doc("audit_1");
  await assertSucceeds(
    auditRef.set({
      userId: ALICE_UID,
      eventType: "ORDER_FILLED",
      actor: "CLOUD_SERVER",
      symbol: "BTC",
      summary: "Filled 0.001 BTC buy @ $95,040",
      detail: "Expected $95,000 -> Executed $95,040 (+0.042% slip)",
      expectedPriceUsd: 95000.0,
      executedPriceUsd: 95040.0,
      slippagePct: 0.042,
      exchangeTxId: "OABC-1234-XYZ",
      entryHash: "a1b2c3d4e5f60708",
      prevHash: "GENESIS",
      timeLabel: "09:15:00",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Audit entries are strictly immutable (update must fail)
  await assertFails(
    auditRef.update({
      summary: "Tampered summary",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & create on auditLogs denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("auditLogs").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("auditLogs").doc("audit_2").set({
      userId: ALICE_UID,
      eventType: "MODE_SWITCH",
      actor: "CLOUD_SERVER",
      symbol: "SYSTEM",
      summary: "Unauthorized",
      detail: "",
      expectedPriceUsd: 0.0,
      executedPriceUsd: 0.0,
      slippagePct: 0.0,
      exchangeTxId: "",
      entryHash: "1122334455667788",
      prevHash: "GENESIS",
      timeLabel: "09:16:00",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Slippage circuit breaker and daily EOD tax snapshot fields validate properly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      maxSlippageBps: 45.0,
      slippageLimitFallbackEnabled: true,
      lastDailySnapshotDate: "2026-12-10",
      lastDailySnapshotEpochMs: Date.now(),
      lastDailySnapshotSource: "CLOUD_WORKER",
      lastRealizedGainsYtdUsd: 420.5,
      lastUnrealizedLossesUsd: -85.25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      maxSlippageBps: 999.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

