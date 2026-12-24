package org.jellyfin.androidtv.ui.setup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.jellyfin.androidtv.preference.UserPreferences
import org.koin.compose.koinInject

/** Shows "Make it yours" once per account over Home, then the Home tour after a first-run Finish. */
@Composable
fun FirstRunSetupHost() {
	val setup = koinInject<FirstRunSetup>()
	val preferences = koinInject<UserPreferences>()
	val request by setup.personalize.collectAsState()
	var showTour by remember { mutableStateOf(false) }

	LaunchedEffect(preferences.accountRevision) {
		if (!preferences[UserPreferences.setupGuideSeen]) {
			// Record presentation, so Back or an interrupted visit never forces setup again.
			preferences[UserPreferences.setupGuideSeen] = true
			setup.showPersonalize(firstRun = true)
		}
	}

	request?.let { current ->
		PersonalizeScreen(
			request = current,
			onSkip = setup::closePersonalize,
			onFinish = {
				setup.closePersonalize()
				if (current.firstRun && !preferences[UserPreferences.setupTourSeen]) {
					preferences[UserPreferences.setupTourSeen] = true
					showTour = true
				}
			},
		)
	}
	if (showTour) HomeTour(onDone = { showTour = false })
}
