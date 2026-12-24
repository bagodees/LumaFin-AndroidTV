package org.jellyfin.androidtv.ui.playback

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.ui.playback.PlayerTrackMapping.Stream
import org.jellyfin.sdk.model.api.MediaStreamType.AUDIO
import org.jellyfin.sdk.model.api.MediaStreamType.DATA
import org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE
import org.jellyfin.sdk.model.api.MediaStreamType.VIDEO

class PlayerTrackMappingTests : FunSpec({
	// The player's group ids are its own track positions; it doesn't read the data track
	test("video, data and one audio track: the player's track 1 is the server's stream 2") {
		val streams = listOf(Stream(0, VIDEO, false), Stream(1, DATA, false), Stream(2, AUDIO, false))
		val playerAudio = listOf(1)
		PlayerTrackMapping.streamIndexForPlayerTrack(1, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.playerTrackForStreamIndex(2, AUDIO, playerAudio, streams) shouldBe 1
	}

	test("video, data and two audio tracks: each language maps to its own track") {
		val streams = listOf(
			Stream(0, VIDEO, false), Stream(1, DATA, false), Stream(2, AUDIO, false), Stream(3, AUDIO, false),
		)
		val playerAudio = listOf(1, 2)
		PlayerTrackMapping.playerTrackForStreamIndex(2, AUDIO, playerAudio, streams) shouldBe 1
		PlayerTrackMapping.playerTrackForStreamIndex(3, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.streamIndexForPlayerTrack(1, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.streamIndexForPlayerTrack(2, AUDIO, playerAudio, streams) shouldBe 3
	}

	test("a plain file maps the same as before") {
		val streams = listOf(
			Stream(0, VIDEO, false), Stream(1, AUDIO, false), Stream(2, AUDIO, false), Stream(3, SUBTITLE, false),
		)
		val playerAudio = listOf(1, 2)
		for (index in listOf(1, 2)) {
			PlayerTrackMapping.playerTrackForStreamIndex(index, AUDIO, playerAudio, streams) shouldBe index
			PlayerTrackMapping.streamIndexForPlayerTrack(index, AUDIO, playerAudio, streams) shouldBe index
		}
		PlayerTrackMapping.playerTrackForStreamIndex(3, SUBTITLE, listOf(3), streams) shouldBe 3
	}

	test("external subtitles listed first still shift the numbers as before") {
		val streams = listOf(
			Stream(0, SUBTITLE, true), Stream(1, VIDEO, false), Stream(2, AUDIO, false), Stream(3, AUDIO, false),
		)
		val playerAudio = listOf(1, 2)
		PlayerTrackMapping.playerTrackForStreamIndex(3, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.streamIndexForPlayerTrack(1, AUDIO, playerAudio, streams) shouldBe 2
	}

	test("when the counts differ the old numbering is kept") {
		val streams = listOf(Stream(0, VIDEO, false), Stream(1, AUDIO, false), Stream(2, AUDIO, false))
		PlayerTrackMapping.playerTrackForStreamIndex(2, AUDIO, listOf(1), streams) shouldBe 2
		PlayerTrackMapping.streamIndexForPlayerTrack(1, AUDIO, listOf(1), streams) shouldBe 1
	}

	test("a stream or track that isn't there gives -1") {
		val streams = listOf(Stream(0, VIDEO, false), Stream(1, DATA, false), Stream(2, AUDIO, false))
		PlayerTrackMapping.playerTrackForStreamIndex(1, AUDIO, listOf(1), streams) shouldBe -1
		PlayerTrackMapping.streamIndexForPlayerTrack(5, AUDIO, listOf(1), streams) shouldBe -1
		PlayerTrackMapping.playerTrackForStreamIndex(-1, AUDIO, listOf(1), streams) shouldBe -1
	}

	// A TV passing Dolby Digital through lists the AC3 tracks first and the TrueHD track decoded in software last
	test("audio listed by decoder, not file order, still maps each track to its own stream") {
		val streams = listOf(
			Stream(0, SUBTITLE, true), Stream(1, VIDEO, false),
			Stream(2, AUDIO, false), Stream(3, AUDIO, false), Stream(4, AUDIO, false),
		)
		val playerAudio = listOf(2, 3, 1)
		PlayerTrackMapping.playerTrackForStreamIndex(2, AUDIO, playerAudio, streams) shouldBe 1
		PlayerTrackMapping.playerTrackForStreamIndex(3, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.playerTrackForStreamIndex(4, AUDIO, playerAudio, streams) shouldBe 3
		PlayerTrackMapping.streamIndexForPlayerTrack(1, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.streamIndexForPlayerTrack(2, AUDIO, playerAudio, streams) shouldBe 3
		PlayerTrackMapping.streamIndexForPlayerTrack(3, AUDIO, playerAudio, streams) shouldBe 4
	}

	test("subtitles listed by decoder, not file order, still map each track to its own stream") {
		val streams = listOf(
			Stream(0, SUBTITLE, true), Stream(1, VIDEO, false), Stream(2, AUDIO, false),
			Stream(3, SUBTITLE, false), Stream(4, SUBTITLE, false),
		)
		val playerText = listOf(3, 2)
		PlayerTrackMapping.playerTrackForStreamIndex(3, SUBTITLE, playerText, streams) shouldBe 2
		PlayerTrackMapping.playerTrackForStreamIndex(4, SUBTITLE, playerText, streams) shouldBe 3
		PlayerTrackMapping.streamIndexForPlayerTrack(2, SUBTITLE, playerText, streams) shouldBe 3
		PlayerTrackMapping.streamIndexForPlayerTrack(3, SUBTITLE, playerText, streams) shouldBe 4
	}

	test("an MP4 data track and several audio tracks listed by decoder map each track to its own stream") {
		val streams = listOf(
			Stream(0, VIDEO, false), Stream(1, DATA, false),
			Stream(2, AUDIO, false), Stream(3, AUDIO, false), Stream(4, AUDIO, false),
		)
		val playerAudio = listOf(2, 3, 1)
		PlayerTrackMapping.playerTrackForStreamIndex(2, AUDIO, playerAudio, streams) shouldBe 1
		PlayerTrackMapping.playerTrackForStreamIndex(3, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.playerTrackForStreamIndex(4, AUDIO, playerAudio, streams) shouldBe 3
		PlayerTrackMapping.streamIndexForPlayerTrack(1, AUDIO, playerAudio, streams) shouldBe 2
		PlayerTrackMapping.streamIndexForPlayerTrack(2, AUDIO, playerAudio, streams) shouldBe 3
		PlayerTrackMapping.streamIndexForPlayerTrack(3, AUDIO, playerAudio, streams) shouldBe 4
	}

	test("group ids from the file are read; added subtitle sources and other ids are not") {
		PlayerTrackMapping.fileTrackId("2") shouldBe 2
		PlayerTrackMapping.fileTrackId("0:2") shouldBe 2
		PlayerTrackMapping.fileTrackId("1:0") shouldBe null
		PlayerTrackMapping.fileTrackId("2:") shouldBe null
		PlayerTrackMapping.fileTrackId("0:main") shouldBe null
		PlayerTrackMapping.fileTrackId("") shouldBe null
		PlayerTrackMapping.fileTrackId(null) shouldBe null
	}
})
