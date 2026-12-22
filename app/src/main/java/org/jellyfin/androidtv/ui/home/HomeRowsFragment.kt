package org.jellyfin.androidtv.ui.home

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.leanback.widget.ItemBridgeAdapter
import androidx.leanback.widget.ListRowPresenter
import androidx.leanback.app.RowsSupportFragment
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.ObjectAdapter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.OnItemViewSelectedListener
import androidx.leanback.widget.Presenter
import androidx.leanback.widget.Row
import androidx.leanback.widget.RowPresenter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import android.widget.PopupMenu
import org.jellyfin.androidtv.util.addHomeShortcutMenu
import org.jellyfin.androidtv.util.listenForFocusWhileAttached
import org.jellyfin.androidtv.preference.HomeShortcut
import org.jellyfin.androidtv.preference.HomeShortcutPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.repository.SessionRepositoryState
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.CustomMessage
import org.jellyfin.androidtv.constant.HomeSectionType
import org.jellyfin.androidtv.constant.LiveTvOption
import org.jellyfin.androidtv.constant.QueryType
import org.jellyfin.androidtv.data.model.DataRefreshService
import org.jellyfin.androidtv.data.repository.CustomMessageRepository
import org.jellyfin.androidtv.data.repository.NotificationsRepository
import org.jellyfin.androidtv.data.repository.UserViewsRepository
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.preference.RecommendationPreferences
import org.jellyfin.androidtv.ui.base.dialog.LumaFinMenuDialog
import org.jellyfin.androidtv.preference.UserSettingPreferences
import org.jellyfin.androidtv.ui.GridButton
import org.jellyfin.androidtv.ui.browsing.CompositeClickedListener
import org.jellyfin.androidtv.ui.browsing.CompositeSelectedListener
import org.jellyfin.androidtv.ui.itemhandling.BaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncher
import org.jellyfin.androidtv.ui.itemhandling.ItemRowAdapter
import org.jellyfin.androidtv.ui.itemhandling.refreshItem
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.playback.AudioEventListener
import org.jellyfin.androidtv.ui.playback.MediaManager
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.CardShape
import org.jellyfin.androidtv.preference.constant.HomeStyle
import org.jellyfin.androidtv.preference.constant.ServerHomeLayout
import org.jellyfin.androidtv.ui.base.dialog.showLumaFin
import org.jellyfin.androidtv.ui.presentation.CardPresenter
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter
import java.io.IOException
import org.jellyfin.androidtv.util.KeyProcessor
import org.jellyfin.playback.core.PlaybackManager
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.api.LibraryChangedMessage
import org.jellyfin.sdk.model.api.UserDataChangedMessage
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

/** Card height in dp for the top bar style's landscape Continue Watching row (other landscape rows use 150). */
private const val TOP_BAR_LARGE_CARD_HEIGHT = 168
/** Card height in dp for portrait Home rows. */
private const val PORTRAIT_CARD_HEIGHT = 168

class HomeRowsFragment : RowsSupportFragment(), AudioEventListener, View.OnKeyListener {
	private val userPreferences by inject<UserPreferences>()
	private val api by inject<ApiClient>()
	private val sessionRepository by inject<SessionRepository>()
	private var homeLoadGeneration = 0L
	private var homeErrorShown = false
	private var homeErrorDialog: LumaFinMenuDialog? = null
	private val backgroundService by inject<BackgroundService>()
	private val playbackManager by inject<PlaybackManager>()
	private val mediaManager by inject<MediaManager>()
	private val notificationsRepository by inject<NotificationsRepository>()
	private val userRepository by inject<UserRepository>()
	private val userSettingPreferences by inject<UserSettingPreferences>()
	private val recommendationPreferences by inject<RecommendationPreferences>()
	private val shortcutPreferences by inject<HomeShortcutPreferences>()
	private val watchLaterPreferences by inject<org.jellyfin.androidtv.preference.WatchLaterPreferences>()
	private var loadedWatchLater: List<HomeShortcut> = emptyList()
	private var homeLoadJob: Job? = null
	private var loadedShortcuts: List<HomeShortcut> = emptyList()
	private val userViewsRepository by inject<UserViewsRepository>()
	private val dataRefreshService by inject<DataRefreshService>()
	private val customMessageRepository by inject<CustomMessageRepository>()
	private val navigationRepository by inject<NavigationRepository>()
	private val itemLauncher by inject<ItemLauncher>()
	private val keyProcessor by inject<KeyProcessor>()

	private val helper by lazy { HomeFragmentHelper(requireContext(), userRepository) }

	// Data
	/**
	 * Space between rows in dp. Each row keeps Leanback's padding (re-applied on every selection) and
	 * captioned cards reserve two lines, so the classic Home overlaps that empty space.
	 */
	var rowSpacingDp = -20
		set(value) {
			field = value
			applyRowSpacing()
		}

