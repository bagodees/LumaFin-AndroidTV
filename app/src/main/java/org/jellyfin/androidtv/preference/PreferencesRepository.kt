package org.jellyfin.androidtv.preference

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jellyfin.sdk.api.client.ApiClient
import kotlin.collections.set

/**
 * Repository to access special preference stores.
 */
class PreferencesRepository(
	private val api: ApiClient,
	private val liveTvPreferences: LiveTvPreferences,
) {
	private val libraryPreferences = mutableMapOf<String, LibraryPreferences>()

	fun getLibraryPreferences(preferencesId: String): LibraryPreferences {
		val store = libraryPreferences[preferencesId] ?: LibraryPreferences(preferencesId, api)

		libraryPreferences[preferencesId] = store

		// FIXME: Make [getLibraryPreferences] suspended when usages are converted to Kotlin
		if (store.shouldUpdate) runBlocking { store.update() }

		return store
	}

	private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
	private var liveTvUpdate: kotlinx.coroutines.Job? = null

	@Suppress("RedundantSuspendModifier")
	suspend fun onSessionChanged() {
		clearSessionState()
		// Only Live TV uses these, so signing in no longer waits for them
		liveTvUpdate = scope.launch {
			try {
				liveTvPreferences.update()
			} catch (err: kotlinx.coroutines.CancellationException) {
				throw err
			} catch (err: Exception) {
				timber.log.Timber.w(err, "Unable to refresh Live TV display preferences")
			}
		}
	}

	fun clearSessionState() {
		liveTvUpdate?.cancel()
		libraryPreferences.values.forEach { it.clearCache() }
		libraryPreferences.clear()
		liveTvPreferences.clearCache()
	}
}
