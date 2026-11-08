package org.jellyfin.androidtv.auth.pin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.auth.model.Server
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.quickConnectApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.authenticateUserByName
import org.jellyfin.sdk.api.client.extensions.authenticateWithQuickConnect
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.AuthenticationResult
import timber.log.Timber
import java.util.UUID

enum class RecoveryResult { RECOVERED, WRONG_PASSWORD, OTHER_USER, UNAVAILABLE }

/**
 * "Forgot PIN?" (#98): proves who you are to the server without touching the TV's own sign-in. The check
 * signs in from a throwaway device ID and signs that out at once, so the account's session here keeps working.
 */
class PinRecovery(
	private val jellyfin: Jellyfin,
	private val defaultDeviceInfo: DeviceInfo,
	private val pinLock: PinLock,
) {
	private fun checkApi(server: Server): ApiClient = jellyfin.createApi(
		baseUrl = server.address,
		deviceInfo = defaultDeviceInfo.copy(id = "pin-check-${UUID.randomUUID()}"),
	)

	suspend fun withPassword(server: Server, userId: UUID, username: String, password: String): RecoveryResult =
		withContext(Dispatchers.IO) {
			val api = checkApi(server)
			try {
				finish(api, server, userId, api.userApi.authenticateUserByName(username, password).content)
			} catch (err: InvalidStatusException) {
				if (err.status == 401) RecoveryResult.WRONG_PASSWORD else RecoveryResult.UNAVAILABLE
			} catch (err: ApiClientException) {
				Timber.w(err, "PIN recovery could not reach the server")
				RecoveryResult.UNAVAILABLE
			}
		}

	/** A Quick Connect request for accounts without a password. Null when the server has it turned off. */
	suspend fun startQuickConnect(server: Server): QuickConnectCheck? = withContext(Dispatchers.IO) {
		val api = checkApi(server)
		try {
			val result = api.quickConnectApi.initiateQuickConnect().content
			QuickConnectCheck(api, result.code, result.secret)
		} catch (err: ApiClientException) {
			Timber.w(err, "Quick Connect isn't available for PIN recovery")
			null
		}
	}

	/** Null while still waiting for approval. */
	suspend fun pollQuickConnect(server: Server, userId: UUID, check: QuickConnectCheck): RecoveryResult? =
		withContext(Dispatchers.IO) {
			try {
				if (!check.api.quickConnectApi.getQuickConnectState(check.secret).content.authenticated) return@withContext null
				finish(check.api, server, userId, check.api.userApi.authenticateWithQuickConnect(check.secret).content)
			} catch (err: ApiClientException) {
				Timber.w(err, "Quick Connect check for PIN recovery failed")
				RecoveryResult.UNAVAILABLE
			}
		}

	private suspend fun finish(api: ApiClient, server: Server, userId: UUID, result: AuthenticationResult): RecoveryResult {
		val token = result.accessToken
		if (token != null) runCatching {
			api.update(accessToken = token)
			api.sessionApi.reportSessionEnded()
		}.onFailure { Timber.w(it, "Could not sign out the PIN check session") }
		if (result.user?.id != userId) return RecoveryResult.OTHER_USER
		pinLock.recovered(server.id, userId)
		return RecoveryResult.RECOVERED
	}
}

class QuickConnectCheck(internal val api: ApiClient, val code: String, internal val secret: String)
