package org.jellyfin.androidtv.ui.settings.screen

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.settings.composable.SettingsButton as ListButton
import org.jellyfin.androidtv.ui.settings.composable.SettingsSection as ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.compat.SettingsViewModel
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.ui.setup.FirstRunSetup
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel

/** Help's "Quick setup guide" (and its search result) reopens "Make it yours" over Home. */
@Composable
fun SettingsSetupGuideScreen() {
	val settings = koinActivityViewModel<SettingsViewModel>()
	val setup = koinInject<FirstRunSetup>()
	LaunchedEffect(Unit) {
		settings.hide()
		setup.showPersonalize(firstRun = false)
	}
}

@Composable
fun SettingsSetupSubtitlesScreen() {
	val router = LocalRouter.current
	val settings = koinActivityViewModel<SettingsViewModel>()
	// Opened straight from "Make it yours", so Back returns there rather than to the settings menu
	BackHandler { settings.hide() }
	SettingsColumn {
		item {
			ListSection(headingContent = { Text(stringResource(R.string.pref_subtitles)) },
				captionContent = { Text(stringResource(R.string.setup_subtitle_language)) })
		}
		item {
			ListButton(navigates = true, headingContent = { Text(stringResource(R.string.setup_subtitle_appearance)) },
				captionContent = { Text(stringResource(R.string.setup_subtitle_appearance_description)) },
				onClick = { router.push(Routes.CUSTOMIZATION_SUBTITLES) },
				modifier = Modifier.focusKey("setup_subtitle_appearance", initialFocus = true))
		}
		item {
			ListButton(headingContent = { Text(stringResource(R.string.setup_guide_back)) },
				onClick = { settings.hide() }, modifier = Modifier.focusKey("setup_subtitle_back"))
		}
	}
}