	private fun applyRowSpacing() {
		verticalGridView?.verticalSpacing = (rowSpacingDp * resources.displayMetrics.density).toInt()
	}

	/** The focused card's item, shown by the new Home's preview area. */
	val focusedItem = MutableStateFlow<BaseItemDto?>(null)
	/** Position of the focused card within its row, or -1; Left leaves the rows only from the first card. */
	var focusedItemIndex = -1
		private set
	private var currentItem: BaseRowItem? = null
	private var currentRow: ListRow? = null
	private var justLoaded = true
	private var handledPlaybackRevision = 0L
	private var serverChanged = false
	private var loadedHomeSections: List<HomeSectionType> = emptyList()
	private var loadedLatestMoviesLimit = 50
	private var loadedLatestShowsLimit = 50
	private var loadedRecentlyAddedMoviesLimit = 50
	private var loadedRecentlyAddedShowsLimit = 50
	private var loadedHiddenRecommendations: Map<String, String> = emptyMap()
	private var loadedHideWatchedLatestMovies = false
	private var loadedHideWatchedRecentlyAddedMovies = false
	private var loadedHomeStyle = HomeStyle.SIDE_MENU
	private var loadedServerLayout = ServerHomeLayout.ASK
	private var loadedPluginRows = emptySet<String>()
	private var loadedSeerrRows = true
	private var loadedContinueWatchingShape = CardShape.LANDSCAPE
	private var loadedHomeRowsShape = CardShape.LANDSCAPE

	private fun homePreferencesChanged() = watchLaterPreferences.items != loadedWatchLater || shortcutPreferences.shortcuts != loadedShortcuts || recommendationPreferences.hiddenRows != loadedHiddenRecommendations || userSettingPreferences.activeHomesections != loadedHomeSections ||
		userSettingPreferences[UserSettingPreferences.latestMoviesItemLimit] != loadedLatestMoviesLimit ||
		userSettingPreferences[UserSettingPreferences.latestShowsItemLimit] != loadedLatestShowsLimit ||
		userSettingPreferences[UserSettingPreferences.recentlyAddedMoviesItemLimit] != loadedRecentlyAddedMoviesLimit ||
		userSettingPreferences[UserSettingPreferences.recentlyAddedShowsItemLimit] != loadedRecentlyAddedShowsLimit ||
		userSettingPreferences[UserSettingPreferences.hideWatchedLatestMovies] != loadedHideWatchedLatestMovies ||
		userSettingPreferences[UserSettingPreferences.hideWatchedRecentlyAddedMovies] != loadedHideWatchedRecentlyAddedMovies ||
		userPreferences[UserPreferences.homeStyle] != loadedHomeStyle ||
		userPreferences[UserPreferences.serverHomeLayout] != loadedServerLayout ||
		HomeScreenSectionsPlugin.addedKeys() != loadedPluginRows ||
		userPreferences[UserPreferences.seerrRows] != loadedSeerrRows ||
		userPreferences[UserPreferences.continueWatchingCardShape] != loadedContinueWatchingShape ||
		userPreferences[UserPreferences.homeRowsCardShape] != loadedHomeRowsShape

	// Special rows
	private val notificationsRow by lazy { NotificationsHomeFragmentRow(lifecycleScope, notificationsRepository) }
	private val nowPlaying by lazy { HomeFragmentNowPlayingRow(lifecycleScope, playbackManager, mediaManager) }

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		adapter = RecoveringHomeRowsAdapter(lifecycleScope, lifecycle, ::onHomeLoadFailure)

		// Session publication and preference restoration can finish after this fragment
		// is created. Restart for the ready session instead of abandoning a stale load.
		combine(sessionRepository.currentSession, sessionRepository.state) { session, state ->
			session.takeIf { state == SessionRepositoryState.READY }
		}.distinctUntilChanged().onEach { session ->
			if (session != null) {
				loadHomeRows()
			} else {
				homeLoadGeneration++
				homeLoadJob?.cancel()
				(adapter as RecoveringHomeRowsAdapter).cancelRequests()
				cancelRowPages()
				homeErrorDialog?.dismiss()
			}
		}.launchIn(lifecycleScope)

		onItemViewClickedListener = CompositeClickedListener().apply {
			registerListener(ItemViewClickedListener())
			registerListener(notificationsRow::onItemClicked)
		}

		onItemViewSelectedListener = CompositeSelectedListener().apply {
			registerListener(ItemViewSelectedListener())
		}

		customMessageRepository.message
			.flowWithLifecycle(lifecycle, Lifecycle.State.RESUMED)
			.onEach { message ->
				when (message) {
					CustomMessage.RefreshCurrentItem -> refreshCurrentItem()
					CustomMessage.HomeShortcutsChanged -> loadHomeRows()
					CustomMessage.NextUpChanged -> loadHomeRows()
					else -> Unit
				}
			}.launchIn(lifecycleScope)

