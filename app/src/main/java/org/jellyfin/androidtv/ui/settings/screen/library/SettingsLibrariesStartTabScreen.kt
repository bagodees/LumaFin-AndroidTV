package org.jellyfin.androidtv.ui.settings.screen.library

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.LibraryStartTab
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.form.RadioButton
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.compat.rememberPreference
import org.jellyfin.androidtv.ui.settings.composable.SettingsButton as ListButton
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.ui.settings.composable.SettingsSection as ListSection
import org.koin.compose.koinInject

/** Which tab Movies and TV libraries open on (#114). */
@Composable
fun SettingsLibrariesStartTabScreen() {
	val router = LocalRouter.current
	val userPreferences = koinInject<UserPreferences>()
	var startTab by rememberPreference(userPreferences, UserPreferences.libraryStartTab)

	SettingsColumn {
		item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.pref_libraries).uppercase()) },
				headingContent = { Text(stringResource(R.string.library_start_tab)) },
				captionContent = { Text(stringResource(R.string.library_start_tab_description)) },
			)
		}

		items(LibraryStartTab.entries) { entry ->
			ListButton(
				headingContent = { Text(stringResource(entry.nameRes)) },
				trailingContent = { RadioButton(checked = startTab == entry) },
				onClick = {
					startTab = entry
					router.back()
				},
				modifier = Modifier.focusKey("library_start_${entry.name}", initialFocus = startTab == entry)
			)
		}
	}
}
