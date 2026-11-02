package org.jellyfin.androidtv.ui.startup.fragment

import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment

/** The setup screens draw their own logo and buttons; hide the old startup toolbar while one shows. */
internal class StartupToolbarHider(private val fragment: Fragment) {
	private var toolbarView: View? = null

	fun hide() {
		toolbarView = fragment.parentFragmentManager.fragments.filterIsInstance<StartupToolbarFragment>().firstOrNull()?.view
		toolbarView?.isVisible = false
	}

	fun restore() {
		toolbarView?.isVisible = true
		toolbarView = null
	}
}