		lifecycleScope.launch {
			lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
				// Receive completion both after returning and if reporting finishes late.
				dataRefreshService.playbackUpdates
					.onEach { revision ->
						if (revision > handledPlaybackRevision) {
							handledPlaybackRevision = revision
							// Empty rows are removed from the visible adapter, so refreshing
							// existing rows cannot bring Next up back. Recreate all configured
							// rows in their saved order after the server finishes the report.
							loadHomeRows()
						}
					}
					.launchIn(this)
			}
		}

		// Changes from the server never move rows while Home is on screen; they're picked up the
		// next time Home comes back. Servers also send metadata-only updates often (every minute
		// on some), and only added or removed titles change what Home shows.
		api.webSocket.subscribe<UserDataChangedMessage>()
			.onEach { serverChanged = true }
			.launchIn(lifecycleScope)
		api.webSocket.subscribe<LibraryChangedMessage>()
			.filter { message -> message.data?.let { it.itemsAdded.isNotEmpty() || it.itemsRemoved.isNotEmpty() } == true }
			.onEach { serverChanged = true }
			.launchIn(lifecycleScope)

		// Subscribe to Audio messages
		mediaManager.addAudioEventListener(this)
	}

	/**
	 * Rebuilds the home rows if the home section preferences (order/selection) have changed
	 * since they were last loaded. Called when the settings dialog is dismissed, since that
	 * dialog is an overlay within this same fragment's lifecycle - onResume() never fires for it.
	 */
	fun reloadHomeRowsIfSectionsChanged() {
		lifecycleScope.launch(Dispatchers.IO) {
			val sectionsChanged = homePreferencesChanged()
			if (sectionsChanged) withContext(Dispatchers.Main) { loadHomeRows() }
		}
	}

	private fun loadHomeRows() {
		val session = sessionRepository.currentSession.value ?: return
		if (sessionRepository.state.value != SessionRepositoryState.READY) return
		homeLoadJob?.cancel()
		cancelRowPages()
		val generation = ++homeLoadGeneration
		val current = {
			generation == homeLoadGeneration && session == sessionRepository.currentSession.value &&
				sessionRepository.state.value == SessionRepositoryState.READY
		}
		homeErrorShown = false
		homeErrorDialog?.dismiss()
		homeErrorDialog = null
		(adapter as RecoveringHomeRowsAdapter).beginLoad(current)
		homeLoadJob = lifecycleScope.launch(Dispatchers.IO) {
			try {
				recoverHomeLoad(current) { buildHomeRows(current) }
			} catch (cancelled: CancellationException) {
				throw cancelled
			} catch (failure: Exception) {
				withContext(Dispatchers.Main) { if (current()) onHomeLoadFailure(failure) }
			}
		}
	}

	private suspend fun buildHomeRows(current: () -> Boolean): Unit = coroutineScope {
		org.jellyfin.androidtv.util.StartupTrace.mark("Home rows requested")
		val currentUser = withTimeoutOrNull(30.seconds) {
			userRepository.currentUser.filterNotNull().first()
		} ?: throw IOException("Home user not ready")

		// The server checks run side by side instead of one after another, and the Seerr probe
		// never holds up the other rows: its rows are added once it answers.
		val prefetchedViews = async {
			try { userViewsRepository.views.first() } catch (err: CancellationException) { throw err } catch (_: Exception) { null }
		}
		suspend fun libraries() = prefetchedViews.await() ?: userViewsRepository.views.first()
		val pluginSectionsAsync = async { HomeScreenSectionsPlugin.sections(api, currentUser.id) }
		val seerrProbe = async {
			try { SeerrFin.discover(api, SeerrFin.rows.first().second) != null } catch (err: CancellationException) { throw err } catch (_: Exception) { false }
		}

		val shortcutScope = shortcutPreferences.scope
		loadedShortcuts = shortcutPreferences.shortcuts
		loadedWatchLater = watchLaterPreferences.items
		val shortcuts = if (loadedShortcuts.isEmpty()) emptyList() else loadHomeShortcuts(api, loadedShortcuts, libraries())

		// Start out with default sections
		val homesections = userSettingPreferences.activeHomesections
		loadedHomeSections = homesections
		loadedHiddenRecommendations = recommendationPreferences.hiddenRows
		loadedLatestMoviesLimit = userSettingPreferences[UserSettingPreferences.latestMoviesItemLimit]
		loadedLatestShowsLimit = userSettingPreferences[UserSettingPreferences.latestShowsItemLimit]
		loadedRecentlyAddedMoviesLimit = userSettingPreferences[UserSettingPreferences.recentlyAddedMoviesItemLimit]
		loadedRecentlyAddedShowsLimit = userSettingPreferences[UserSettingPreferences.recentlyAddedShowsItemLimit]
		loadedHideWatchedLatestMovies = userSettingPreferences[UserSettingPreferences.hideWatchedLatestMovies]
		loadedHideWatchedRecentlyAddedMovies = userSettingPreferences[UserSettingPreferences.hideWatchedRecentlyAddedMovies]
		loadedSeerrRows = userPreferences[UserPreferences.seerrRows]

		// Make sure the rows are empty
		val rows = mutableListOf<HomeFragmentRow>(HomeFragmentShortcutsRow(shortcuts))
		// The top bar Home style shows larger Continue Watching cards and Latest Movies as posters
		loadedHomeStyle = userPreferences[UserPreferences.homeStyle]
		val topBar = userPreferences[UserPreferences.newHomeEnabled] && loadedHomeStyle == HomeStyle.TOP_BAR
		// Card style settings (#123): Continue Watching and Up Next follow one choice, every other row the other
		loadedContinueWatchingShape = userPreferences[UserPreferences.continueWatchingCardShape]
		loadedHomeRowsShape = userPreferences[UserPreferences.homeRowsCardShape]
		fun presenterFor(shape: CardShape, continueWatching: Boolean) = when {
			shape == CardShape.PORTRAIT -> CardPresenter.homeRows(PORTRAIT_CARD_HEIGHT, portrait = true)
			// The top bar style shows larger landscape Continue Watching cards
			continueWatching && topBar -> CardPresenter.homeRows(TOP_BAR_LARGE_CARD_HEIGHT, portrait = false)
			else -> null
		}
		val continueWatchingPresenter = presenterFor(loadedContinueWatchingShape, continueWatching = true)
		val otherRowsPresenter = presenterFor(loadedHomeRowsShape, continueWatching = false)
		val continueWatchingRows = mutableSetOf<HomeFragmentRow>()
		fun MutableList<HomeFragmentRow>.addContinueWatching(row: HomeFragmentRow) { add(row); continueWatchingRows += row }

		// Check for coroutine cancellation
		if (!current()) throw CancellationException("Home load replaced")

		// The server's Home Screen Sections plugin (#107): asked once, then followed when the user chose it
		val pluginSections = pluginSectionsAsync.await()
		loadedServerLayout = userPreferences[UserPreferences.serverHomeLayout]
		if (pluginSections != null && loadedServerLayout == ServerHomeLayout.ASK) withContext(Dispatchers.Main) { askServerHomeLayout() }
		val usePlugin = pluginSections != null && loadedServerLayout == ServerHomeLayout.ON
		if (usePlugin) for (section in requireNotNull(pluginSections)) when (section.section) {
			"ContinueWatching" -> rows.addContinueWatching(helper.loadResumeVideo())
			"NextUp" -> rows.addContinueWatching(helper.loadNextUp())
			"ContinueWatchingNextUp" -> rows.addContinueWatching(HomeFragmentContinueWatchingNextUpRow(api))
			"MyMedia" -> rows.add(HomeFragmentViewsRow(small = false))
			"LiveTv" -> if (currentUser.policy?.enableLiveTvAccess == true) {
				rows.add(HomeFragmentLiveTVRow(requireActivity(), userRepository))
				rows.add(helper.loadOnNow())
			}
			else -> rows.add(PluginSectionRow(api, currentUser.id, section))
		}

		// Actually add the sections
		if (!usePlugin) for (section in homesections) when (section) {
			HomeSectionType.LATEST_MEDIA -> rows.add(helper.loadRecentlyAdded(libraries(), loadedRecentlyAddedMoviesLimit, loadedRecentlyAddedShowsLimit, loadedHideWatchedRecentlyAddedMovies))
			HomeSectionType.LIBRARY_TILES_SMALL -> rows.add(HomeFragmentViewsRow(small = false))
			HomeSectionType.LIBRARY_BUTTONS -> rows.add(HomeFragmentViewsRow(small = true))
			HomeSectionType.RESUME -> rows.addContinueWatching(helper.loadResumeVideo())
			HomeSectionType.RESUME_AUDIO -> rows.add(helper.loadResumeAudio())
			HomeSectionType.RESUME_BOOK -> Unit // Books are not (yet) supported
			HomeSectionType.ACTIVE_RECORDINGS -> rows.add(helper.loadLatestLiveTvRecordings())
			HomeSectionType.NEXT_UP -> rows.addContinueWatching(helper.loadNextUp())
			HomeSectionType.LIVE_TV -> if (currentUser.policy?.enableLiveTvAccess == true) {
				rows.add(HomeFragmentLiveTVRow(requireActivity(), userRepository))
				rows.add(helper.loadOnNow())
			}

			HomeSectionType.LATEST_MOVIES -> rows.add(helper.loadLatestMovies(loadedLatestMoviesLimit, loadedHideWatchedLatestMovies))
			HomeSectionType.LATEST_SHOWS -> rows.add(helper.loadLatestShows(loadedLatestShowsLimit))
			HomeSectionType.BECAUSE_YOU_WATCHED -> rows.add(HomeFragmentBecauseYouWatchedRow(api, loadedHiddenRecommendations))
			HomeSectionType.COLLECTIONS -> rows.add(HomeFragmentCollectionsRow(api, libraries()))
			HomeSectionType.WATCH_AGAIN -> rows.add(helper.loadWatchAgain())
			HomeSectionType.GENRES -> rows.add(HomeFragmentGenreRow(api))
			HomeSectionType.CONTINUE_WATCHING_NEXT_UP -> rows.addContinueWatching(HomeFragmentContinueWatchingNextUpRow(api))
			HomeSectionType.WATCH_LATER -> rows.add(HomeFragmentShortcutsRow(loadHomeShortcuts(api, loadedWatchLater, emptyList(), true), R.string.watch_later))
			HomeSectionType.FAVORITES -> rows.add(helper.loadFavorites())
			HomeSectionType.RECENTLY_ADDED_MOVIES -> rows.add(helper.loadRecentlyAddedMovies(loadedRecentlyAddedMoviesLimit, loadedHideWatchedRecentlyAddedMovies))
			HomeSectionType.RECENTLY_ADDED_SHOWS -> rows.add(helper.loadRecentlyAddedShows(loadedRecentlyAddedShowsLimit))
			HomeSectionType.RECENTLY_ADDED_ALBUMS -> rows.add(helper.loadRecentlyAddedAlbums())
			HomeSectionType.RECENTLY_ADDED_ARTISTS -> rows.add(helper.loadRecentlyAddedArtists())
			HomeSectionType.RECENTLY_ADDED_MUSIC_VIDEOS -> rows.add(helper.loadRecentlyAddedMusicVideos())
			HomeSectionType.RECENTLY_ADDED_BOOKS -> rows.add(helper.loadRecentlyAddedBooks())
			HomeSectionType.RECENTLY_ADDED_AUDIOBOOKS -> rows.add(helper.loadRecentlyAddedAudiobooks())
			HomeSectionType.LATEST_ALBUMS -> rows.add(helper.loadLatestAlbums())
			HomeSectionType.LATEST_MUSIC_VIDEOS -> rows.add(helper.loadLatestMusicVideos())
			HomeSectionType.LATEST_BOOKS -> rows.add(helper.loadLatestBooks())
			HomeSectionType.LATEST_AUDIOBOOKS -> rows.add(helper.loadLatestAudiobooks())

			HomeSectionType.FITS_TONIGHT -> rows.add(HomeFragmentFitsTonightRow(api))

			HomeSectionType.NONE -> Unit
		}
		// Rows only the server's plugin offers, added in Settings > Home (#107)
		if (!usePlugin && pluginSections != null) {
			loadedPluginRows = HomeScreenSectionsPlugin.addedKeys()
			HomeScreenSectionsPlugin.extraSections(pluginSections)
				.filter { HomeScreenSectionsPlugin.key(it) in loadedPluginRows }
				.forEach { rows.add(PluginSectionRow(api, currentUser.id, it)) }
		}

		// Add sections to layout
		withContext(Dispatchers.Main) {
			if (!current() || shortcutScope != shortcutPreferences.scope) throw CancellationException("Home account changed")
			@Suppress("UNCHECKED_CAST")
			val rowsAdapter = adapter as MutableObjectAdapter<Row>
			val cardPresenter = CardPresenter.homeRows()

			(rowsAdapter as RecoveringHomeRowsAdapter).beginLoad(current)

			// Clear any rows from a previous load (e.g. rebuilding after a home section preference change)
			rowsAdapter.clear()
			currentItem = null
			currentRow = null

			// Add rows in order
			notificationsRow.addToRowsAdapter(requireContext(), cardPresenter, rowsAdapter)
			nowPlaying.addToRowsAdapter(requireContext(), cardPresenter, rowsAdapter)
			for (row in rows) {
				// The shortcut, library and Live TV button rows keep their own cards
				val styled = row !is HomeFragmentShortcutsRow && row !is HomeFragmentViewsRow && row !is HomeFragmentLiveTVRow
				val presenter = if (row in continueWatchingRows) continueWatchingPresenter else if (styled) otherRowsPresenter else null
				row.addToRowsAdapter(requireContext(), presenter ?: cardPresenter, rowsAdapter)
			}

			// Wire up Live TV sibling rows so the On Now row removes the buttons row when empty
			for (i in 0 until rowsAdapter.size()) {
				val listRow = rowsAdapter.get(i) as? ListRow ?: continue
				val itemAdapter = listRow.adapter as? ItemRowAdapter ?: continue
				if (itemAdapter.queryType == QueryType.LiveTvProgram && i > 0) {
					val previousRow = rowsAdapter.get(i - 1)
					if (previousRow != null) itemAdapter.setSiblingRow(previousRow)
				}
			}
			org.jellyfin.androidtv.util.StartupTrace.mark("Home rows shown")
		}

		// Seerr discover rows through the SeerrFin plugin (#100); the probe also tells settings it's there
		val seerrAvailable = seerrProbe.await()
		SeerrFin.available.value = seerrAvailable
		if (seerrAvailable && loadedSeerrRows) withContext(Dispatchers.Main) {
			if (!current()) throw CancellationException("Home account changed")
			@Suppress("UNCHECKED_CAST")
			val rowsAdapter = adapter as MutableObjectAdapter<Row>
			val presenter = otherRowsPresenter ?: CardPresenter.homeRows()
			// Your own requests first, then what's trending and coming up
			SeerrRequestsRow(api).addToRowsAdapter(requireContext(), presenter, rowsAdapter)
			SeerrFin.rows.forEach { (title, path) -> SeerrDiscoverRow(api, title, path).addToRowsAdapter(requireContext(), presenter, rowsAdapter) }
		}
	}

	/** Asks once whether Home should follow the server's Home Screen Sections layout (#107). */
	private fun askServerHomeLayout() {
		if (!isAdded) return
		var answered = false
		fun answer(layout: ServerHomeLayout) {
			answered = true
			userPreferences[UserPreferences.serverHomeLayout] = layout
			if (layout == ServerHomeLayout.ON) loadHomeRows()
		}
		LumaFinMenuDialog(requireContext(), viewLifecycleOwner, getString(R.string.server_home_layout_question),
			getString(R.string.server_home_layout_question_detail), fitContent = true).apply {
			button(getString(R.string.server_home_layout_keep)) { dismiss(); answer(ServerHomeLayout.OFF) }
			button(getString(R.string.server_home_layout_use), primary = true) { dismiss(); answer(ServerHomeLayout.ON) }
			// Back keeps LumaFin's layout and doesn't ask again; Settings > Home can change it
			onDismiss { if (!answered) answer(ServerHomeLayout.OFF) }
			show()
		}
	}

	private fun onHomeLoadFailure(failure: Exception) {
		Timber.w(failure, "Home loading failed after recovery attempts")
		val generation = homeLoadGeneration
		val session = sessionRepository.currentSession.value
		lifecycleScope.launch {
			lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
			if (generation != homeLoadGeneration || session != sessionRepository.currentSession.value || homeErrorShown || !isAdded) return@launch
			homeErrorShown = true
			homeErrorDialog = LumaFinMenuDialog(requireContext(), viewLifecycleOwner,
                getString(R.string.home_load_failed_title), getString(R.string.home_load_failed_message), fitContent = true).apply {
                button(getString(android.R.string.cancel)) { dismiss() }
                button(getString(R.string.home_shortcut_retry), primary = true) {
                    dismiss()
                    if (isAdded && generation == homeLoadGeneration && session == sessionRepository.currentSession.value) loadHomeRows()
                }
                onDismiss { homeErrorDialog = null }
                show()
            }
		}
	}

	override fun onStop() {
		homeErrorDialog?.dismiss()
		super.onStop()
	}

	override fun onKey(v: View?, keyCode: Int, event: KeyEvent?): Boolean {
		if (event?.action != KeyEvent.ACTION_UP) return false
		val row = currentRow
		val header = row?.headerItem as? RecommendationHeaderItem
		val item = currentItem
		if (keyCode == KeyEvent.KEYCODE_MENU && item is HomeShortcutRowItem && !item.available) {
			val menu = PopupMenu(requireContext(), v ?: requireView())
			item.baseItem?.let { if (item.watchLater) org.jellyfin.androidtv.util.addWatchLaterMenu(menu, requireActivity(), it) else addHomeShortcutMenu(menu, requireActivity(), it) }
			menu.menu.add(R.string.home_shortcut_retry).setOnMenuItemClickListener { loadHomeRows(); true }
			menu.showLumaFin(v ?: requireView(), item.getCardName(requireContext()))
			return true
		}
		// A pinned genre or studio (#96) only offers Unpin
		if (keyCode == KeyEvent.KEYCODE_MENU && item is HomeShortcutRowItem && item.filter != null) {
			val menu = PopupMenu(requireContext(), v ?: requireView())
			item.baseItem?.let { addHomeShortcutMenu(menu, requireActivity(), it) }
			menu.showLumaFin(v ?: requireView(), item.baseItem?.name)
			return true
		}
		if (keyCode == KeyEvent.KEYCODE_MENU && header != null && item?.baseItem != null) {
			val menu = keyProcessor.createItemMenu(item, item.baseItem?.userData, requireActivity())
			menu.menu.add(0, 1001, 300, R.string.recommendation_why).setOnMenuItemClickListener {
				LumaFinMenuDialog(requireContext(), viewLifecycleOwner, getString(R.string.because_you_watched, header.seedName),
                    getString(R.string.recommendation_explanation, header.seedName), fitContent = true).apply {
                    button(getString(android.R.string.ok), primary = true) { dismiss() }
                    show()
                }
				true
			}
			menu.menu.add(0, 1002, 301, R.string.recommendation_hide).setOnMenuItemClickListener {
				recommendationPreferences.hide(header.seedId, header.seedName)
				loadedHiddenRecommendations = recommendationPreferences.hiddenRows
				@Suppress("UNCHECKED_CAST")
				val rows = adapter as MutableObjectAdapter<Row>
				val index = rows.indexOf(row)
				rows.remove(row)
				currentItem = null
				currentRow = null
				if (rows.size() > 0) setSelectedPosition(index.coerceIn(0, rows.size() - 1))
				android.widget.Toast.makeText(requireContext(), R.string.recommendation_hidden, android.widget.Toast.LENGTH_LONG).show()
				true
			}
			menu.showLumaFin(requireActivity(), item.baseItem?.name)
			return true
		}
		return keyProcessor.handleKey(keyCode, currentItem, activity)
	}

	private fun restoreFocusedBackdrop() {
		val grid = verticalGridView ?: return
		val focused = grid.findFocus() ?: return
		val rowHolder = grid.findContainingViewHolder(focused) as? ItemBridgeAdapter.ViewHolder ?: return
		val row = rowHolder.item as? ListRow ?: return
		val cards = (rowHolder.viewHolder as? ListRowPresenter.ViewHolder)?.gridView ?: return
		val cardHolder = cards.findContainingViewHolder(focused) as? ItemBridgeAdapter.ViewHolder ?: return
		val item = cardHolder.item as? BaseRowItem ?: return
		currentItem = item
		currentRow = row
		backgroundService.setBackground(item.baseItem)
	}

	// Back further down Home first returns to the top row; at the top it goes on to the exit check
	private val backToTop = object : androidx.activity.OnBackPressedCallback(false) {
		override fun handleOnBackPressed() {
			isEnabled = false
			setSelectedPosition(0, true)
			verticalGridView?.requestFocus()
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		backToTop.isEnabled = selectedPosition > 0
		requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backToTop)
		applyRowSpacing()
		fun View?.insideRows() = this != null && generateSequence(this) { it.parent as? View }.any { it === view }
		val listener = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { old, focused ->
			if (focused.insideRows() && !old.insideRows()) restoreFocusedBackdrop()
		}
		view.listenForFocusWhileAttached(listener)
	}

	override fun onResume() {
		super.onResume()
		view?.post { if (isResumed) restoreFocusedBackdrop() }

		//React to deletion
		if (currentRow != null && currentItem != null && currentItem?.baseItem != null && currentItem!!.baseItem!!.id == dataRefreshService.lastDeletedItemId) {
			@Suppress("UNCHECKED_CAST")
			val rowItems = currentRow!!.adapter as? MutableObjectAdapter<Any>
			rowItems?.remove(currentItem!!)
			currentItem = null
			dataRefreshService.lastDeletedItemId = null
		}

		if (!justLoaded) {
			lifecycleScope.launch(Dispatchers.IO) {
				val sectionsChanged = homePreferencesChanged()

				withContext(Dispatchers.Main) {
					if (sectionsChanged) {
						// Home section preferences changed (e.g. reordered in Settings) - rebuild from scratch
						loadHomeRows()
					} else {
						// Refresh rows in place so the cursor stays where it was; server changes since
						// Home was last shown reload every row. Playback rebuilds rows through
						// playbackUpdates, which also brings back rows that were empty.
						refreshRows(force = serverChanged, delayed = false)
						serverChanged = false
					}
				}
			}
		} else {
			justLoaded = false
		}

		// Update audio queue
		Timber.i("Updating audio queue in HomeFragment (onResume)")
		nowPlaying.update(requireContext(), adapter as MutableObjectAdapter<Row>)
	}

	override fun onQueueStatusChanged(hasQueue: Boolean) {
		if (activity == null || requireActivity().isFinishing) return

		Timber.i("Updating audio queue in HomeFragment (onQueueStatusChanged)")
		nowPlaying.update(requireContext(), adapter as MutableObjectAdapter<Row>)
	}

	private fun refreshRows(force: Boolean = false, delayed: Boolean = true) {
		lifecycleScope.launch {
			if (delayed) delay(1.5.seconds)

			repeat(adapter.size()) { i ->
				val rowAdapter = (adapter[i] as? ListRow)?.adapter as? ItemRowAdapter
				if (force) rowAdapter?.Retrieve()
				else rowAdapter?.ReRetrieveIfNeeded()
			}
		}
	}

	private fun refreshCurrentItem() {
		val adapter = currentRow?.adapter as? ItemRowAdapter ?: return
		val item = currentItem ?: return

		Timber.i("Refresh item ${item.getFullName(requireContext())}")
		adapter.refreshItem(api, this, item)
	}

	private fun cancelRowPages() {
		for (index in 0 until (adapter?.size() ?: 0)) {
			((adapter[index] as? ListRow)?.adapter as? ItemRowAdapter)?.pageRequest?.cancel()
		}
	}

	override fun onDestroy() {
		homeLoadGeneration++
		homeLoadJob?.cancel()
		(adapter as? RecoveringHomeRowsAdapter)?.cancelRequests()
		homeErrorDialog?.dismiss()
		cancelRowPages()
		super.onDestroy()

		mediaManager.removeAudioEventListener(this)
	}

	private inner class ItemViewClickedListener : OnItemViewClickedListener {
		override fun onItemClicked(
			itemViewHolder: Presenter.ViewHolder?,
			item: Any?,
			rowViewHolder: RowPresenter.ViewHolder?,
			row: Row?,
		) {
			if (item is GridButton) {
				when (item.id) {
					LiveTvOption.LIVE_TV_GUIDE_OPTION_ID -> navigationRepository.navigate(Destinations.liveTvGuide)
					LiveTvOption.LIVE_TV_SCHEDULE_OPTION_ID -> navigationRepository.navigate(Destinations.liveTvSchedule)
					LiveTvOption.LIVE_TV_RECORDINGS_OPTION_ID -> navigationRepository.navigate(Destinations.liveTvRecordings)
					LiveTvOption.LIVE_TV_SERIES_OPTION_ID -> navigationRepository.navigate(Destinations.liveTvSeriesRecordings)
				}
			}

			// A Seerr title (#100) opens its own page, where it can be requested; one that has arrived opens in the library
			if (item is SeerrItem) {
				val libraryItem = item.jellyfinItemId
				if (libraryItem != null) navigationRepository.navigate(Destinations.itemDetails(libraryItem))
				else navigationRepository.navigate(Destinations.seerrDetails(item.mediaType, item.mediaId))
				return
			}

			if (item is GenreTile) {
				navigationRepository.navigate(Destinations.genreDetails(item.name))
				return
			}

			if (item is HomeShortcutRowItem && !item.available) {
				android.widget.Toast.makeText(requireContext(), if (item.watchLater) R.string.watch_later_unavailable_hint else R.string.home_shortcut_unavailable_hint, android.widget.Toast.LENGTH_LONG).show()
				return
			}
			// A pinned genre or studio opens its library limited to it (#96)
			if (item is HomeShortcutRowItem) item.filter?.let { filter ->
				navigationRepository.navigate(Destinations.libraryFiltered(filter.library, filter.title, genre = filter.genre, studioId = filter.studioId, favoritesOnly = filter.favoritesOnly))
				return
			}
			if (item !is BaseRowItem) return
			if (row !is ListRow) return
			@Suppress("UNCHECKED_CAST")
			itemLauncher.launch(item, row.adapter as MutableObjectAdapter<Any>, requireContext())
		}
	}

	private inner class ItemViewSelectedListener : OnItemViewSelectedListener {
		override fun onItemSelected(
			itemViewHolder: Presenter.ViewHolder?,
			item: Any?,
			rowViewHolder: RowPresenter.ViewHolder?,
			row: Row?,
		) {
			backToTop.isEnabled = selectedPosition > 0
			// Adapter rebuilding/restored focus can report a temporary null selection.
			// Keep the backdrop until an actual replacement item is selected.
			if (item == null) return
			// A Seerr title (#100): fill the preview and backdrop from Seerr
			if (item is SeerrItem) {
				currentItem = null
				focusedItem.value = item.previewItem()
				focusedItemIndex = (row as? ListRow)?.adapter?.positionOf(item) ?: -1
				backgroundService.setBackgroundUrl(item.imageUrl)
				// The description and logo load after; only applied if the card is still focused
				lifecycleScope.launch {
					val overview = SeerrFin.enrich(api, item)
					if (focusedItem.value?.id == item.previewItem().id) focusedItem.value = item.previewItem(overview)
				}
				return
			}
			// A genre tile: its name, a short line and its artwork, like the other cards
			if (item is GenreTile) {
				currentItem = null
				focusedItem.value = BaseItemDto(
					id = UUID.nameUUIDFromBytes("genre|${item.name}".toByteArray()),
					name = item.name,
					type = BaseItemKind.GENRE,
					overview = getString(R.string.preview_genre_hint, item.name),
				)
				focusedItemIndex = (row as? ListRow)?.adapter?.positionOf(item) ?: -1
				backgroundService.setBackgroundUrl(item.imageUrl)
				return
			}
			if (item !is BaseRowItem) {
				currentItem = null
				focusedItem.value = null
				focusedItemIndex = (row as? ListRow)?.adapter?.positionOf(item) ?: -1
				//fill in default background
				backgroundService.clearBackgrounds()
			} else {
				currentItem = item
				focusedItem.value = item.baseItem
				currentRow = row as ListRow
				focusedItemIndex = row.adapter.positionOf(item)

				val itemRowAdapter = row.adapter as? ItemRowAdapter
				itemRowAdapter?.loadMoreItemsIfNeeded(itemRowAdapter.indexOf(item))

				backgroundService.setBackground(item.baseItem)
			}
		}
	}
}

private fun ObjectAdapter.positionOf(item: Any): Int = (0 until size()).firstOrNull { get(it) == item } ?: -1
