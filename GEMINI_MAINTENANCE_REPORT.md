# AlphaNode Maintenance & Stabilization Engineering Report

**Generated:** 2026-12-10  
**Scope:** Native Android (Kotlin / Jetpack Compose) client + Node.js Cloud Worker diagnostics & regression verification per engineering handoff (`Paste December 10, 2026 - 2:28PM`).  
**Safety Posture:** Development / fake-and-emulator testing candidate only. Real-money order/transfer execution, `firebase deploy`, and unconfirmed quote trading remain fail-closed.

---

## 1. Starting Source Revision & Baseline State

- **Package & Build Config (Unchanged & Verified):**
  - `namespace = "com.example"`
  - `applicationId = "com.aistudio.alphanode.qxkvtr"`
  - `versionCode = 44`, `versionName = "44.0"`
  - `compileSdk = 36` (`minorApiLevel = 1`), `targetSdk = 36`, `minSdk = 24`, Java `11`
  - Gradle Wrapper `9.3.1`, AGP `9.1.1`, Kotlin catalog `2.4.21` (Gradle daemon JVM: OpenJDK `21.0.13.1`, Node `v22.23.5`)
  - AI Studio `signingConfigs` (`release` and `debugConfig`), `debug.keystore*`, and prior features (`server/src/index.mjs`, `WorkerConfigProbe.kt`, `NetworkEndpointTester.kt`, `RsiChartOverlay.kt`, `SlippageAndAuditTracker.kt`, `TaxLossHarvestingScreen.kt`, `OptionsArbitrageScreen.kt`) preserved intact.
- **Pre-existing Handoff Artifacts Check:**
  - The workspace checkout did **not** contain `/AUDIT_REPORT.md`, `/PHASE2_REPORT.md`, `/diagnostics/`, or `app/src/androidTest/java/com/example/DiscoverNavigationTest.kt` (`androidTest/` contains only `ExampleInstrumentedTest.kt`, and no `.git/` directory is present).
  - Consequently, all Phase 1, Phase 2, and Section 5 (`P0`/`P1`/`P2`) safeguards were audited directly against source files and consolidated into this codebase.

---

## 2. Files & Symbols Changed

