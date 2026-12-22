package org.jellyfin.androidtv.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.CollectionType

interface UserViewsRepository {
	val views: Flow<Collection<BaseItemDto>>

	fun isSupported(collectionType: CollectionType?): Boolean
	fun allowViewSelection(collectionType: CollectionType?): Boolean
	fun allowGridView(collectionType: CollectionType?): Boolean
}

class UserViewsRepositoryImpl(
	private val api: ApiClient,
) : UserViewsRepository {
	// Home asks for the libraries from several rows at once; one answer is reused briefly
	// instead of sending the same request five times while Home loads.
	private val cacheLock = Mutex()
	private var cached: Triple<String, Long, Collection<BaseItemDto>>? = null

	override val views = flow {
		val key = "${api.baseUrl}|${api.accessToken}"
		val filteredViews = cacheLock.withLock {
			cached?.takeIf { it.first == key && android.os.SystemClock.elapsedRealtime() - it.second < CACHE_MILLIS }?.third
				?: run {
					val views by api.userViewsApi.getUserViews()
					views.items.filter { isSupported(it.collectionType) }
						.also { cached = Triple(key, android.os.SystemClock.elapsedRealtime(), it) }
				}
		}
		emit(filteredViews)
	}.flowOn(Dispatchers.IO)

	override fun isSupported(collectionType: CollectionType?) = collectionType !in unsupportedCollectionTypes
	override fun allowViewSelection(collectionType: CollectionType?) = collectionType !in disallowViewSelectionCollectionTypes
	override fun allowGridView(collectionType: CollectionType?) = collectionType !in disallowGridViewCollectionTypes

	private companion object {
		private const val CACHE_MILLIS = 30_000L

		private val unsupportedCollectionTypes = arrayOf(
			CollectionType.BOOKS,
			CollectionType.FOLDERS
		)

		private val disallowViewSelectionCollectionTypes = arrayOf(
			CollectionType.LIVETV,
			CollectionType.MUSIC,
			CollectionType.PHOTOS,
		)

		private val disallowGridViewCollectionTypes = arrayOf(
			CollectionType.LIVETV,
			CollectionType.MUSIC
		)
	}
}
