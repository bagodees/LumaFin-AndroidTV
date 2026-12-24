package org.jellyfin.androidtv.ui.playback

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.api.MediaStreamType

class ExactTrackChoiceTests : FunSpec({
	val audio = MediaStreamType.AUDIO
	val sub = MediaStreamType.SUBTITLE
	val m = PlaybackChoiceMatcher
	val file = "0123456789abcdef0123456789abcdef"
	val otherFile = "fedcba9876543210fedcba9876543210"

	// English PGS first (and default), English SRT later in the same file
	val subtitles = listOf(
		stream(3, sub, "eng", default = true, codec = "PGSSUB"),
		stream(4, sub, "eng", codec = "subrip"),
		stream(5, sub, "fra", codec = "subrip"),
	)

	test("the same file gets the exact subtitle track back, not another track in the language") {
		val choice = m.subtitleChoice(subtitles[1], file)!!
		m.matchSubtitle(subtitles, choice, file) shouldBe 4
		// Source ids are compared without dashes or case
		m.matchSubtitle(subtitles, choice, "01234567-89AB-CDEF-0123-456789ABCDEF") shouldBe 4
	}

	test("another file still uses the language match") {
		val choice = m.subtitleChoice(subtitles[1], file)!!
		m.matchSubtitle(subtitles, choice, otherFile) shouldBe 3
		m.matchSubtitle(subtitles, choice) shouldBe 3
	}

	test("a track that changed at that index falls back to the language match") {
		val choice = m.subtitleChoice(subtitles[1], file)!!
		val replaced = listOf(subtitles[0], stream(4, sub, "eng", codec = "ass"))
		m.matchSubtitle(replaced, choice, file) shouldBe 3
	}

	test("the exact track never breaks the forced-only rule") {
		val forced = stream(6, sub, "eng", forced = true, codec = "subrip")
		val choice = m.subtitleChoice(subtitles[1], file)!!.copy(track = TrackIdentity(file, 6, "subrip"))
		m.matchSubtitle(subtitles + forced, choice, file) shouldBe 3
	}

	test("the same file gets the exact audio track back when two tracks share language and channels") {
		val tracks = listOf(
			stream(1, audio, "eng", default = true, channels = 6, codec = "ac3"),
			stream(2, audio, "eng", channels = 6, codec = "truehd"),
		)
		val choice = m.audioChoice(tracks[1], file)!!
		m.matchAudio(tracks, choice, file)?.index shouldBe 2
		m.matchAudio(tracks, choice, otherFile)?.index shouldBe 1
	}

	test("choices saved before the exact track was kept still load and match as before") {
		val json = Json { ignoreUnknownKeys = true }
		val saved = json.decodeFromString<Map<String, PlaybackChoices>>(
			"""{"title:x":{"audio":{"language":"eng","commentary":false,"channels":6},"subtitle":{"language":"eng"}}}"""
		)
		val choices = saved.getValue("title:x")
		choices.subtitle shouldBe SubtitleChoice(language = "eng")
		choices.audio shouldBe AudioChoice("eng", channels = 6)
		m.subtitleIndex(listOf(choices), subtitles, file) shouldBe 3
	}

	test("a saved exact track survives a save and load") {
		val json = Json { ignoreUnknownKeys = true }
		val choices = PlaybackChoices(subtitle = m.subtitleChoice(subtitles[1], file))
		val loaded = json.decodeFromString<PlaybackChoices>(json.encodeToString(PlaybackChoices.serializer(), choices))
		m.subtitleIndex(listOf(loaded), subtitles, file) shouldBe 4
	}
})