### Production Kotlin / Compose Files Modified or Created
| File | Key Symbols / Changes | Defect / Category |
|---|---|---|
| `app/src/main/java/com/example/data/SyncDiagnostics.kt` *(new)* | `CloudAvailability`, `CloudSnapshot<T>`, `CloudCollectionState<T>`, `QuoteProvenanceStatus`, `SyncErrorCategory`, `SessionScope`, `SessionMismatchException`, `SyncDiagnostics` (`retryCloudListener`, `retryDelayMs`, `classifyException`, `sanitizeErrorForLog`, `isProviderQuote`, `hasAnyProviderQuote`, `displaySourceLabel`, `scopeKeyForUid`). Used `fsEx.code.name` string classification instead of enum `WhenMappings` to keep `SyncDiagnostics` runnable on plain JVM unit tests without triggering `android.util.SparseArray`. | P0 Cloud State, T06, T07, T11, T15 |
| `app/src/main/java/com/example/data/Models.kt` | Added `provenanceStatus: QuoteProvenanceStatus` and `isSimulated: Boolean` to `MarketQuoteSummary`. | P0 Provenance / T11 |
| `app/src/main/java/com/example/data/MarketDataRepository.kt` | Labeled synthesized/fallback quotes with `SIMULATED_SOURCE_LABEL`, `marketOpen = false`, `QuoteProvenanceStatus.SIMULATED`, `isSimulated = true`. Marked repository & network suspend entry points (`fetchQuoteAndCharts`, `fetchFxRates`, `refreshPrometheusMultiResourceIntelligence`, `fetchMarketNews`) `open` for offline test doubles. | P0 Provenance / T11, Testing DI |
| `app/src/main/java/com/example/data/KrakenExchangeClient.kt` | Marked class and stream/REST entry points (`ensurePublicTickerStream`, `ensurePrivateWalletStream`, `getOrFetchPairSpec`, `fetchLiveBalances`) `open` for testability without live sockets. | P0 Testability |
| `app/src/main/java/com/example/data/DividendCalculatorEngine.kt` | Tagged synthetic `"Catalog"` quotes with `QuoteProvenanceStatus.SIMULATED`, `isSimulated = true`. | P0 Provenance / T11 |
| `app/src/main/java/com/example/data/FirestoreRepository.kt` | Extracted `TradingCloudRepository` interface; pinned `boundUid` + `sessionGenerationId` (`isSessionCurrent()`); added `MetadataChanges.INCLUDE` snapshots, `retryCloudListener`, typed `CloudCollectionState<T>` flows, strict `Source.SERVER` `fetch*OnceStrict()`, and `buildSanitizedFirestoreErrorPayload` / `handleFirestoreError` free of UID/email/path/raw exception leakage. | P0 Cloud Isolation / T06, T07, T08, T14, T15 |
| `app/src/main/java/com/example/data/NotificationAndSecurityHelper.kt` | Per-UID PIN storage & verification helpers (`savePin(context, pin, uid)`, `getSavedPin(context, uid)`). | P0 Isolation / T03, T08 |
| `app/src/main/java/com/example/ui/AuthAndBiometricScreen.kt` | Updated `BiometricOrPinLockScreen(ownerUid, onUnlocked)` to validate UID-scoped PINs without exposing custom PINs in copy. | P0 Security / T03 |
| `app/src/main/java/com/example/ui/SystemAndWalletScreen.kt` | Wired PIN settings management to UID-scoped `BiometricSecurityHelper`. | P0 Isolation / T03, T08 |
| `app/src/main/java/com/example/service/AutoTradeForegroundService.kt` | Bound foreground cycles to session/UID validity, `fetch*OnceStrict()`, and `SyncDiagnostics.isProviderQuote`; guarded `AutoTradeCoordinator.startIfEnabled` with `FirebaseApp.getApps(appCtx).isNotEmpty()` so uninitialized Firebase processes/tests fail closed without throwing `IllegalStateException`. | P0 Session & Safety / T08, T11 |
| `app/src/main/java/com/example/data/DeepLearningAnalyticsExportManager.kt` | Serialized snapshots with `exportMutex`, rejected simulated/cross-UID inputs (`SessionMismatchException`), enforced public HTTPS webhook URLs (`isValidWebhookUrl`), isolated export directories & prefs via hashed `scopeKeyForUid`. | P0/P1 Privacy & Telemetry / T08, T12, T15 |
| `app/src/main/java/com/example/ui/DeepLearningTelemetryCard.kt` | Isolated 1s UI countdown to `TelemetryCountdownChip`, debounced due checks, used `rememberUpdatedState`, added busy flags with `finally` reset & error feedback, and stabilized test tags (`dl_24h_countdown_chip`, `dl_24h_auto_switch`). | P1 Telemetry & Perf / T12 |
| `app/src/main/java/com/example/ui/TradingViewModel.kt` | Added constructor DI (`firestoreRepo`, `marketRepo`, `krakenClient`), single-flight atomic `refreshAllMarketQuotes` with generation guard + `finally` release, `isProviderQuote` gating on order/bot execution, strict cloud readiness (`accountAvailability`, `positionsAvailability`), `CloudCollectionState` exposure, and ownership-checked `KrakenExchangeClient.onKrakenApiError` cleanup in `onCleared()`. | P0/P1 ViewModel & Races / T05–T11, T14 |
| `app/src/main/java/com/example/MainActivity.kt` | Added disposable per-`(uid, sessionCounter)` `ViewModelStoreOwner`, suppressed automatic sign-in loop on manual sign-out, stopped foreground service before `signOutUser`, extracted `AlphaNodeSecurityAndHubGate` placing `security_loading_gate` + `BiometricOrPinLockScreen` above all 5 secondary hubs, converted tab/subtab/hub/menu state to `rememberSaveable`, and gated harvest/ticker/menu actions via `SyncDiagnostics.isProviderQuote`. | P0/P1 Nav, Lock & Session / T02, T03, T08, T09, T11 |
| `app/src/main/java/com/example/ui/OptionsArbitrageScreen.kt`, `TaxLossHarvestingScreen.kt`, `WalletsHubScreen.kt`, `PrometheusBotHubScreen.kt`, `VaultHubScreen.kt` | Added `BackHandler { onNavigateBack() }`, screen/control `testTag`s, and `SyncDiagnostics.isProviderQuote` filtering in `TaxLossHarvestingScreen`. | P1 Navigation & Provenance / T02, T04, T11 |
| `app/src/main/java/com/example/ui/DiscoverAndNewsScreen.kt`, `WatchlistScreen.kt`, `ChartComponents.kt`, `StockDetailDialog.kt`, `TradeDashboardScreen.kt`, `LivePnlSummarySection.kt` | Made parent `selectedSubTabOverride` authoritative + `rememberSaveable` filters/queries (`DiscoverAndNewsScreen`); replaced misleading `LIVE 1M`/`Live`/`Yahoo 1m` labels on unpriced/simulated quotes with `NO LIVE QUOTE` / `SIMULATED / NOT LIVE` across all quote UIs. | P0/P1 Provenance & UI Sync / T02, T11 |

