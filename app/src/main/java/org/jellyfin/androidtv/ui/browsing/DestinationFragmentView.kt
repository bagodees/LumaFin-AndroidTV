package org.jellyfin.androidtv.ui.browsing

import org.jellyfin.androidtv.preference.UserPreferences
import org.koin.java.KoinJavaComponent
import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.os.BundleCompat
import androidx.core.os.ParcelCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.navigation.NavigationAction
import org.jellyfin.androidtv.util.createBundle
import timber.log.Timber
import java.util.Stack
import java.util.WeakHashMap

private class HistoryEntry(
	val name: Class<out Fragment>,
	val arguments: Bundle = createBundle(),

	var fragment: Fragment? = null,
	var savedState: Fragment.SavedState? = null,
) : Parcelable {
	override fun describeContents(): Int = 0

	override fun writeToParcel(dest: Parcel, flags: Int) {
		dest.writeString(name.name)
		dest.writeBundle(arguments)
		dest.writeParcelable(savedState, 0)
	}

	companion object CREATOR : Parcelable.Creator<HistoryEntry> {
		@Suppress("UNCHECKED_CAST")
		override fun createFromParcel(parcel: Parcel): HistoryEntry = HistoryEntry(
			name = Class.forName(parcel.readString()!!) as Class<out Fragment>,
			arguments = parcel.readBundle(this::class.java.classLoader)!!,
			fragment = null,
			savedState = ParcelCompat.readParcelable(parcel, this::class.java.classLoader, Fragment.SavedState::class.java),
		)

		override fun newArray(size: Int): Array<HistoryEntry?> = arrayOfNulls(size)
	}
}

