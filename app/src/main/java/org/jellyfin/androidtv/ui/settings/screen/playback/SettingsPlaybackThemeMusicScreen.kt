package org.jellyfin.androidtv.ui.settings.screen.playback

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.ThemeMusicVolume
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.form.RadioButton
import org.jellyfin.androidtv.ui.settings.composable.SettingsButton as ListButton
import org.jellyfin.androidtv.ui.settings.composable.SettingsSection as ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.compat.rememberPreference
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.koin.compose.koinInject

/** Theme music on details pages (#99): off, or how loud. */
@Composable
fun SettingsPlaybackThemeMusicScreen() {
	val router = LocalRouter.current
	val userPreferences = koinInject<UserPreferences>()
	var themeMusic by rememberPreference(userPreferences, UserPreferences.themeMusic)

	SettingsColumn {
		item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.pref_playback).uppercase()) },
				headingContent = { Text(stringResource(R.string.theme_music)) },
				captionContent = { Text(stringResource(R.string.theme_music_description)) },
			)
		}

		items(ThemeMusicVolume.entries) { entry ->
			ListButton(
				headingContent = { Text(stringResource(entry.nameRes)) },
				trailingContent = { RadioButton(checked = themeMusic == entry) },
				onClick = {
					themeMusic = entry
					router.back()
				},
				modifier = Modifier.focusKey("theme_music_${entry.name}", initialFocus = themeMusic == entry)
			)
		}
	}
}