### Automated Regression Test Suites Added
- `app/src/test/java/com/example/AlphaNodeMaintenanceTest.kt` (`5` JVM tests + `FakeTradingCloudRepository` + `fakeQuote` fixture): covers `T06`, `T07`, `T08`, `T11`, `T15`.
- `app/src/test/java/com/example/AlphaNodeUiRobolectricTest.kt` (`7` Robolectric SDK 36 Compose & ViewModel tests): covers `T02`, `T03`, `T06`, `T08`, `T10`, `T11`, `T12`, `T15`.

---

## 3. Root Causes & Fixes by Defect Area

- **P0 — `SyncDiagnostics$WhenMappings` JVM crash (`T11` / `T07`):** Initial test run failed with `ExceptionInInitializerError` -> `android.util.SparseArray.get not mocked` because Kotlin's synthetic `WhenMappings.<clinit>` initialized `FirebaseFirestoreException.Code` even when calling unrelated helpers on `object SyncDiagnostics`. Switched classification in `SyncDiagnostics.classifyException` to string matching on `fsEx.code.name`, isolating pure-Kotlin logic cleanly.
- **P0 — `AutoTradeCoordinator` FirebaseApp assumption in isolated sessions (`T08`):** `TradingViewModel` initialization triggered `AutoTradeCoordinator.startIfEnabled`, which accessed `Firebase.auth` without checking `FirebaseApp.getApps(context)`, crashing uninitialized processes/Robolectric tests with `IllegalStateException`. Added an early fail-closed `FirebaseApp.getApps(appCtx).isEmpty()` return guard.
- **P0 — Cloud Availability, Session Pinning & Fail-Closed Lock Precedence (`T03`, `T06`, `T08`):** Previously, cached or pending Firestore snapshots and uninitialized loading states could mask missing server confirmation or allow secondary hubs/PIN defaults to appear before cloud readiness resolved. Extracted `AlphaNodeSecurityAndHubGate` above all five secondary hubs, pinned sessions by both UID and monotonic generation ID, cleared the disposable `ViewModelStoreOwner` on sign-out, and scoped PIN & DL exports per UID (`scopeKeyForUid`).
- **P0 — Quote Provenance & Single-Flight Refresh Races (`T10`, `T11`):** Synthetic fallback/catalog prices and stale UI labels (`LIVE 1M`, `Yahoo 1m` fallback) could misrepresent non-live data. Enforced `QuoteProvenanceStatus` + `SyncDiagnostics.isProviderQuote`, gated execution paths fail-closed when `marketRefreshIncomplete` is true, and serialized `refreshAllMarketQuotes` with an atomic single-flight claim released inside `finally`.
- **P1 — Controlled Navigation & Countdown Recomposition (`T02`, `T12`):** `DiscoverAndNewsScreen` now treats parent-supplied `selectedSubTabOverride` as authoritative with `rememberSaveable` state restoration; `DeepLearningTelemetryCard` isolates its 1-second tick inside `TelemetryCountdownChip` and guards async manual triggers cleanly.