class DestinationFragmentView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
	init {
		// AndroidView saves/restores hierarchy state only for views with an ID.
		id = R.id.navigation_host
	}

	var hasRestoredHistory = false
		private set
	private companion object {
		private const val FRAGMENT_TAG_CONTENT = "content"
		private const val BUNDLE_SUPER = "super"
		private const val BUNDLE_HISTORY = "history"
	}

	private val fragmentManager by lazy {
		FragmentManager.findFragmentManager(this)
	}

	private val container by lazy {
		FragmentContainerView(context).also { view ->
			view.id = R.id.container
			addView(view)
		}
	}

	private val history = Stack<HistoryEntry>()

	/** The screen on top, which also covers history restored after the app was closed in the background. */
	val currentScreen: Class<out Fragment>? get() = history.lastOrNull()?.name
	private val outgoingFocus = WeakHashMap<View, Pair<Int?, Boolean>>()

	fun navigate(action: NavigationAction.NavigateFragment) {
		val entry = HistoryEntry(action.destination.fragment.java, action.destination.arguments)

		// Create the base transaction so we can mutate everything at once
		val transaction = fragmentManager.beginTransaction()

		if (action.clear) {
			// Clear all current fragments from the history before adding the new entry
			history.mapNotNull { it.fragment }.forEach { transaction.remove(it) }
			history.clear()
			history.push(entry)
		} else if (action.replace && action.addToBackStack && history.isNotEmpty()) {
			// Remove the top-most entry before replacing it with the next
			val currentFragment = history[history.size - 1].fragment
			if (currentFragment != null) transaction.remove(currentFragment)
			history[history.size - 1] = entry
		} else {
			// Add to the end of the history
			saveCurrentFragmentState()
			history.push(entry)
		}

		activateHistoryEntry(entry, transaction)
	}

	fun goBack(): Boolean {
		// Require at least 2 items (current & previous) to go back
		if (history.size < 2) return false

		// Create the base transaction so we can mutate everything at once
		val transaction = fragmentManager.beginTransaction()

		// Remove current entry
		val currentEntry = history.pop()

		// Make sure to remove the associated fragment
		val currentFragment = currentEntry.fragment
		if (currentFragment != null) transaction.remove(currentFragment)

		// Read & set previous entry
		val entry = history.last()
		activateHistoryEntry(entry, transaction)

		return true
	}

	private fun saveCurrentFragmentState() {
		if (history.isEmpty()) return

		// Update the top-most history entry with state from current fragment
		val fragment = requireNotNull(fragmentManager.findFragmentByTag(FRAGMENT_TAG_CONTENT))
		history[history.size - 1].savedState = fragmentManager.saveFragmentInstanceState(fragment)
	}

	@SuppressLint("CommitTransaction")
	private fun activateHistoryEntry(
		entry: HistoryEntry,
		transaction: FragmentTransaction,
	) {
		// Fragment exit animations keep the old view attached after its composition
		// has been disposed. It must not receive another D-pad focus search while
		// the incoming screen is being created.
		fragmentManager.findFragmentByTag(FRAGMENT_TAG_CONTENT)?.view?.let { outgoing ->
			outgoingFocus.putIfAbsent(outgoing, (outgoing as? ViewGroup)?.descendantFocusability to outgoing.isFocusable)
			(outgoing as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
			outgoing.isFocusable = false
			outgoing.clearFocus()
		}
		if (entry.name != org.jellyfin.androidtv.ui.playback.CustomPlaybackOverlayFragment::class.java &&
			entry.name != org.jellyfin.androidtv.ui.playback.nextup.NextUpFragment::class.java &&
			entry.name != org.jellyfin.androidtv.ui.playback.stillwatching.StillWatchingFragment::class.java) {
			KoinJavaComponent.get<org.jellyfin.androidtv.ui.playback.PlaybackControllerContainer>(
				org.jellyfin.androidtv.ui.playback.PlaybackControllerContainer::class.java).cancelSleepTimer()
		}
		var fragment = entry.fragment

		// Create if there is no existing fragment
		if (fragment == null) {
			fragment = fragmentManager.fragmentFactory.instantiate(context.classLoader, entry.name.name).apply {
				setInitialSavedState(entry.savedState)
			}
			entry.fragment = fragment
		}

		// Update arguments
		if (!fragmentManager.isStateSaved) {
			fragment.arguments = entry.arguments
		}

		transaction.apply {
			// Set options
			setReorderingAllowed(true)
			if (!KoinJavaComponent.get<UserPreferences>(UserPreferences::class.java)[UserPreferences.reducedMotion]) {
				setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.fade_in, R.anim.fade_out)
			}

			// Detach current fragment
			fragmentManager.findFragmentByTag(FRAGMENT_TAG_CONTENT)?.let(::detach)

			// Attach or add next fragment
			if (fragment.isDetached) attach(fragment)
			else replace(container.id, fragment, FRAGMENT_TAG_CONTENT)

			// A retained fragment can reuse its view. Restore the focus policy that
			// was temporarily blocked during its exit animation.
			runOnCommit {
				fragment.view?.let { incoming ->
					outgoingFocus.remove(incoming)?.let { (descendants, focusable) ->
						if (incoming is ViewGroup && descendants != null) incoming.descendantFocusability = descendants
						incoming.isFocusable = focusable
						incoming.requestFocus()
					}
				}
			}
		}

		if (fragmentManager.isDestroyed) {
			Timber.w("FragmentManager is already destroyed")
		} else if (fragmentManager.isStateSaved) {
			transaction.commitAllowingStateLoss()
		} else {
			transaction.commit()
		}
	}

	override fun onSaveInstanceState(): Parcelable {
		// Always retrieve current state before writing
		saveCurrentFragmentState()

		// Save state
		return createBundle {
			putParcelable(BUNDLE_SUPER, super.onSaveInstanceState())
			putParcelableArrayList(BUNDLE_HISTORY, ArrayList(history))
		}
	}

	override fun onRestoreInstanceState(state: Parcelable?) {
		// Ignore if not a bundle
		if (state !is Bundle) return super.onRestoreInstanceState(state)

		// Call parent
		@Suppress("DEPRECATION")
		val parent = state.getParcelable<Parcelable>(BUNDLE_SUPER)
		super.onRestoreInstanceState(parent)

		// Restore history
		val savedHistory = BundleCompat.getParcelableArrayList(state, BUNDLE_HISTORY, HistoryEntry::class.java)
		if (savedHistory != null) {
			history.clear()
			history.addAll(savedHistory)
			if (history.isNotEmpty()) {
				hasRestoredHistory = true
				activateHistoryEntry(history.last(), fragmentManager.beginTransaction())
			}
		}
	}
}
