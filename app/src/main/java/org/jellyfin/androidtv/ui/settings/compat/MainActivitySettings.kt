package org.jellyfin.androidtv.ui.settings.compat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import org.jellyfin.androidtv.ui.itemdetail.ThemeMusic
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.navigation.ProvideRouter
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.composable.SettingsDialog
import org.jellyfin.androidtv.ui.settings.composable.SettingsRouterContent
import org.jellyfin.androidtv.ui.settings.composable.SettingsWorkspace
import org.jellyfin.androidtv.ui.settings.routes
import org.koin.compose.viewmodel.koinActivityViewModel
import org.koin.compose.koinInject

@Composable
fun MainActivitySettings() {
	val viewModel = koinActivityViewModel<SettingsViewModel>()
	val visible by viewModel.visible.collectAsState()
	val navigationRepository = koinInject<NavigationRepository>()
	// Settings cover a details page without pausing it: stop its theme song, and start it again after (#99)
	val themeMusic = koinInject<ThemeMusic>()
	LaunchedEffect(visible) { themeMusic.setOverlay("settings", visible) }

	ProvideRouter(routes, Routes.MAIN) {
		val router = LocalRouter.current
		LaunchedEffect(visible) {
			if (visible) {
				router.backStack.clear()
				router.push(Routes.MAIN)
				router.push(viewModel.openRoute ?: Routes.HOME)
			}
		}
		SettingsDialog(
			visible = visible,
			fullScreen = true,
			onDismissRequest = { viewModel.hide() }
		) {
			SettingsWorkspace(
				onDismissRequest = { viewModel.hide() },
				// Back to Home closes settings on Home, wherever they were opened from
				onBackToHome = {
					viewModel.hide()
					navigationRepository.reset(Destinations.home, clearHistory = true)
				},
			)
		}
	}
}