---

## 4. Executed Verification Commands & Outcomes

| Command | Exit | Outcome & Counts | Notes / Artifact Paths |
|---|---|---|---|
| `java -version && ./gradlew --version` | `0` | OpenJDK `21.0.13.1`, Gradle `9.3.1`, Kotlin `2.2.21` | Confirmed compatible JDK & wrapper in container. |
| `./gradlew :app:testDebugUnitTest --stacktrace` *(initial runs)* | `1` | Failed initially on test parameter drift + `SyncDiagnostics$WhenMappings` + `AutoTradeCoordinator` `FirebaseApp` check | Fixed production & test issues; retested cleanly below. |
| `./gradlew :app:testDebugUnitTest --stacktrace --console=plain` *(retest)* | `0` | **27/27 tests PASSED** (`ExampleUnitTest` 14/14, `ExampleRobolectricTest` 1/1, `AlphaNodeMaintenanceTest` 5/5, `AlphaNodeUiRobolectricTest` 7/7) | Reports: `app/build/test-results/testDebugUnitTest/TEST-*.xml`, `app/build/reports/tests/testDebugUnitTest/index.html`. |
| `./gradlew :app:assembleDebug --stacktrace --console=plain` | `0` | **PASS** (38 tasks; compiled Kotlin/Java, packaged APK) | Confirms `T01` debug APK build end-to-end. |
| `./gradlew :app:lintDebug --stacktrace --console=plain` | `0` | **PASS** (**0 errors**, 65 pre-existing advisories: Gradle/library newer versions, `UseKtx`, unused XML colors, `IconLauncherShape`, `ObsoleteSdkInt`, `ApplySharedPref`, `DiscouragedApi`) | Report: `app/build/reports/lint-results-debug.txt` & `.html`. |
| `npm --prefix server test` | `0` | **8/8 tests PASSED** (Yahoo v8/News, ER-API FX, Alternative.me, CoinGecko, Kraken REST, Kraken WS v2, worker `/health` & `/config-check`) | `server/test/endpoints.test.mjs`. |
| `node --check firestore.test.js` | `0` | **PASS** (syntax valid) | `node -v` = `v22.23.5`. |
| `ls -la ~/.cache/firebase/emulators` | `0` | `NO_EMULATOR_CACHE` (`firebase` CLI & `@firebase/rules-unit-testing` exist, Java Firestore emulator JAR not cached locally) | `T13` live rules emulator test marked `BLOCKED`. |
| `compile_applet` *(final post-edit check)* | `0` | **PASS** (`Build succeeded - the applet is compiled`) | Verified clean build after all final edits. |

---

## 5. Interactive Controls, Routes & Safety-Disabled Inventory (`T04`)

