package org.jellyfin.androidtv.data.model

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.UserItemDataDto
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The latest watch state the server sent in its UserDataChanged messages.
 *
 * Right after playback stops, the server's item answers can lag behind its own message for most of a minute, so the
 * details page showed (and resumed from) an older position. The message already has the server's rules applied
 * (very early stops, finished items, played or unplayed), and it also arrives for progress made on another device, so
 * the newest message wins over an item answer for a short while. After that the item answers are trusted again.
 */
class RecentUserData(
	private val keepFor: Duration = KEEP_FOR,
	private val now: () -> Instant = Instant::now,
) {
	private data class Entry(val userId: UUID, val data: UserItemDataDto, val receivedAt: Instant)

	private val entries = ConcurrentHashMap<UUID, Entry>()
	private val _updates = MutableSharedFlow<UUID>(extraBufferCapacity = 32)

	/** Item ids whose watch state just changed. */
	val updates: SharedFlow<UUID> = _updates.asSharedFlow()

	fun record(userId: UUID, userData: List<UserItemDataDto>) {
		val receivedAt = now()
		for (data in userData) {
			entries[data.itemId] = Entry(userId, data, receivedAt)
			_updates.tryEmit(data.itemId)
		}
	}

	/** The server's latest message for [itemId], if it's recent and for [userId]. */
	fun latest(userId: UUID?, itemId: UUID): UserItemDataDto? {
		val entry = entries[itemId] ?: return null
		if (userId == null || entry.userId != userId) return null
		if (Duration.between(entry.receivedAt, now()) > keepFor) {
			entries.remove(itemId, entry)
			return null
		}
		return entry.data
	}

	/** [item] with the newer watch state from a recent message; an answer that is already newer is kept. */
	fun apply(userId: UUID?, item: BaseItemDto): BaseItemDto {
		val latest = latest(userId, item.id) ?: return item
		val current = item.userData ?: return item.copy(userData = latest)
		if (current == latest) return item
		val currentPlayed = current.lastPlayedDate
		val latestPlayed = latest.lastPlayedDate
		if (currentPlayed != null && latestPlayed != null && currentPlayed.isAfter(latestPlayed)) return item
		return item.copy(userData = latest.copy(key = current.key))
	}

	fun clear() = entries.clear()

	companion object {
		val KEEP_FOR: Duration = Duration.ofMinutes(10)
	}
}
