package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

/**
 * Pure non-PII diagnostic formatter for Firestore errors.
 * Never includes UID, email, emailVerified, tenantId, providerData, raw Firestore path, or raw exception messages.
 */
fun buildSanitizedFirestoreErrorPayload(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    authPresent: Boolean = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val summary = SyncDiagnostics.sanitizeErrorForLog(
        operation = operationType.value,
        error = rootError,
        pathPresent = !path.isNullOrBlank()
    )
    return "$summary auth_present=$authPresent"
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val sanitized = buildSanitizedFirestoreErrorPayload(
        exception = exception,
        operationType = operationType,
        path = path
    )
    runCatching { Log.e("FirestoreError", sanitized) }
    return sanitized
}

interface TradingCloudRepository {
    val sessionGenerationId: Long
    val boundUid: String?
    fun isSessionCurrent(): Boolean

    fun observeAccount(): Flow<CloudSnapshot<UserAccount?>>
    fun observePositions(): Flow<CloudSnapshot<List<PortfolioPosition>>>
    fun observeTradesState(): Flow<CloudCollectionState<TradeRecord>>
    fun observeAlertsState(): Flow<CloudCollectionState<PriceAlert>>
    fun observeEquityHistoryState(): Flow<CloudCollectionState<EquityPoint>>
    fun observeLimitOrdersState(): Flow<CloudCollectionState<LimitOrder>>
    fun observeAuditLogsState(): Flow<CloudCollectionState<AuditLogEntry>>

    fun observeTrades(): Flow<List<TradeRecord>>
    fun observeAlerts(): Flow<List<PriceAlert>>
    fun observeEquityHistory(): Flow<List<EquityPoint>>
    fun observeLimitOrders(): Flow<List<LimitOrder>>
    fun observeAuditLogs(): Flow<List<AuditLogEntry>>

    suspend fun ensureDefaultAccountAndPositions(todayDate: String): Result<Unit>
    suspend fun clearAllPositions(): Result<Unit>
    suspend fun purgePaperDataForLiveMode(): Result<Unit>
    suspend fun updateAccountFields(fields: Map<String, Any>): Result<Unit>
    suspend fun upsertPositionIfAbsent(symbol: String, name: String, category: String): Result<Unit>
    suspend fun updatePositionFields(symbol: String, fields: Map<String, Any>): Result<Unit>
    suspend fun deletePosition(symbol: String): Result<Unit>
    suspend fun recordTrade(
        symbol: String,
        action: String,
        orderType: String,
        priceUsd: Double,
        quantity: Double,
        valueUsd: Double,
        feeUsd: Double,
        realizedPnlUsd: Double,
        trailPct: Double,
        confidence: Double,
        reason: String,
        timeLabel: String,
        mode: String = "PAPER",
        expectedPriceUsd: Double = 0.0,
        slippageUsd: Double = 0.0,
        slippagePct: Double = 0.0,
        executionVenue: String = "PHONE",
        exchangeTxId: String = ""
    ): Result<Unit>
    suspend fun logAuditEvent(
        eventType: String,
        actor: String,
        symbol: String,
        summary: String,
        detail: String,
        timeLabel: String,
        expectedPriceUsd: Double = 0.0,
        executedPriceUsd: Double = 0.0,
        slippagePct: Double = 0.0,
        exchangeTxId: String = ""
    ): Result<Unit>
    suspend fun addPriceAlert(symbol: String, conditionType: String, threshold: Double, note: String): Result<Unit>
    suspend fun updatePriceAlert(alertId: String, fields: Map<String, Any>): Result<Unit>
    suspend fun deletePriceAlert(alertId: String): Result<Unit>
    suspend fun logEquityPoint(equityUsd: Double, cashUsd: Double, holdingsUsd: Double, timeLabel: String): Result<Unit>
    suspend fun clearEquityHistory(): Result<Unit>
    suspend fun clearAllTrades(): Result<Unit>
    suspend fun clearAllLimitOrders(): Result<Unit>

    suspend fun fetchAccountOnce(): UserAccount?
    suspend fun fetchPositionsOnce(): List<PortfolioPosition>
    suspend fun fetchAlertsOnce(): List<PriceAlert>
    suspend fun fetchActiveLimitOrdersOnce(): List<LimitOrder>