- Static handler scan across `app/src/main/java/com/example/` (`clickable`, `onClick`, `onCheckedChange`, `onValueChange`, `onDismissRequest`): **32 Compose/Activity files inspected**, **`0` unintended empty `onClick = {}` / `clickable {}` handlers** (`ZERO_EMPTY_ONCLICK`).
- File handler distribution: `TradeDashboardScreen.kt` (55), `SystemAndWalletScreen.kt` (48), `BotsHubScreen.kt` (40), `DiscoverAndNewsScreen.kt` (38), `StockDetailDialog.kt` (38), `MainActivity.kt` (29), `VaultHubScreen.kt` (21), `CryptoFastBotScreen.kt` (20), `InvestorPortfoliosScreen.kt` (20), `TargetPriceOrdersUi.kt` (17), `BuyOrderPopupDialog.kt` (16), `NotificationPreferencesUi.kt` (16), `WatchlistScreen.kt` (16), `SimpleAiOutlookComponents.kt` (14), `DividendCalculatorCard.kt` (13), `SystemNoticeDialog.kt` (13), `InvestAndPerformanceScreen.kt` (12), `ChartComponents.kt` (11), `CustomApiKeysCard.kt` (11), `WalletsHubScreen.kt` (10), `DividendHeatmapAndExDivBanner.kt` (9), `DividendReinvestmentAllocatorCard.kt` (9), `ExchangeToCryptoDialog.kt` (9), `LivePnlSummarySection.kt` (8), `PrometheusBotHubScreen.kt` (8), `DeepLearningTelemetryCard.kt` (7), `OptionsArbitrageScreen.kt` (4), `AuthAndBiometricScreen.kt` (3), `CriticalApiErrorPopupDialog.kt` (3), `CryptoVsStockLossesChart.kt` (3), `TaxLossHarvestingScreen.kt` (3), `BotAccountsLedgerCard.kt` (1).
- **Verified Secondary Hub `BackHandler`s:** `OptionsArbitrageScreen`, `TaxLossHarvestingScreen`, `WalletsHubScreen`, `PrometheusBotHubScreen`, `VaultHubScreen`.
- **Intentional Safety Blocks (Must Stay Disabled Outside Validated Mocks/Server Confirmation):**
  - Trade/order/rebalance/bot execution when `!SyncDiagnostics.isProviderQuote(...)`, `marketRefreshIncomplete == true`, `account.killSwitchActive == true`, or `accountAvailability != CloudAvailability.READY`.
  - Deep learning 24h export when no provider quote is present or account UID mismatches session UID.

---

## 6. Required Acceptance Matrix (`T01`–`T16`) & Reproduction Commands

