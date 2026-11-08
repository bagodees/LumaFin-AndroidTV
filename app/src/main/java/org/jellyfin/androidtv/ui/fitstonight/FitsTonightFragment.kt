package org.jellyfin.androidtv.ui.fitstonight

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.ButtonBase
import org.jellyfin.androidtv.ui.base.button.ButtonDefaults
import org.jellyfin.androidtv.ui.base.rememberAccessibilityOptions
import org.jellyfin.androidtv.ui.home.MainNavigationFrame
import org.jellyfin.androidtv.ui.setup.SetupStatus
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbarActiveButton
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemBackdropImages
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.apiclient.parentBackdropImages
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.playback.PlaybackLauncher
import org.jellyfin.androidtv.util.PlaybackHelper
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "Fits tonight" (#87): pick how much time you have and see what fits, with why each was chosen. */
class FitsTonightFragment : Fragment() {
	private val playbackLauncher: PlaybackLauncher by inject()
	private val playbackHelper: PlaybackHelper by inject()
	private val navigationRepository: NavigationRepository by inject()

	// The card focused last, so coming back from playback or details returns to it
	private var lastFocused: FocusRequester? = null

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		// Same readability gradient as Home, libraries and search over the backdrop
		view.setBackgroundResource(R.drawable.details_readability_gradient)
		// Coming back, this view gets focus again and Compose would pick the side menu item nearest to
		// where the card was; move it back to the card instead
		view.viewTreeObserver.addOnGlobalFocusChangeListener { old, new ->
			if (old == null && new != null && view.findFocus() === new) view.post { lastFocused?.let { runCatching { it.requestFocus() } } }
		}
	}

	override fun onDestroyView() {
		super.onDestroyView()
		lastFocused = null
	}

	override fun onCreateView(inflater: android.view.LayoutInflater, container: android.view.ViewGroup?, savedInstanceState: Bundle?) = content {
		val preferences = koinInject<UserPreferences>()
		val api = koinInject<ApiClient>()
		val repository = remember { FitsTonightRepository(api) }
		var choice by remember { mutableStateOf(FitsTime.fromMinutes(preferences[UserPreferences.fitsTonightMinutes])) }
		var until by remember { mutableIntStateOf(preferences[UserPreferences.fitsTonightUntil]) }
		var loaded by remember { mutableStateOf<FitsCandidates?>(null) }
		LaunchedEffect(Unit) { loaded = repository.load() }

		val now = remember(choice, until, loaded) { LocalTime.now() }
		val untilTime = LocalTime.ofSecondOfDay(until * 60L)
		// A finish time from an earlier evening has gone by: show "Until…" and fall back to the usual hour
		val untilAhead = untilIsAhead(now, untilTime)
		val selected = if (choice == FitsTime.UNTIL && !untilAhead) FitsTime.Default else choice
		val available = if (selected == FitsTime.UNTIL) minutesUntil(now, untilTime) else selected.minutes
		val groups = remember(loaded, available) { loaded?.let { pickFits(it.candidates, available) } }
		val chipFocus = remember { FocusRequester() }
		val listState = rememberLazyListState()
		val scope = rememberCoroutineScope()
		LaunchedEffect(Unit) {
			withFrameNanos { }
			runCatching { chipFocus.requestFocus() }
		}

		fun choose(time: FitsTime) {
			choice = time
			preferences[UserPreferences.fitsTonightMinutes] = time.minutes
		}

		MainNavigationFrame(MainToolbarActiveButton.FitsTonight, chipFocus) { _ ->
			Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 4.dp)) {
				Text(stringResource(R.string.fits_tonight), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
				Text(stringResource(R.string.fits_tonight_question), color = LumaFinPalette.SecondaryText, fontSize = 16.sp)
				Spacer(Modifier.height(14.dp))
				Row(Modifier.focusRestorer().focusGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
					for (time in FitsTime.entries) {
						val label = when {
							time != FitsTime.UNTIL -> stringResource(timeLabel(time))
							untilAhead -> stringResource(R.string.fits_time_until, formatClock(untilTime))
							else -> stringResource(R.string.fits_time_until_pick)
						}
						TimeChip(
							label = label,
							selected = time == selected,
							onClick = {
								if (time == FitsTime.UNTIL) pickUntil(now) { minutes ->
									until = minutes
									preferences[UserPreferences.fitsTonightUntil] = minutes
									choose(FitsTime.UNTIL)
								} else choose(time)
							},
							modifier = if (time == selected) Modifier.focusRequester(chipFocus) else Modifier,
						)
					}
				}
				Spacer(Modifier.height(16.dp))
				when {
					groups == null -> SetupStatus(stringResource(R.string.fits_loading), busy = true)
					groups.isEmpty() -> Text(stringResource(R.string.fits_nothing), color = LumaFinPalette.SecondaryText, fontSize = 16.sp)
					else -> Box(Modifier.fillMaxSize()) {
						LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(14.dp),
							contentPadding = PaddingValues(top = 6.dp, bottom = 400.dp)) {
						for ((groupIndex, entry) in groups.entries.withIndex()) item(key = entry.key) {
							val (group, picks) = entry
							Column {
								Text(stringResource(groupLabel(group)), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
								Spacer(Modifier.height(8.dp))
								LazyRow(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(16.dp),
									contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)) {
									items(picks, key = { it.candidate.id }) { pick ->
										val item = loaded?.items?.get(pick.candidate.id) ?: return@items
										FitsCard(item, pick, now, api,
											onPlay = { play(pick, loaded?.items.orEmpty()) },
											onDetails = { navigationRepository.navigate(Destinations.itemDetails(item.id)) },
											onFocused = { focusRequester ->
												lastFocused = focusRequester
												scope.launch { listState.animateScrollToItem(groupIndex) }
											})
									}
								}
							}
						}
						}
						// Rows slide under the time choices through a fade, never half-hidden behind them
						Box(Modifier.fillMaxWidth().height(18.dp).background(
							Brush.verticalGradient(listOf(LumaFinPalette.Background, Color.Transparent))))
					}
				}
			}
		}
	}

	/** One title plays the usual way (resume point, intros, next episodes); "2 episodes fit" plays exactly those. */
	private fun play(pick: FitsPick, items: Map<java.util.UUID, BaseItemDto>) {
		val queue = pick.playQueue.mapNotNull(items::get)
		if (queue.size > 1) playbackLauncher.launch(requireContext(), queue, position = 0)
		else playbackHelper.retrieveAndPlay(pick.candidate.id, false, requireContext())
	}

	private fun pickUntil(now: LocalTime, onPicked: (Int) -> Unit) {
		// Quarter hours from the next one, six hours ahead
		val first = now.withSecond(0).withNano(0).plusMinutes((15 - now.minute % 15).toLong())
		val times = List(24) { first.plusMinutes(it * 15L) }
		AlertDialog.Builder(requireContext())
			.setTitle(R.string.fits_until_title)
			.setItems(times.map(::formatClock).toTypedArray()) { _, index -> onPicked(times[index].toSecondOfDay() / 60) }
			.show()
	}
}

