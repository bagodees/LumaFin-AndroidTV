package org.jellyfin.androidtv.ui

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.ThemeMusicVolume
import org.jellyfin.androidtv.ui.itemdetail.themeMusicKey
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

class ThemeMusicTests : FunSpec({
	val show = UUID.randomUUID()

	fun item(type: BaseItemKind, seriesId: UUID? = null) = BaseItemDto(id = UUID.randomUUID(), type = type, seriesId = seriesId)

	test("Movies and shows play their own theme song") {
		val movie = item(BaseItemKind.MOVIE)
		themeMusicKey(movie) shouldBe movie.id
		val series = item(BaseItemKind.SERIES)
		themeMusicKey(series) shouldBe series.id
	}

	test("Seasons and episodes share their show's song, so it keeps playing between them") {
		themeMusicKey(item(BaseItemKind.SEASON, seriesId = show)) shouldBe show
		themeMusicKey(item(BaseItemKind.EPISODE, seriesId = show)) shouldBe show
	}

	test("Other pages have no theme music") {
		themeMusicKey(item(BaseItemKind.PERSON)) shouldBe null
		themeMusicKey(item(BaseItemKind.MUSIC_ALBUM)) shouldBe null
		themeMusicKey(item(BaseItemKind.TV_CHANNEL)) shouldBe null
	}

	test("Off by default, and every other choice stays well under full volume") {
		UserPreferences.themeMusic.defaultValue shouldBe ThemeMusicVolume.OFF
		ThemeMusicVolume.OFF.volume shouldBe 0f
		ThemeMusicVolume.entries.filter { it != ThemeMusicVolume.OFF }.forEach { (it.volume in 0.1f..0.5f) shouldBe true }
	}
})
