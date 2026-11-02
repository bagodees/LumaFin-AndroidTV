package org.jellyfin.androidtv.ui.settings.compat

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsViewModel : ViewModel() {
	private val _visible = MutableStateFlow(false)
	val visible get() = _visible.asStateFlow()
	/** A settings screen to open instead of the usual Home settings, for the next show. */
	var openRoute: String? = null
		private set

	fun show() {
		openRoute = null
		_visible.value = true
	}

	fun showRoute(route: String) {
		openRoute = route
		_visible.value = true
	}

	fun hide() {
		_visible.value = false
	}
}