| ID | Area | Status | Evidence / Blocker Explanation |
|---|---|---|---|
| **T01** | Build, Unit & Lint | **PASS** | `compile_applet`, `:app:assembleDebug` (exit 0), `:app:testDebugUnitTest` (27/27 pass), `:app:lintDebug` (0 errors, 65 advisories), `npm --prefix server test` (8/8 pass). |
| **T02** | Navigation & State Restoration | **PARTIAL PASS** | Controlled `DiscoverAndNewsScreen` sub-tab sync + `StateRestorationTester` + `OptionsArbitrageScreen` back action pass in `AlphaNodeUiRobolectricTest`. Full Activity instrumented navigation & hardware rotation blocked without emulator/ADB. |
| **T03** | Security Lock Gate | **PASS** | `AlphaNodeUiRobolectricTest.t03_*` proves `security_loading_gate`, lock precedence across all 5 secondary hubs, zero PIN leak, wrong PIN rejection, UID-scoped PIN unlock, and back exit. |
| **T04** | Controls & Route Inventory | **PARTIAL PASS** | Static audit confirms 0 empty `onClick`/`clickable` callbacks across 32 files and core controls verified via Robolectric; exhaustive live tap-through of every dialog/screen requires an Android device/emulator. |
| **T05** | Error Handling UI | **PARTIAL PASS** | Timeout/failure release of refresh lock, `CloudCollectionState.Error` mapping, and `SessionMismatchException` verified in unit/Robolectric tests; live network/auth error dialog choreography not executed end-to-end on device. |
| **T06** | Cloud Account Reads | **PASS** | `AlphaNodeMaintenanceTest.t06_*` + `AlphaNodeUiRobolectricTest` verify distinct `READY`/`CACHED`/`PENDING`/`ERROR`/`MISSING` states and fail-closed gating when unconfirmed. |
| **T07** | Listener Retry & Cancellation | **PASS** | `AlphaNodeMaintenanceTest.t07_*` verifies bounded exponential backoff (`retryDelayMs`), immediate stop on inactive session, and `CancellationException` propagation without retry. |
| **T08** | Account / Session Isolation | **PASS** | UID + generation pinning (`FakeTradingCloudRepository`), per-UID DL export/pref/directory isolation, `ViewModelStore.clear()` Kraken callback cleanup, and uninitialized `FirebaseApp` fail-closed guard all verified. |
| **T09** | Rotation & Process Recreation | **PARTIAL PASS** | `StateRestorationTester` passes for `DiscoverAndNewsScreen` and main shell uses `rememberSaveable`; OS-level Activity configuration recreation & background/foreground service transitions on device remain `BLOCKED` (no emulator). |
| **T10** | Refresh Single-Flight & Recovery | **PASS** | `AlphaNodeUiRobolectricTest` proves concurrent `refreshAllMarketQuotes` calls deduplicate to 1 batch and failure releases `isRefreshingMarket` cleanly for subsequent refreshes. |
| **T11** | Quote Provenance & Fail-Closed Execution | **PASS** | `AlphaNodeMaintenanceTest.t11_*` + `AlphaNodeUiRobolectricTest` confirm `SIMULATED`/`Catalog`/zero/NaN/`STALE` rejection, `SIMULATED / NOT LIVE` stock detail badge (never `LIVE 1M`), simulated buy blocking, and live provider trade unlock via fake repo. |
| **T12** | Deep Learning Telemetry Card | **PASS** | `AlphaNodeUiRobolectricTest.t12_*` verifies independent `dl_24h_countdown_chip`, `dl_24h_auto_switch`, and fake-only rejection of simulated/cross-UID exports; no live webhook calls made. |
| **T13** | Firestore Security Rules | **BLOCKED** | `node --check firestore.test.js` passes (exit 0) and `@firebase/rules-unit-testing` + `firebase` CLI exist, but `~/.cache/firebase/emulators` has no cached Firestore emulator binary (`NO_EMULATOR_CACHE`) and offline/non-deployed environment policy prevents downloading/deploying. **Run locally:** `npx firebase emulators:exec --project demo-no-project --only firestore "node --test firestore.test.js"`. |
| **T14** | Data Reconciliation | **PARTIAL PASS** | State wrappers (`CloudSnapshot`, `CloudCollectionState`) and fake repository update/pending distinction verified in unit/Robolectric tests; live multi-client write conflict & server rejection reconciliation requires Firestore emulator. |
| **T15** | Privacy & Secret Redaction | **PASS** | `AlphaNodeMaintenanceTest.t15_*` verifies `buildSanitizedFirestoreErrorPayload` strips UIDs/emails/paths/tokens, `scopeKeyForUid` hashes non-reversibly, and webhook validator rejects non-HTTPS/localhost/private/link-local hosts. |
| **T16** | Performance Profiling | **BLOCKED** | Container has no Android Emulator or ADB runtime; no baseline/post-change CPU, memory, frame, or recomposition metrics were recorded (`NOT RUN / BLOCKED`). **Profile locally** via Android Studio Profiler & Compose Layout Inspector on an emulator/device with `./gradlew :app:assembleDebug` + release/benchmark baseline. |

---

## 7. Next Steps for Local Android Studio / CI Execution

1. Run instrumentation tests on a physical device or AVD:  
   `./gradlew :app:connectedDebugAndroidTest --stacktrace`
2. Run Firestore rules emulator suite against `firestore.rules` (using `firebase.json` emulator port `8085`):  
   `FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 npx firebase emulators:exec --project demo-no-project --only firestore "node --test firestore.test.js"`
3. Collect cold/warm startup, tab-switch frame timings, heap telemetry, and recomposition counts under Android Studio Profiler with an identical synthetic dataset before releasing beyond mock/dev verification.
