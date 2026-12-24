package org.jellyfin.androidtv.ui.composable.compat

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.home.HomeFragment
import org.jellyfin.androidtv.ui.navigation.Destinations
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import org.jellyfin.androidtv.ui.browsing.DestinationFragmentView
import org.jellyfin.androidtv.ui.navigation.NavigationAction
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.koin.compose.koinInject

@Composable
fun AppNavigationHost(
	modifier: Modifier = Modifier,
	navigationRepository: NavigationRepository = koinInject(),
) {
	val factory = remember { AppNavigationHostViewFactory() }
	val lifecycle = LocalLifecycleOwner.current.lifecycle

	// Back never closes the app from another screen: with nothing to go back to (a title opened from the
	// TV's home screen or search) it goes to Home. On Home, a second Back within a few seconds exits.
	val context = LocalContext.current
	var exitArmedAt by remember { mutableLongStateOf(0L) }
	BackHandler {
		val activity = context as? Activity
		when {
			navigationRepository.goBack() -> Unit
			factory.view.currentScreen != null && factory.view.currentScreen != HomeFragment::class.java ->
				navigationRepository.reset(Destinations.home, clearHistory = true)
			// Leave the way Android would: newer versions keep the app in the background
			SystemClock.elapsedRealtime() - exitArmedAt < EXIT_CONFIRM_MILLIS -> {
				exitArmedAt = 0L
				if (activity != null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !activity.moveTaskToBack(false))) activity.finish()
			}
			else -> {
				exitArmedAt = SystemClock.elapsedRealtime()
				Toast.makeText(context, R.string.press_back_again_to_exit, Toast.LENGTH_SHORT).show()
			}
		}
	}

	AndroidView(
		factory = factory,
		modifier = modifier,
	)

	LaunchedEffect(Unit) {
		var firstAction = true
		navigationRepository.currentAction.collect { action ->
			// The view restores its entire history after a configuration change.
			// Replaying the last GoBack against a new empty host leaves no page.
			val restored = firstAction && factory.view.hasRestoredHistory
			firstAction = false
			if (!restored) lifecycle.withResumed {
				when (action) {
					is NavigationAction.NavigateFragment -> factory.view.navigate(action)
					NavigationAction.GoBack -> factory.view.goBack()
					NavigationAction.Nothing -> Unit
				}
			}
		}
	}
}

private const val EXIT_CONFIRM_MILLIS = 3_000L

private class AppNavigationHostViewFactory : (Context) -> View {
	private var _view: DestinationFragmentView? = null

	val view get() = requireNotNull(_view)

	override operator fun invoke(
		context: Context
	): View = DestinationFragmentView(context).also { view ->
		_view = view
	}
}