private fun timeLabel(time: FitsTime) = when (time) {
	FitsTime.HALF_HOUR -> R.string.fits_time_30
	FitsTime.HOUR -> R.string.fits_time_60
	FitsTime.HOUR_AND_HALF -> R.string.fits_time_90
	FitsTime.TWO_HOURS -> R.string.fits_time_120
	FitsTime.THREE_HOURS, FitsTime.UNTIL -> R.string.fits_time_180
}

private fun groupLabel(group: FitsGroup) = when (group) {
	FitsGroup.RESUME -> R.string.fits_group_resume
	FitsGroup.NEXT_EPISODE -> R.string.fits_group_next_episode
	FitsGroup.SOMETHING_NEW -> R.string.fits_group_something_new
	FitsGroup.UNKNOWN_LENGTH -> R.string.fits_group_unknown
}

private fun formatClock(time: LocalTime): String = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** "38 min", "1 h 32 m" or "2 h". */
internal fun formatLength(minutes: Int): String = when {
	minutes < 60 -> "$minutes min"
	minutes % 60 == 0 -> "${minutes / 60} h"
	else -> "${minutes / 60} h ${minutes % 60} m"
}

@Composable
private fun TimeChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
	ButtonBase(
		onClick = onClick,
		shape = RoundedCornerShape(50),
		colors = ButtonDefaults.colors(
			containerColor = if (selected) LumaFinPalette.Selected else LumaFinPalette.Control,
			contentColor = if (selected) LumaFinPalette.SelectedText else Color.White,
		),
		modifier = modifier.height(44.dp),
	) {
		Box(Modifier.align(Alignment.Center).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
			Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
		}
	}
}

