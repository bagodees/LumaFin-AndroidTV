package org.jellyfin.androidtv.preference.constant

import org.jellyfin.androidtv.R
import org.jellyfin.preference.PreferenceEnum

/** Theme music on details pages (#99): off, or how loud it plays under the TV's own volume. */
enum class ThemeMusicVolume(override val nameRes: Int, val volume: Float) : PreferenceEnum {
	OFF(R.string.theme_music_off, 0f),
	QUIET(R.string.theme_music_quiet, 0.15f),
	MEDIUM(R.string.theme_music_medium, 0.3f),
	LOUD(R.string.theme_music_loud, 0.5f),
}
