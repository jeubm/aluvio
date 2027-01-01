package com.nuvio.tv.data.simkl

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SimklAuthRepository(
    private val apiClient: SimklApiClient,
    private val configuration: SimklApiConfiguration,
    private val storage: SimklAuthStorage,
    private val nowEpochMs: () -> Long = System::currentTimeMillis
) {
    @Inject
    constructor(
        apiClient: SimklApiClient,
        configuration: SimklApiConfiguration,
        storage: SimklAuthStorage
    ) : this(apiClient, configuration, storage, System::currentTimeMillis)

    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    val state: StateFlow<SimklAuthState> = storage.state

    fun hasRequiredCredentials(): Boolean = configuration.clientId.isNotBlank()

    suspend fun startPinAuth(): SimklPinSession = mutex.withLock {
        val authScope = storage.currentScope()
        if (!hasRequiredCredentials()) throw SimklAuthException(SimklAuthError.MISSING_CLIENT_ID)
        val response = executeAuthRequest(
            SimklApiRequest(
                method = SimklHttpMethod.POST,
                path = "/oauth2/device",
                body = buildJsonObject {
                    put("client_id", configuration.clientId)
                    put("scope", "media:read media:write")
                }.toString(),
                requiresAuthentication = false
            )
        )
        val payload = decodePinResponse(response.body)
        val userCode = payload.userCode?.trim()?.takeIf(String::isNotBlank)
        val deviceCode = payload.deviceCode?.trim()?.takeIf(String::isNotBlank)
        val verificationUri = (payload.verificationUriComplete ?: payload.verificationUri)
            ?.trim()
            ?.takeIf(String::isNotBlank)
        val expiresIn = payload.expiresIn?.takeIf { it > 0L }
        val interval = payload.interval?.coerceAtLeast(1)
        if (userCode == null || deviceCode == null || verificationUri == null || expiresIn == null || interval == null) {
            throw SimklAuthException(SimklAuthError.INVALID_PIN_RESPONSE)
        }
        val session = SimklPinSession(
            userCode = userCode,
            verificationUri = verificationUri,
            expiresAtEpochMs = nowEpochMs() + expiresIn * 1_000L,
            intervalSeconds = interval,
            deviceCode = deviceCode
        )
        if (!storage.savePinSession(session, authScope)) {
            throw SimklAuthException(SimklAuthError.PIN_INVALIDATED)
        }
        session
    }

    suspend fun pollPin(): SimklPinPollResult = mutex.withLock {
        val authScope = storage.currentScope()
        val session = storage.state.value.pinSession ?: return@withLock SimklPinPollResult.Invalidated
        if (nowEpochMs() >= session.expiresAtEpochMs) {
            storage.clearPinSession(SimklAuthError.PIN_EXPIRED, authScope)
            return@withLock SimklPinPollResult.Expired
        }
        if (session.deviceCode.isBlank()) {
            storage.clearPinSession(SimklAuthError.PIN_INVALIDATED, authScope)
            return@withLock SimklPinPollResult.Invalidated
        }
        val response = try {
            apiClient.execute(
                SimklApiRequest(
                    method = SimklHttpMethod.POST,
                    path = "/oauth2/token",
                    body = buildJsonObject {
                        put("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                        put("client_id", configuration.clientId)
                        put("device_code", session.deviceCode)
                    }.toString(),
                    requiresAuthentication = false,
                    retryPolicy = SimklRetryPolicy.NEVER
                )
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: SimklApiException) {
            return@withLock when (error.errorCode) {
                "authorization_pending" -> SimklPinPollResult.Pending
                "slow_down" -> {
                    storage.savePinSession(session.copy(intervalSeconds = session.intervalSeconds + 5), authScope)
                    SimklPinPollResult.Pending
                }
                "expired_token", "access_denied" -> {
                    storage.clearPinSession(SimklAuthError.PIN_EXPIRED, authScope)
                    SimklPinPollResult.Expired
                }
                else -> throw SimklAuthException(SimklAuthError.NETWORK, error)
            }
        }
        val payload = decodePinResponse(response.body)
        val token = payload.accessToken?.trim()?.takeIf(String::isNotBlank)
            ?: throw SimklAuthException(SimklAuthError.INVALID_PIN_RESPONSE)
        if (!storage.completePinAuthorization(token, authScope)) {
            return@withLock SimklPinPollResult.Invalidated
        }
        payload.refreshToken?.takeIf(String::isNotBlank)?.let { storage.saveRefreshToken(it, authScope) }
        try {
            refreshUserSettings(scope = authScope)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            Unit
        }
        SimklPinPollResult.Authorized
    }

    suspend fun refreshUserSettings(
        activityWatermark: String? = null,
        scope: SimklAuthScope = storage.currentScope()
    ): String? {
        if (!storage.isCurrent(scope) || !storage.state.value.isAuthenticated) return null
        val response = apiClient.execute(
            request = SimklApiRequest(SimklHttpMethod.POST, "/users/settings"),
            expectedAuthScope = scope
        )
        val settings = runCatching { json.decodeFromString<SimklUserSettingsResponse>(response.body) }.getOrNull()
            ?: return null
        val username = settings.user?.name?.trim()?.takeIf(String::isNotBlank)
        val accountType = settings.account?.type?.trim()?.takeIf(String::isNotBlank)
        val saved = storage.saveIdentity(
            username = username,
            accountId = settings.account?.id,
            accountType = accountType,
            settingsActivityWatermark = activityWatermark,
            scope = scope
        )
        return username.takeIf { saved }
    }

    /**
     * The plan the account is on, read from `/users/settings` when the stored plan is unknown or does
     * not prove Pro or VIP.
     *
     * Used to check the rewatch setting at the moment the user enables it. A read that fails gives back
     * the stored plan instead of throwing, so a network hiccup cannot break the settings screen: the
     * caller only needs to know whether rewatches are selectable at all.
     */
    suspend fun ensurePlanLoaded(): String? {
        val authScope = storage.currentScope()
        val current = storage.state.value
        if (!storage.isCurrent(authScope) || !current.isAuthenticated) return current.accountType
        if (isSimklRewatchPlanEligible(current.accountType)) return current.accountType
        try {
            refreshUserSettings(scope = authScope)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            Unit
        }
        return storage.state.value.accountType
    }

    /**
     * Corrects the cached plan when the account says rewatches are not part of it.
     *
     * Simkl answers a stop with `rewatch_status: "pro_required"` when the account can no longer record
     * rewatches, and its guide names that answer as the moment to correct the cached plan. Without the
     * correction every rewatch decision would keep being made against a plan the account no longer has,
     * so the flag would keep going out and each rewatch would be dropped.
     *
     * Only the plan is written. The user's own setting and the sessions already on their account are
     * left alone, so an account that resubscribes finds everything as it was: a plan that does not
     * prove Pro or VIP is read again, which is where the upgrade is picked up.
     *
     * Answers whether the plan was corrected, so a caller can tell a real correction from an account
     * that was on a plan without rewatches already.
     *
     * The scope is read here rather than passed in, so the method stays a plain call for the caller
     * that only knows the answer it got.
     */
    suspend fun markPlanAsFree(): Boolean {
        val authScope = storage.currentScope()
        if (!storage.isCurrent(authScope) || !storage.state.value.isAuthenticated) return false
        val current = storage.state.value
        if (!isSimklRewatchPlanEligible(current.accountType)) return false
        return storage.saveIdentity(
            username = current.username,
            accountId = current.accountId,
            accountType = SIMKL_FREE_PLAN,
            scope = authScope
        )
    }

    suspend fun synchronizeUserSettings(activityWatermark: String?) {
        val authScope = storage.currentScope()
        if (!storage.state.value.isAuthenticated) return
        try {
            when (simklSettingsRefreshAction(storage.state.value, activityWatermark)) {
                SimklSettingsRefreshAction.NONE -> Unit
                SimklSettingsRefreshAction.RECORD_WATERMARK -> {
                    storage.recordSettingsActivityWatermark(requireNotNull(activityWatermark), authScope)
                }
                SimklSettingsRefreshAction.FETCH -> refreshUserSettings(activityWatermark, authScope)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            Unit
        }
    }

    fun cancelPinAuth() = storage.clearPinSession()

    fun disconnect() = storage.clearAuth()

    private suspend fun executeAuthRequest(request: SimklApiRequest): SimklApiResponse = try {
        apiClient.execute(request)
    } catch (error: CancellationException) {
        throw error
    } catch (error: SimklAuthException) {
        throw error
    } catch (error: Throwable) {
        throw SimklAuthException(SimklAuthError.NETWORK, error)
    }

    private fun decodePinResponse(body: String): SimklPinResponse =
        runCatching { json.decodeFromString<SimklPinResponse>(body) }
            .getOrElse { throw SimklAuthException(SimklAuthError.INVALID_PIN_RESPONSE, it) }
}
