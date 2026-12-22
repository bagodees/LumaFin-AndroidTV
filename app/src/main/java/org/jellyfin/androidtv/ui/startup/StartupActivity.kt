package org.jellyfin.androidtv.ui.startup

import android.Manifest
import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.add
import androidx.fragment.app.commit
import androidx.fragment.app.replace
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import androidx.work.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.repository.SessionRepositoryState
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.data.eventhandling.SocketHandler
import org.jellyfin.androidtv.databinding.ActivityStartupBinding
import org.jellyfin.androidtv.integration.LeanbackChannelWorker
import org.jellyfin.androidtv.ui.background.AppBackground
import org.jellyfin.androidtv.ui.browsing.MainActivity
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncher
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.playback.MediaManager
import org.jellyfin.androidtv.ui.setup.FirstRunSetup
import org.jellyfin.androidtv.ui.setup.shouldStartGuidedSetup
import org.jellyfin.androidtv.ui.startup.fragment.SelectServerFragment
import org.jellyfin.androidtv.ui.startup.fragment.PinGateFragment
import org.jellyfin.androidtv.auth.pin.PinLock
import org.jellyfin.androidtv.ui.startup.fragment.ServerFragment
import org.jellyfin.androidtv.ui.startup.fragment.UserLoginFragment
import org.jellyfin.androidtv.ui.startup.fragment.SplashFragment
import org.jellyfin.androidtv.ui.startup.fragment.StartupToolbarFragment
import org.jellyfin.androidtv.util.applyTextScale
import org.jellyfin.androidtv.util.installFocusOutline
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.util.applyAccent
import org.jellyfin.androidtv.util.applyTheme
import org.jellyfin.androidtv.util.createBundle
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import timber.log.Timber
import java.util.UUID

open class StartupActivity : FragmentActivity() {
	override fun attachBaseContext(newBase: android.content.Context) {
		super.attachBaseContext(newBase)
		applyTextScale(newBase)
	}

	protected open val retainCurrentAccount = false
	private var retainedSession: org.jellyfin.androidtv.auth.repository.Session? = null
	companion object {
		const val EXTRA_ITEM_ID = "ItemId"
		const val EXTRA_ITEM_IS_USER_VIEW = "ItemIsUserView"
		const val EXTRA_HIDE_SPLASH = "HideSplash"
		const val EXTRA_SELECT_SERVER = "SelectServer"
		const val EXTRA_ADD_USER = "AddUser"
		const val EXTRA_SERVER_ID = "ServerId"
	}

	private val startupViewModel: StartupViewModel by viewModel()
	private val api: ApiClient by inject()
	private val mediaManager: MediaManager by inject()
	private val sessionRepository: SessionRepository by inject()
	private val userRepository: UserRepository by inject()
	private val navigationRepository: NavigationRepository by inject()
	private val itemLauncher: ItemLauncher by inject()
	private val workManager: WorkManager by inject()
	private val socketListener: SocketHandler by inject()
	private val firstRunSetup: FirstRunSetup by inject()
	private val pinLock: PinLock by inject()
	private val userPreferences: UserPreferences by inject()

	private lateinit var binding: ActivityStartupBinding

	private val networkPermissionsRequester = registerForActivityResult(
		ActivityResultContracts.RequestMultiplePermissions()
	) { grants ->
		val anyRejected = grants.any { !it.value }

		if (anyRejected) {
			// Permission denied, exit the app.
			Toast.makeText(this, R.string.no_network_permissions, Toast.LENGTH_LONG).show()
			finish()
		} else {
			onPermissionsGranted()
		}
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		applyTheme()

		super.onCreate(savedInstanceState)
		retainedSession = sessionRepository.currentSession.value

		binding = ActivityStartupBinding.inflate(layoutInflater)
		binding.background.setContent { AppBackground() }
		binding.screensaver.isVisible = false
		setContentView(binding.root)
		installFocusOutline()

		if (!intent.getBooleanExtra(EXTRA_HIDE_SPLASH, false)) showSplash()

		supportFragmentManager.setFragmentResultListener(PinGateFragment.RESULT_KEY, this) { _, result ->
			if (result.getBoolean(PinGateFragment.RESULT_UNLOCKED)) {
				showSplash()
				lifecycleScope.launch { openNextActivity() }
			} else {
				// Not this person: back to the account picker, without changing auto sign-in
				sessionRepository.destroyCurrentSession()
			}
		}

		// Ensure basic permissions
		networkPermissionsRequester.launch(arrayOf(Manifest.permission.INTERNET, Manifest.permission.ACCESS_NETWORK_STATE))
	}

	override fun onResume() {
		super.onResume()

		applyTheme()
	}

