package org.jellyfin.androidtv.data

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.data.model.RecentUserData
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class RecentUserDataTests : FunSpec({
	val user = UUID.randomUUID()
	val itemId = UUID.randomUUID()
	val started = LocalDateTime.of(2026, 12, 24, 14, 0)

	fun data(ticks: Long, played: Boolean = false, lastPlayed: LocalDateTime? = started) = UserItemDataDto(
		playbackPositionTicks = ticks, playCount = if (played) 1 else 0, isFavorite = false, played = played,
		lastPlayedDate = lastPlayed, key = "key", itemId = itemId,
	)
	fun item(userData: UserItemDataDto?) = BaseItemDto(id = itemId, type = BaseItemKind.MOVIE, userData = userData)

	var clock = Instant.parse("2026-12-24T21:18:28Z")
	val store = RecentUserData(now = { clock })

	beforeEach { store.clear(); clock = Instant.parse("2026-12-24T21:18:28Z") }

	test("a stale item answer gets the position the server sent after the stop") {
		// Stopped at 22:43; the item answer still said 21:56
		store.record(user, listOf(data(13_635_270_000, lastPlayed = started.plusMinutes(23))))
		val fresh = store.apply(user, item(data(13_160_000_000)))
		fresh.userData?.playbackPositionTicks shouldBe 13_635_270_000
	}

	test("the server's rules for early stops and finished titles come through as sent") {
		store.record(user, listOf(data(0, played = true, lastPlayed = started.plusMinutes(100))))
		val finished = store.apply(user, item(data(60_000_000_000)))
		finished.userData?.played shouldBe true
		finished.userData?.playbackPositionTicks shouldBe 0
	}

	test("progress made later on another device wins") {
		store.record(user, listOf(data(1_000, lastPlayed = started)))
		val other = data(9_000, lastPlayed = started.plusMinutes(5))
		store.apply(user, item(other)).userData shouldBe other
	}

	test("only the signed-in user's messages apply") {
		store.record(UUID.randomUUID(), listOf(data(5_000)))
		store.apply(user, item(data(1_000))).userData?.playbackPositionTicks shouldBe 1_000
		store.apply(null, item(data(1_000))).userData?.playbackPositionTicks shouldBe 1_000
	}

	test("old messages stop overriding the item answers") {
		store.record(user, listOf(data(5_000)))
		clock = clock.plus(RecentUserData.KEEP_FOR).plus(Duration.ofSeconds(1))
		store.apply(user, item(data(1_000))).userData?.playbackPositionTicks shouldBe 1_000
	}

	test("an item answer without watch state gets the message's") {
		store.record(user, listOf(data(5_000)))
		store.apply(user, item(null)).userData?.playbackPositionTicks shouldBe 5_000
	}
})