    suspend fun fetchAccountOnceStrict(): Result<UserAccount?>
    suspend fun fetchPositionsOnceStrict(): Result<List<PortfolioPosition>>
    suspend fun fetchActiveLimitOrdersOnceStrict(): Result<List<LimitOrder>>

    suspend fun addLimitOrder(
        symbol: String,
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        orderUsdAmount: Double,
        orderUnits: Double,
        sellAll: Boolean,
        trailingStopPct: Double,
        note: String
    ): Result<String>
    suspend fun updateLimitOrder(orderId: String, fields: Map<String, Any>): Result<Unit>
    suspend fun deleteLimitOrder(orderId: String): Result<Unit>
    suspend fun flushPendingWritesToGoogleAccount(): Result<Unit>
}

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    boundUidOverride: String? = null
) : TradingCloudRepository {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        boundUidOverride = null
    )

    override val sessionGenerationId: Long = SyncDiagnostics.nextSessionGenerationId()
    override val boundUid: String? = boundUidOverride ?: auth.currentUser?.uid

    override fun isSessionCurrent(): Boolean {
        val pinned = boundUid
        val live = auth.currentUser?.uid
        return !pinned.isNullOrBlank() && live == pinned
    }

    private fun requireUserId(): String {
        val pinned = boundUid
        val live = auth.currentUser?.uid
        if (pinned.isNullOrBlank() || live.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        if (live != pinned) {
            throw SessionMismatchException("Authenticated user changed; stale session repository blocked.")
        }
        return pinned
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }
    }

    override fun observeAccount(): Flow<CloudSnapshot<UserAccount?>> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            SyncDiagnostics.retryCloudListener(sessionCheck = { isSessionCurrent() }) {
                db.collection("users").document(uid)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        val account = if (snapshot.exists()) {
                            snapshot.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else {
                            null
                        }
                        CloudSnapshot(
                            value = account,
                            fromCache = snapshot.metadata.isFromCache,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                            sessionGenerationId = sessionGenerationId,
                            ownerUid = uid
                        )
                    }
            }.catch { error ->
                if (error is CancellationException) throw error
                if (isSessionCurrent()) {
                    handleFirestoreError(error, OperationType.GET, path)
                }
                throw error
            }
        )
    }

    override fun observePositions(): Flow<CloudSnapshot<List<PortfolioPosition>>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/positions"
        emitAll(
            SyncDiagnostics.retryCloudListener(sessionCheck = { isSessionCurrent() }) {
                db.collection("users").document(uid).collection("positions")
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        val items = snapshot.toObjects(
                            PortfolioPosition::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        CloudSnapshot(
                            value = items,
                            fromCache = snapshot.metadata.isFromCache,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                            sessionGenerationId = sessionGenerationId,
                            ownerUid = uid
                        )
                    }
            }.catch { error ->
                if (error is CancellationException) throw error
                if (isSessionCurrent()) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    private fun <T> observeCollectionState(
        collectionName: String,
        queryBuilder: (String) -> Query,
        mapper: (com.google.firebase.firestore.QuerySnapshot) -> List<T>
    ): Flow<CloudCollectionState<T>> = flow {
        emit(CloudCollectionState.Loading)
        val uid = try {
            requireUserId()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (cat, _) = SyncDiagnostics.classifyException(e)
            emit(CloudCollectionState.Error(cat, e.javaClass.simpleName))
            return@flow
        }
        val path = "users/$uid/$collectionName"
        emitAll(
            SyncDiagnostics.retryCloudListener(sessionCheck = { isSessionCurrent() }) {
                queryBuilder(uid)
                    .snapshots(MetadataChanges.INCLUDE)
                    .map { snapshot ->
                        val items = mapper(snapshot)
                        when {
                            snapshot.metadata.hasPendingWrites() -> CloudCollectionState.Pending(items)
                            snapshot.metadata.isFromCache -> CloudCollectionState.Cached(items)
                            else -> CloudCollectionState.Ready(items)
                        }
                    }
            }.catch { error ->
                if (error is CancellationException) throw error
                if (isSessionCurrent()) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                val (cat, _) = SyncDiagnostics.classifyException(error)
                val fsCode = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()?.code?.name ?: error.javaClass.simpleName
                emit(CloudCollectionState.Error(cat, fsCode))
            }
        )
    }

    override fun observeTradesState(): Flow<CloudCollectionState<TradeRecord>> =
        observeCollectionState(
            collectionName = "trades",
            queryBuilder = { uid ->
                db.collection("users").document(uid).collection("trades")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
            },
            mapper = { snapshot ->
                snapshot.toObjects(TradeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )

    override fun observeAlertsState(): Flow<CloudCollectionState<PriceAlert>> =
        observeCollectionState(
            collectionName = "alerts",
            queryBuilder = { uid ->
                db.collection("users").document(uid).collection("alerts")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
            },
            mapper = { snapshot ->
                snapshot.toObjects(PriceAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )

    override fun observeEquityHistoryState(): Flow<CloudCollectionState<EquityPoint>> =
        observeCollectionState(
            collectionName = "equity",
            queryBuilder = { uid ->
                db.collection("users").document(uid).collection("equity")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .limitToLast(360)
            },
            mapper = { snapshot ->
                snapshot.toObjects(EquityPoint::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )

    override fun observeLimitOrdersState(): Flow<CloudCollectionState<LimitOrder>> =
        observeCollectionState(
            collectionName = "limitOrders",
            queryBuilder = { uid ->
                db.collection("users").document(uid).collection("limitOrders")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
            },
            mapper = { snapshot ->
                snapshot.toObjects(LimitOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        )

    @Volatile
    private var latestAuditHash: String = "GENESIS"

    override fun observeAuditLogsState(): Flow<CloudCollectionState<AuditLogEntry>> =
        observeCollectionState(
            collectionName = "auditLogs",
            queryBuilder = { uid ->
                db.collection("users").document(uid).collection("auditLogs")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(120)
            },
            mapper = { snapshot ->
                val list = snapshot.toObjects(AuditLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                list.firstOrNull()?.entryHash?.takeIf { it.isNotBlank() }?.let {
                    latestAuditHash = it
                }
                list
            }
        )

    override fun observeTrades(): Flow<List<TradeRecord>> = observeTradesState().map { it.itemsOrEmpty() }
    override fun observeAlerts(): Flow<List<PriceAlert>> = observeAlertsState().map { it.itemsOrEmpty() }
    override fun observeEquityHistory(): Flow<List<EquityPoint>> = observeEquityHistoryState().map { it.itemsOrEmpty() }
    override fun observeLimitOrders(): Flow<List<LimitOrder>> = observeLimitOrdersState().map { it.itemsOrEmpty() }
    override fun observeAuditLogs(): Flow<List<AuditLogEntry>> = observeAuditLogsState().map { it.itemsOrEmpty() }

    override suspend fun ensureDefaultAccountAndPositions(todayDate: String): Result<Unit> {
        var docPath = "users/session"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val snap = userRef.get(Source.SERVER).await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayCurrency" to "USD",
                    "cashUsd" to 0.0,
                    "cashEur" to 0.0,
                    "cashGbp" to 0.0,
                    "cashJpy" to 0.0,
                    "cashCad" to 0.0,
                    "lockedGainsVaultUsd" to 0.0,
                    "startingBalanceUsd" to 0.0,
                    "dailyStartEquityUsd" to 0.0,
                    "dailyDate" to todayDate.take(20).padEnd(8, '0'),
                    "minConfidence" to 0.62,
                    "minRrRatio" to 1.35,
                    "riskPerTradePct" to 2.0,
                    "stopLossPct" to 2.5,
                    "trailingStopEnabled" to true,
                    "trailingStopPct" to 2.0,
                    "autoSellEnabled" to true,
                    "autoSellTargetPct" to 4.0,
                    "feePercent" to 0.10,
                    "maxBuyTrade" to 250.0,
                    "maxSellTrade" to 250.0,
                    "dailyLossLimit" to 50.0,
                    "autoTradeEnabled" to true,
                    "killSwitchActive" to false,
                    "pushAlertsEnabled" to true,
                    "biometricLockEnabled" to false,
                    "jointBotAccountEnabled" to false,
                    "cryptoBotCashUsd" to 0.0,
                    "expertBotCashUsd" to 0.0,
                    "expertCryptoBotCashUsd" to 0.0,
                    "aiBotStartingBalanceUsd" to 0.0,
                    "jointBotCashUsd" to 0.0,
                    "cryptoBotIncomeUsd" to 0.0,
                    "expertBotIncomeUsd" to 0.0,
                    "cryptoProceedsPoolUsd" to 0.0,
                    "vaultReservePct" to 60.0,
                    "customPaperCashUsd" to 0.0,
                    "outsideSavingsAccountName" to "",
                    "outsideSavingsTransferMethod" to "Bank / Venmo",
                    "aiAssessmentEnabled" to true,
                    "aiFullControlEnabled" to false,
                    "cryptoBotLiveRealMoney" to false,
                    "expertBotLiveRealMoney" to false,
                    "masterLiveRealMoney" to false,
                    "executionMode" to "PHONE",
                    "serverWorkerId" to "",
                    "serverWorkerStatus" to "STANDBY",
                    "serverHeartbeatEpochMs" to 0L,
                    "maxSlippageBps" to 35.0,
                    "slippageLimitFallbackEnabled" to true,
                    "lastDailySnapshotDate" to "",
                    "lastDailySnapshotEpochMs" to 0L,
                    "lastDailySnapshotSource" to "",
                    "lastRealizedGainsYtdUsd" to 0.0,
                    "lastUnrealizedLossesUsd" to 0.0,
                    "guardrailsManuallyLocked" to false,
                    "guardrailsUserEditedEpochMs" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()

                val defaultWatch = listOf(
                    Triple("BTC", "Bitcoin", "LAYER 1"),
                    Triple("ETH", "Ethereum", "LAYER 1"),
                    Triple("AAPL", "Apple Inc.", "TECH & AI"),
                    Triple("NVDA", "NVIDIA Corp.", "TECH & AI"),
                    Triple("SPY", "SPDR S&P 500 ETF", "ETFS")
                )
                for ((sym, name, cat) in defaultWatch) {
                    upsertPositionIfAbsent(sym, name, cat)
                }

                logEquityPoint(
                    equityUsd = 0.0,
                    cashUsd = 0.0,
                    holdingsUsd = 0.0,
                    timeLabel = "Initial"
                )
            } else {
                val legacyCryptoCash = snap.getDouble("cryptoBotCashUsd") ?: 0.0
                val legacyExpertCash = snap.getDouble("expertBotCashUsd") ?: 0.0
                val legacyExpertCryptoCash = snap.getDouble("expertCryptoBotCashUsd") ?: 0.0
                val legacyJointCash = snap.getDouble("jointBotCashUsd") ?: 0.0
                val legacyVaultUsd = snap.getDouble("lockedGainsVaultUsd") ?: 0.0
                val legacyVaultPct = snap.getDouble("vaultReservePct") ?: 0.0
                val legacyEur = snap.getDouble("cashEur") ?: 0.0
                val legacyGbp = snap.getDouble("cashGbp") ?: 0.0
                val legacyJpy = snap.getDouble("cashJpy") ?: 0.0
                val legacyCad = snap.getDouble("cashCad") ?: 0.0
                if (legacyCryptoCash != 0.0 || legacyExpertCash != 0.0 || legacyExpertCryptoCash != 0.0 ||
                    legacyJointCash != 0.0 || legacyVaultUsd != 0.0 || legacyVaultPct != 0.0 ||
                    legacyEur != 0.0 || legacyGbp != 0.0 || legacyJpy != 0.0 || legacyCad != 0.0
                ) {
                    val currentCash = snap.getDouble("cashUsd") ?: 0.0
                    userRef.update(
                        mapOf(
                            "cashUsd" to currentCash,
                            "cashEur" to 0.0,
                            "cashGbp" to 0.0,
                            "cashJpy" to 0.0,
                            "cashCad" to 0.0,
                            "cryptoBotCashUsd" to 0.0,
                            "expertBotCashUsd" to 0.0,
                            "expertCryptoBotCashUsd" to 0.0,
                            "jointBotCashUsd" to 0.0,
                            "lockedGainsVaultUsd" to 0.0,
                            "vaultReservePct" to 0.0,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun clearAllPositions(): Result<Unit> {
        var collPath = "users/session/positions"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/positions"
            val posSnap = db.collection("users").document(uid).collection("positions").get().await()
            val resetPayload = mapOf(
                "quantity" to 0.0,
                "entryPriceUsd" to 0.0,
                "trailingArmed" to false,
                "trailingHwmUsd" to 0.0,
                "trailingTriggerUsd" to 0.0,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            for (chunk in posSnap.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.update(doc.reference, resetPayload)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, collPath)
            Result.failure(e)
        }
    }

    override suspend fun purgePaperDataForLiveMode(): Result<Unit> {
        var docPath = "users/session"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "cashUsd" to 0.0,
                    "cashEur" to 0.0,
                    "cashGbp" to 0.0,
                    "cashJpy" to 0.0,
                    "cashCad" to 0.0,
                    "lockedGainsVaultUsd" to 0.0,
                    "cryptoBotCashUsd" to 0.0,
                    "expertBotCashUsd" to 0.0,
                    "expertCryptoBotCashUsd" to 0.0,
                    "jointBotCashUsd" to 0.0,
                    "cryptoBotIncomeUsd" to 0.0,
                    "expertBotIncomeUsd" to 0.0,
                    "cryptoProceedsPoolUsd" to 0.0,
                    "startingBalanceUsd" to 0.0,
                    "dailyStartEquityUsd" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val posSnap = userRef.collection("positions").get().await()
            val posResetPayload = mapOf(
                "quantity" to 0.0,
                "entryPriceUsd" to 0.0,
                "trailingArmed" to false,
                "trailingHwmUsd" to 0.0,
                "trailingTriggerUsd" to 0.0,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            for (chunk in posSnap.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.update(doc.reference, posResetPayload)
                }
                batch.commit().await()
            }

            val tradesSnap = userRef.collection("trades").whereEqualTo("mode", "PAPER").get().await()
            for (chunk in tradesSnap.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            clearEquityHistory()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateAccountFields(fields: Map<String, Any>): Result<Unit> {
        var docPath = "users/session"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val updateMap = fields.toMutableMap()
            updateMap["updatedAt"] = FieldValue.serverTimestamp()
            userRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun upsertPositionIfAbsent(
        symbol: String,
        name: String,
        category: String
    ): Result<Unit> {
        val symId = sanitizeId(symbol.uppercase())
        var docPath = "users/session/positions/$symId"
        return try {
            val uid = requireUserId()
            val posRef = db.collection("users").document(uid).collection("positions").document(symId)
            docPath = posRef.path
            val snap = posRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "symbol" to symbol.uppercase().take(14),
                    "name" to name.ifBlank { symbol.uppercase() }.take(80),
                    "category" to category.ifBlank { "TECH & AI" }.take(40),
                    "quantity" to 0.0,
                    "entryPriceUsd" to 0.0,
                    "customStopLossPct" to 0.0,
                    "customTrailingStopPct" to 0.0,
                    "trailingArmed" to false,
                    "trailingPct" to 2.0,
                    "trailingHwmUsd" to 0.0,
                    "trailingTriggerUsd" to 0.0,
                    "aiAction" to "WAIT",
                    "aiConfidence" to 0.0,
                    "aiRiskPct" to 2.5,
                    "aiRewardPct" to 3.5,
                    "aiRewardToRisk" to 1.4,
                    "aiSuggestedUsd" to 0.0,
                    "aiPlan" to "Tap ASK AI for a deep risk/reward trade plan.",
                    "aiRiskNote" to "Not analyzed yet.",
                    "aiReason" to "Waiting for first Gemini evaluation.",
                    "aiTime" to "Never",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                posRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updatePositionFields(symbol: String, fields: Map<String, Any>): Result<Unit> {
        val symId = sanitizeId(symbol.uppercase())
        var docPath = "users/session/positions/$symId"
        return try {
            val uid = requireUserId()
            val posRef = db.collection("users").document(uid).collection("positions").document(symId)
            docPath = posRef.path
            val updateMap = fields.toMutableMap()
            updateMap["updatedAt"] = FieldValue.serverTimestamp()
            posRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deletePosition(symbol: String): Result<Unit> {
        val symId = sanitizeId(symbol.uppercase())
        var docPath = "users/session/positions/$symId"
        return try {
            val uid = requireUserId()
            val posRef = db.collection("users").document(uid).collection("positions").document(symId)
            docPath = posRef.path
            posRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordTrade(
        symbol: String,
        action: String,
        orderType: String,
        priceUsd: Double,
        quantity: Double,
        valueUsd: Double,
        feeUsd: Double,
        realizedPnlUsd: Double,
        trailPct: Double,
        confidence: Double,
        reason: String,
        timeLabel: String,
        mode: String,
        expectedPriceUsd: Double,
        slippageUsd: Double,
        slippagePct: Double,
        executionVenue: String,
        exchangeTxId: String
    ): Result<Unit> {
        var docPath = "users/session/trades"
        return try {
            val uid = requireUserId()
            val tradeRef = db.collection("users").document(uid).collection("trades").document()
            docPath = tradeRef.path
            val validMode = if (mode in listOf("PAPER", "KRAKEN_LIVE")) mode else "PAPER"
            val validVenue = if (executionVenue in listOf("PHONE", "CLOUD")) executionVenue else "PHONE"
            val payload = mapOf(
                "userId" to uid,
                "symbol" to symbol.uppercase().take(14),
                "action" to if (action in listOf("BUY", "SELL", "TRAIL-STOP")) action else "BUY",
                "orderType" to if (orderType in listOf("MARKET", "MARKET+TRAIL", "LIMIT_BUY", "LIMIT_SELL", "TRAILING_STOP_SELL", "TRAILING_STOP", "STOP_LOSS", "TAKE_PROFIT")) orderType else "MARKET",
                "mode" to validMode,
                "priceUsd" to priceUsd.coerceIn(0.000001, 100000000.0),
                "quantity" to quantity.coerceIn(0.000001, 1000000000.0),
                "valueUsd" to valueUsd.coerceIn(0.0, 1000000000.0),
                "feeUsd" to feeUsd.coerceIn(0.0, 10000000.0),
                "realizedPnlUsd" to realizedPnlUsd.coerceIn(-1000000000.0, 1000000000.0),
                "trailPct" to trailPct.coerceIn(0.0, 95.0),
                "confidence" to confidence.coerceIn(0.0, 1.0),
                "reason" to reason.take(500),
                "timeLabel" to timeLabel.ifBlank { "Now" }.take(40),
                "expectedPriceUsd" to expectedPriceUsd.coerceIn(0.0, 100000000.0),
                "slippageUsd" to slippageUsd.coerceIn(-10000000.0, 10000000.0),
                "slippagePct" to slippagePct.coerceIn(-100.0, 100.0),
                "executionVenue" to validVenue,
                "exchangeTxId" to exchangeTxId.take(80),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            tradeRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun logAuditEvent(
        eventType: String,
        actor: String,
        symbol: String,
        summary: String,
        detail: String,
        timeLabel: String,
        expectedPriceUsd: Double,
        executedPriceUsd: Double,
        slippagePct: Double,
        exchangeTxId: String
    ): Result<Unit> {
        var docPath = "users/session/auditLogs"
        return try {
            val uid = requireUserId()
            val auditRef = db.collection("users").document(uid).collection("auditLogs").document()
            docPath = auditRef.path
            val safeEventType = if (eventType in listOf(
                    "ORDER_FILLED", "ORDER_BLOCKED", "MODE_SWITCH",
                    "KILL_SWITCH", "BALANCE_SYNC", "DAILY_SNAPSHOT", "SERVER_HEARTBEAT", "SYSTEM_ERROR"
                )
            ) eventType else "ORDER_FILLED"
            val safeActor = if (actor in listOf("PHONE_DESK", "PHONE_BG_SERVICE", "CLOUD_SERVER")) actor else "PHONE_DESK"
            val safeSymbol = symbol.uppercase().take(14)
            val safeSummary = summary.ifBlank { safeEventType }.take(300)
            val safeDetail = detail.take(600)
            val safeTxId = exchangeTxId.take(80)
            val safeTime = timeLabel.ifBlank { "Now" }.take(40)
            val prevHash = latestAuditHash.ifBlank { "GENESIS" }.take(128)
            val entryHash = SlippageAndAuditTracker.computeAuditEntryHash(
                prevHash = prevHash,
                userId = uid,
                actor = safeActor,
                eventType = safeEventType,
                symbol = safeSymbol,
                summary = safeSummary,
                exchangeTxId = safeTxId,
                timeLabel = safeTime
            )
            latestAuditHash = entryHash

            val payload = mapOf(
                "userId" to uid,
                "eventType" to safeEventType,
                "actor" to safeActor,
                "symbol" to safeSymbol,
                "summary" to safeSummary,
                "detail" to safeDetail,
                "expectedPriceUsd" to expectedPriceUsd.coerceIn(0.0, 100000000.0),
                "executedPriceUsd" to executedPriceUsd.coerceIn(0.0, 100000000.0),
                "slippagePct" to slippagePct.coerceIn(-100.0, 100.0),
                "exchangeTxId" to safeTxId,
                "entryHash" to entryHash,
                "prevHash" to prevHash,
                "timeLabel" to safeTime,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            auditRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addPriceAlert(
        symbol: String,
        conditionType: String,
        threshold: Double,
        note: String
    ): Result<Unit> {
        var docPath = "users/session/alerts"
        return try {
            val uid = requireUserId()
            val alertRef = db.collection("users").document(uid).collection("alerts").document()
            docPath = alertRef.path
            val validCond = if (conditionType in listOf("PRICE_ABOVE", "PRICE_BELOW", "RSI_BELOW", "RSI_ABOVE")) {
                conditionType
            } else {
                "PRICE_ABOVE"
            }
            val payload = mapOf(
                "userId" to uid,
                "symbol" to symbol.uppercase().take(14),
                "conditionType" to validCond,
                "threshold" to threshold.coerceIn(0.01, 100000000.0),
                "active" to true,
                "triggeredCount" to 0,
                "lastTriggeredLabel" to "Never",
                "note" to note.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            alertRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updatePriceAlert(alertId: String, fields: Map<String, Any>): Result<Unit> {
        var docPath = "users/session/alerts/$alertId"
        return try {
            val uid = requireUserId()
            require(alertId.isNotBlank()) { "Alert ID cannot be blank" }
            val alertRef = db.collection("users").document(uid).collection("alerts").document(alertId)
            docPath = alertRef.path
            val updateMap = fields.toMutableMap()
            updateMap["updatedAt"] = FieldValue.serverTimestamp()
            alertRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deletePriceAlert(alertId: String): Result<Unit> {
        var docPath = "users/session/alerts/$alertId"
        return try {
            val uid = requireUserId()
            require(alertId.isNotBlank()) { "Alert ID cannot be blank" }
            val alertRef = db.collection("users").document(uid).collection("alerts").document(alertId)
            docPath = alertRef.path
            alertRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun logEquityPoint(
        equityUsd: Double,
        cashUsd: Double,
        holdingsUsd: Double,
        timeLabel: String
    ): Result<Unit> {
        var docPath = "users/session/equity"
        return try {
            val uid = requireUserId()
            val eqRef = db.collection("users").document(uid).collection("equity").document()
            docPath = eqRef.path
            val payload = mapOf(
                "userId" to uid,
                "equityUsd" to equityUsd.coerceIn(0.0, 10000000000.0),
                "cashUsd" to cashUsd.coerceIn(0.0, 10000000000.0),
                "holdingsUsd" to holdingsUsd.coerceIn(0.0, 10000000000.0),
                "timeLabel" to timeLabel.ifBlank { "Now" }.take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            eqRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun clearEquityHistory(): Result<Unit> {
        var collPath = "users/session/equity"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/equity"
            val docs = db.collection("users").document(uid).collection("equity").get().await()
            for (chunk in docs.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collPath)
            Result.failure(e)
        }
    }

    override suspend fun clearAllTrades(): Result<Unit> {
        var collPath = "users/session/trades"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/trades"
            val docs = db.collection("users").document(uid).collection("trades").get().await()
            for (chunk in docs.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collPath)
            Result.failure(e)
        }
    }

    override suspend fun clearAllLimitOrders(): Result<Unit> {
        var collPath = "users/session/limitOrders"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/limitOrders"
            val docs = db.collection("users").document(uid).collection("limitOrders").get().await()
            for (chunk in docs.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collPath)
            Result.failure(e)
        }
    }

    override suspend fun fetchAccountOnceStrict(): Result<UserAccount?> {
        var docPath = "users/session"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val snap = db.collection("users").document(uid).get(Source.SERVER).await()
            val account = if (snap.exists()) {
                snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    override suspend fun fetchPositionsOnceStrict(): Result<List<PortfolioPosition>> {
        var collPath = "users/session/positions"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/positions"
            val snap = db.collection("users").document(uid).collection("positions").get(Source.SERVER).await()
            val items = snap.toObjects(PortfolioPosition::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collPath)
            Result.failure(e)
        }
    }

    override suspend fun fetchActiveLimitOrdersOnceStrict(): Result<List<LimitOrder>> {
        var collPath = "users/session/limitOrders"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/limitOrders"
            val snap = db.collection("users").document(uid)
                .collection("limitOrders")
                .whereEqualTo("status", "ACTIVE")
                .get(Source.SERVER)
                .await()
            val items = snap.toObjects(LimitOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collPath)
            Result.failure(e)
        }
    }

    override suspend fun fetchAccountOnce(): UserAccount? = fetchAccountOnceStrict().getOrNull()

    override suspend fun fetchPositionsOnce(): List<PortfolioPosition> =
        fetchPositionsOnceStrict().getOrDefault(emptyList())

    override suspend fun fetchAlertsOnce(): List<PriceAlert> {
        var collPath = "users/session/alerts"
        return try {
            val uid = requireUserId()
            collPath = "users/$uid/alerts"
            val snap = db.collection("users").document(uid).collection("alerts").get(Source.SERVER).await()
            snap.toObjects(PriceAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collPath)
            emptyList()
        }
    }

    override suspend fun addLimitOrder(
        symbol: String,
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        orderUsdAmount: Double,
        orderUnits: Double,
        sellAll: Boolean,
        trailingStopPct: Double,
        note: String
    ): Result<String> {
        var docPath = "users/session/limitOrders"
        return try {
            val uid = requireUserId()
            val orderRef = db.collection("users").document(uid).collection("limitOrders").document()
            docPath = orderRef.path
            val validSide = if (side.uppercase() == "SELL") "SELL" else "BUY"
            val validCond = if (triggerCondition.uppercase() == "AT_OR_ABOVE") "AT_OR_ABOVE" else "AT_OR_BELOW"
            val payload = mapOf(
                "userId" to uid,
                "symbol" to symbol.uppercase().take(14),
                "side" to validSide,
                "triggerCondition" to validCond,
                "targetPriceUsd" to targetPriceUsd.coerceIn(0.000001, 100000000.0),
                "orderUsdAmount" to orderUsdAmount.coerceIn(0.0, 1000000000.0),
                "orderUnits" to orderUnits.coerceIn(0.0, 1000000000.0),
                "sellAll" to sellAll,
                "trailingStopPct" to trailingStopPct.coerceIn(0.0, 95.0),
                "status" to "ACTIVE",
                "note" to note.take(240),
                "executedPriceUsd" to 0.0,
                "executedTimeLabel" to "Pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            orderRef.set(payload).await()
            Result.success(orderRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateLimitOrder(orderId: String, fields: Map<String, Any>): Result<Unit> {
        var docPath = "users/session/limitOrders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank()) { "Limit order ID cannot be blank" }
            val orderRef = db.collection("users").document(uid).collection("limitOrders").document(orderId)
            docPath = orderRef.path
            val updateMap = fields.toMutableMap()
            updateMap["updatedAt"] = FieldValue.serverTimestamp()
            orderRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteLimitOrder(orderId: String): Result<Unit> {
        var docPath = "users/session/limitOrders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank()) { "Limit order ID cannot be blank" }
            val orderRef = db.collection("users").document(uid).collection("limitOrders").document(orderId)
            docPath = orderRef.path
            orderRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun fetchActiveLimitOrdersOnce(): List<LimitOrder> =
        fetchActiveLimitOrdersOnceStrict().getOrDefault(emptyList())

    override suspend fun flushPendingWritesToGoogleAccount(): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .update(mapOf("updatedAt" to FieldValue.serverTimestamp()))
                .await()
            db.waitForPendingWrites().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/session")
            Result.failure(e)
        }
    }
}