	// Also follows the session itself, so ending it here (a cancelled PIN, #98) shows the account picker
	private fun onPermissionsGranted() = combine(sessionRepository.state, sessionRepository.currentSession) { state, session -> state to session }
		.flowWithLifecycle(lifecycle, Lifecycle.State.RESUMED)
		.filter { (state) -> state == SessionRepositoryState.READY }
		.map { (_, session) -> session }
		.distinctUntilChanged()
		.onEach { session ->
			if (retainCurrentAccount && session == retainedSession) {
				// Browsing accounts is reversible. Do not end the active session or
				// redirect home until a different account has actually authenticated.
				firstRunSetup.guided = false
				if (supportFragmentManager.findFragmentById(R.id.content_view) == null) {
					val server = if (intent.getBooleanExtra(EXTRA_SELECT_SERVER, false)) null
						else startupViewModel.getLastServer(intent.getStringExtra(EXTRA_SERVER_ID)?.toUUIDOrNull())
					if (server != null && intent.getBooleanExtra(EXTRA_ADD_USER, false)) {
						supportFragmentManager.commit {
							replace<UserLoginFragment>(R.id.content_view, args = createBundle {
								putString(UserLoginFragment.ARG_SERVER_ID, server.id.toString())
							})
						}
					} else if (server != null) showServer(server.id) else showServerSelection()
				}
				return@onEach
			}
			if (session != null) {
				Timber.i("Found a session in the session repository, waiting for the currentUser in the application class.")

				showSplash()

				val currentUser = userRepository.currentUser.first { it != null }
				Timber.i("CurrentUser changed to ${currentUser?.id} while waiting for startup.")

				// Opening straight into a PIN-protected account asks for the PIN first (#98), in that account's accent
				if (pinLock.needsPin(session.serverId, session.userId)) {
					applyAccent(userPreferences)
					showPinGate(session.serverId, session.userId)
					return@onEach
				}
				pinLock.markVerified(session.serverId, session.userId)

				lifecycleScope.launch {
					openNextActivity()
				}
			} else {
				applyAccent(userPreferences)
				showAccountPicker()
			}
		}.launchIn(lifecycleScope)

	private suspend fun showAccountPicker() {
		// Clear audio queue in case left over from last run
		mediaManager.clearAudioQueue()

		val server = if (intent.getBooleanExtra(EXTRA_SELECT_SERVER, false)) null
			else startupViewModel.getLastServer(sessionRepository.lastSwitchTarget?.serverId)
		firstRunSetup.guided = shouldStartGuidedSetup(
			hasSession = false,
			storedServerCount = startupViewModel.storedServers.value.size,
			addingAccount = retainCurrentAccount,
		)
		if (server != null) showServer(server.id)
		else showServerSelection()
	}

	private suspend fun openNextActivity() {
		val itemId = when {
			intent.action == Intent.ACTION_VIEW && intent.data != null -> intent.data.toString()
			else -> intent.getStringExtra(EXTRA_ITEM_ID)
		}?.toUUIDOrNull()
		val itemIsUserView = intent.getBooleanExtra(EXTRA_ITEM_IS_USER_VIEW, false)

		Timber.i("Determining next activity (action=${intent.action}, itemId=$itemId, itemIsUserView=$itemIsUserView)")

		// Update background worker
		with(ProcessLifecycleOwner.get().lifecycleScope) {
			launch {
				// Cancel all current workers
				workManager.cancelAllWork().await()

				// Recreate periodic workers
				LeanbackChannelWorker.enqueue(workManager)
			}

			// Update WebSockets
			launch { socketListener.updateSession() }
		}

		// Create destination
		val destination = when {
			// Search is requested
			intent.action == Intent.ACTION_SEARCH -> Destinations.search(
				query = intent.getStringExtra(SearchManager.QUERY)
			)
			// User view item is requested
			itemId != null && itemIsUserView -> runCatching {
				val item = withContext(Dispatchers.IO) {
					api.userLibraryApi.getItem(itemId = itemId).content
				}
				itemLauncher.getUserViewDestination(item)
			}.onFailure { throwable ->
				Timber.w(throwable, "Failed to retrieve item $itemId from server.")
			}.getOrNull()
			// Other item is requested
			itemId != null -> Destinations.itemDetails(itemId)
			// No destination requested, use default
			else -> null
		}

		navigationRepository.reset(destination, true)
		org.jellyfin.androidtv.util.StartupTrace.mark("Opening Home")

		val intent = Intent(this, MainActivity::class.java)
		// Clear navigation history
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_TASK_ON_HOME)
		if (retainCurrentAccount) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
		Timber.i("Opening next activity $intent")
		startActivity(intent)
		finishAfterTransition()
	}

	// Fragment switching
	private fun showSplash() {
		// Prevent progress bar flashing
		if (supportFragmentManager.findFragmentById(R.id.content_view) is SplashFragment) return

		supportFragmentManager.commit {
			replace<SplashFragment>(R.id.content_view)
		}
	}

	private fun showPinGate(serverId: UUID, userId: UUID) = supportFragmentManager.commit {
		replace<PinGateFragment>(R.id.content_view, args = createBundle {
			putString(PinGateFragment.ARG_SERVER_ID, serverId.toString())
			putString(PinGateFragment.ARG_USER_ID, userId.toString())
		})
	}

	private fun showServer(id: UUID) = supportFragmentManager.commit {
		replace<StartupToolbarFragment>(R.id.content_view)
		add<ServerFragment>(
			R.id.content_view, null, createBundle {
				putString(ServerFragment.ARG_SERVER_ID, id.toString())
			}
		)
	}

	private fun showServerSelection() = supportFragmentManager.commit {
		replace<StartupToolbarFragment>(R.id.content_view)
		add<SelectServerFragment>(R.id.content_view)
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
	}
}