@Composable
private fun FitsCard(
	item: BaseItemDto,
	pick: FitsPick,
	now: LocalTime,
	api: ApiClient,
	onPlay: () -> Unit,
	onDetails: () -> Unit,
	onFocused: (FocusRequester) -> Unit,
) {
	val interactions = remember { MutableInteractionSource() }
	val focused by interactions.collectIsFocusedAsState()
	val focusRequester = remember { FocusRequester() }
	val accessibility = rememberAccessibilityOptions()
	val scale by animateFloatAsState(if (focused) 1.05f else 1f)
	LaunchedEffect(focused) { if (focused) onFocused(focusRequester) }
	val shape = RoundedCornerShape(10.dp)
	val episode = item.type == BaseItemKind.EPISODE
	val image = remember(item.id) {
		val still = if (episode) item.itemImages[ImageType.PRIMARY] else null
		(still ?: item.itemBackdropImages.firstOrNull() ?: item.parentBackdropImages.firstOrNull() ?: item.itemImages[ImageType.PRIMARY])
			?.getUrl(api, maxWidth = 480)
	}
	val length = formatLength(pick.minutes)
	val reason = when (pick.candidate.group) {
		FitsGroup.RESUME -> stringResource(R.string.fits_reason_resume, length)
		FitsGroup.NEXT_EPISODE -> if (pick.episodes > 1) stringResource(R.string.fits_reason_episodes, pick.episodes, length)
			else stringResource(R.string.fits_reason_next_episode, length)
		FitsGroup.SOMETHING_NEW -> {
			val base = stringResource(if (item.userData?.isFavorite == true) R.string.fits_reason_favorite else R.string.fits_reason_unwatched, length)
			item.communityRating?.let { "$base · ★ %.1f".format(it) } ?: base
		}
		FitsGroup.UNKNOWN_LENGTH -> stringResource(R.string.fits_reason_unknown)
	}
	Column(Modifier.width(240.dp)) {
		ButtonBase(
			onClick = onPlay,
			onLongClick = onDetails,
			interactionSource = interactions,
			shape = shape,
			colors = ButtonDefaults.colors(containerColor = LumaFinPalette.Raised, focusedContainerColor = LumaFinPalette.Raised),
			modifier = Modifier.focusRequester(focusRequester).fillMaxWidth().aspectRatio(16f / 9f).graphicsLayer { scaleX = scale; scaleY = scale }
				.border(3.dp, if (!focused) Color.Transparent else if (accessibility.strongFocus) Color.White else LumaFinPalette.Accent, shape),
		) {
			Box(Modifier.fillMaxSize().clip(shape)) {
				if (image != null) {
					val painter = rememberAsyncImagePainter(image)
					val state by painter.state.collectAsState()
					if (state is AsyncImagePainter.State.Success) Image(painter, contentDescription = null, contentScale = ContentScale.Crop,
						modifier = Modifier.fillMaxSize())
				}
				if (pick.candidate.group == FitsGroup.RESUME) {
					val progress = item.userData?.playedPercentage?.toFloat()?.div(100f) ?: 0f
					Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.5f))) {
						Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(LumaFinPalette.Accent))
					}
				}
			}
		}
		Spacer(Modifier.height(8.dp))
		Text(if (episode) item.seriesName ?: item.name.orEmpty() else item.name.orEmpty(), color = Color.White, fontSize = 16.sp,
			fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
		val detail = if (episode) listOfNotNull(
			item.parentIndexNumber?.let { s -> item.indexNumber?.let { e -> "S$s E$e" } },
			item.name,
		).joinToString(" · ") else item.productionYear?.toString()
		if (!detail.isNullOrBlank()) Text(detail, color = LumaFinPalette.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
		Text(reason, color = LumaFinPalette.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
		if (pick.candidate.group != FitsGroup.UNKNOWN_LENGTH) {
			Text(stringResource(R.string.fits_ends_at, formatClock(now.plusMinutes(pick.minutes.toLong()))),
				color = LumaFinPalette.SecondaryText, fontSize = 13.sp)
		}
	}
}
