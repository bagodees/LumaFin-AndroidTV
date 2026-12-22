package org.jellyfin.androidtv.ui.setup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.HomeStyle
import org.jellyfin.androidtv.preference.constant.AppTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.ButtonBase
import org.jellyfin.androidtv.ui.base.button.ButtonDefaults
import org.jellyfin.androidtv.ui.base.dialog.DialogBase
import org.jellyfin.androidtv.ui.base.rememberAccessibilityOptions
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.compat.SettingsViewModel
import org.jellyfin.androidtv.ui.settings.compat.rememberPreference
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemBackdropImages
import org.jellyfin.androidtv.util.apiclient.parentBackdropImages
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import timber.log.Timber

/** Artwork from the viewer's own library for the Home style previews. */
data class PreviewArt(val title: String?, val hero: String?, val cards: List<String>)

private const val ART_TIMEOUT_MS = 5_000L
private const val PREVIEW_CARDS = 4

/**
 * Step 4 of the guided setup, "Make it yours": Home style with previews made from the viewer's own
 * artwork (plain previews while it loads, or when there is none), autoplay and subtitles. Everything
 * here is optional and saved to the same per-account settings the Settings screens use.
 */
@Composable
fun PersonalizeScreen(
	request: PersonalizeRequest,
	onSkip: () -> Unit,
	onFinish: () -> Unit,
) {
	val preferences = koinInject<UserPreferences>()
	val api = koinInject<ApiClient>()
	val settings = koinActivityViewModel<SettingsViewModel>()
	var homeStyle by rememberPreference(preferences, UserPreferences.homeStyle)
	var autoplay by rememberPreference(preferences, UserPreferences.mediaQueuingEnabled)
	var appTheme by rememberPreference(preferences, UserPreferences.appTheme)
	var art by remember { mutableStateOf<PreviewArt?>(null) }
	val selectedFocus = remember { FocusRequester() }
	// Down from either Home style lands on the chosen accent; the left card barely overlaps the swatches otherwise
	val accentFocus = remember { FocusRequester() }

	LaunchedEffect(Unit) {
		art = withTimeoutOrNull(ART_TIMEOUT_MS) { loadPreviewArt(api) }
	}
	DialogBase(visible = true, onDismissRequest = onSkip, scrimColor = LumaFinPalette.Background) {
		// Start on the selected Home style. This runs inside the dialog's content, once it exists, and just after
		// the dialog's own focus request (which would otherwise land on whichever button it finds first)
		LaunchedEffect(Unit) {
			withFrameNanos { }
			delay(100)
			runCatching { selectedFocus.requestFocus() }
		}
		SetupScreen(
			title = stringResource(R.string.first_run_personalize_title),
			step = if (request.guided) stringResource(R.string.first_run_step, FirstRunSetup.STEP_PERSONALIZE, FirstRunSetup.STEP_COUNT) else null,
			caption = stringResource(R.string.first_run_personalize_intro),
		) {
			Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
				for (style in HomeStyle.entries) {
					StyleChoice(
						style = style,
						art = art,
						selected = homeStyle == style,
						onClick = { homeStyle = style },
						modifier = (if (homeStyle == style) Modifier.focusRequester(selectedFocus) else Modifier)
							.focusProperties { down = accentFocus },
					)
				}
			}
			Spacer(Modifier.height(12.dp))
			// Accent color (#90): the whole app recolors as soon as one is picked
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				Text(stringResource(R.string.pref_accent_color), color = LumaFinPalette.SecondaryText, fontSize = 15.sp,
					fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 6.dp))
				for (theme in AppTheme.entries) {
					AccentSwatch(
						theme = theme,
						selected = appTheme == theme,
						onClick = {
							appTheme = theme
							LumaFinPalette.Accent = Color(theme.accent)
						},
						modifier = if (appTheme == theme) Modifier.focusRequester(accentFocus) else Modifier,
					)
				}
			}
			Spacer(Modifier.height(10.dp))
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
				SetupButton(onClick = { autoplay = !autoplay }) {
					Text(stringResource(if (autoplay) R.string.first_run_autoplay_on else R.string.first_run_autoplay_off))
				}
				SetupButton(onClick = { settings.showRoute(Routes.SETUP_SUBTITLES) }) {
					Text(stringResource(R.string.first_run_subtitles))
				}
				Spacer(Modifier.weight(1f))
				if (request.firstRun) {
					SetupButton(onClick = onSkip) { Text(stringResource(R.string.first_run_skip)) }
					SetupButton(onClick = onFinish) { Text(stringResource(R.string.first_run_finish)) }
				} else {
					SetupButton(onClick = onFinish) { Text(stringResource(R.string.first_run_close)) }
				}
			}
		}
	}
}

private suspend fun loadPreviewArt(api: ApiClient): PreviewArt? = withContext(Dispatchers.IO) {
	val resume = runCatching {
		api.itemsApi.getResumeItems(GetResumeItemsRequest(
			limit = PREVIEW_CARDS,
			includeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
			imageTypeLimit = 1,
			enableTotalRecordCount = false,
		)).content.items
	}.onFailure { Timber.w(it, "Setup preview: no resume items") }.getOrDefault(emptyList())
	val latest = runCatching {
		api.itemsApi.getItems(GetItemsRequest(
			includeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
			recursive = true,
			imageTypes = setOf(ImageType.BACKDROP),
			sortBy = setOf(ItemSortBy.DATE_CREATED),
			sortOrder = setOf(SortOrder.DESCENDING),
			enableImageTypes = setOf(ImageType.BACKDROP),
			imageTypeLimit = 1,
			limit = PREVIEW_CARDS * 2,
			enableTotalRecordCount = false,
		)).content.items
	}.onFailure { Timber.w(it, "Setup preview: no recent items") }.getOrDefault(emptyList())
	val items = (resume + latest).distinctBy { it.seriesId ?: it.id }.filter { it.backdrop(api, 1) != null }
	if (items.isEmpty()) return@withContext null
	val first = items.first()
	PreviewArt(
		title = first.seriesName ?: first.name,
		hero = first.backdrop(api, 640),
		cards = items.take(PREVIEW_CARDS).mapNotNull { it.backdrop(api, 320) },
	)
}

@Composable
private fun AccentSwatch(theme: AppTheme, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
	val interactions = remember { MutableInteractionSource() }
	val focused by interactions.collectIsFocusedAsState()
	val accessibility = rememberAccessibilityOptions()
	val name = stringResource(theme.nameRes)
	val selectedLabel = stringResource(R.string.first_run_selected)
	val ring = when {
		focused -> if (accessibility.strongFocus) Color.White else LumaFinPalette.Text
		selected -> LumaFinPalette.SecondaryText
		else -> Color.Transparent
	}
	ButtonBase(
		onClick = onClick, interactionSource = interactions, shape = CircleShape,
		colors = ButtonDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
		modifier = modifier
			.size(36.dp)
			.graphicsLayer { val s = if (focused) 1.12f else 1f; scaleX = s; scaleY = s }
			.border(3.dp, ring, CircleShape)
			.semantics { contentDescription = if (selected) "$name, $selectedLabel" else name },
	) {
		Box(Modifier.fillMaxSize().padding(5.dp).clip(CircleShape).background(Color(theme.accent)))
	}
}

private fun BaseItemDto.backdrop(api: ApiClient, maxWidth: Int): String? =
	(itemBackdropImages.firstOrNull() ?: parentBackdropImages.firstOrNull())?.getUrl(api, maxWidth = maxWidth)

@Composable
private fun StyleChoice(
	style: HomeStyle,
	art: PreviewArt?,
	selected: Boolean,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val interactions = remember { MutableInteractionSource() }
	val focused by interactions.collectIsFocusedAsState()
	val accessibility = rememberAccessibilityOptions()
	val scale by animateFloatAsState(if (focused) 1.04f else 1f)
	val shape = RoundedCornerShape(12.dp)
	val border = when {
		focused -> if (accessibility.strongFocus) Color.White else LumaFinPalette.Accent
		selected -> LumaFinPalette.SelectedText
		else -> Color.Transparent
	}
	// Sized so the accent row and the buttons fit below on a 540 dp tall screen
	Column(Modifier.width(280.dp)) {
		ButtonBase(
			onClick = onClick, interactionSource = interactions, shape = shape,
			colors = ButtonDefaults.colors(containerColor = LumaFinPalette.Surface, focusedContainerColor = LumaFinPalette.Surface,
				contentColor = Color.White, focusedContentColor = Color.White),
			modifier = modifier.fillMaxWidth().aspectRatio(16f / 9f).graphicsLayer { scaleX = scale; scaleY = scale }
				.border(3.dp, border, shape),
		) {
			Box(Modifier.fillMaxSize().padding(5.dp).clip(RoundedCornerShape(8.dp))) {
				when (style) {
					HomeStyle.SIDE_MENU -> SideMenuPreview(art)
					HomeStyle.TOP_BAR -> TopBarPreview(art)
				}
			}
		}
		Spacer(Modifier.height(10.dp))
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(style.nameRes), color = if (focused) Color.White else LumaFinPalette.SecondaryText,
				fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
			if (selected) {
				Spacer(Modifier.width(10.dp))
				Text(stringResource(R.string.first_run_selected), color = LumaFinPalette.SelectedText, fontSize = 12.sp,
					fontWeight = FontWeight.SemiBold,
					modifier = Modifier.background(LumaFinPalette.Selected, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp))
			}
		}
		Spacer(Modifier.height(4.dp))
		Text(
			stringResource(if (style == HomeStyle.TOP_BAR) R.string.home_style_top_bar_description else R.string.home_style_side_menu_description),
			color = LumaFinPalette.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
		)
	}
}

/** Side menu: a narrow menu, the focused title above the rows, a row of cards. */
@Composable
private fun SideMenuPreview(art: PreviewArt?) {
	Row(Modifier.fillMaxSize().background(LumaFinPalette.Background)) {
		Column(
			Modifier.width(28.dp).fillMaxHeight().background(LumaFinPalette.Surface).padding(vertical = 10.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(7.dp),
		) {
			repeat(5) { index -> Block(Modifier.size(12.dp, 5.dp), if (index == 0) LumaFinPalette.Accent else LumaFinPalette.Raised) }
		}
		Column(Modifier.weight(1f).fillMaxHeight()) {
			Box(Modifier.fillMaxWidth().weight(1.3f)) {
				Row(Modifier.fillMaxSize()) {
					Spacer(Modifier.weight(0.42f))
					Box(Modifier.weight(0.58f).fillMaxHeight()) {
						Artwork(art?.hero)
						Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(LumaFinPalette.Background, Color.Transparent))))
					}
				}
				InfoBlock(art?.title, Modifier.align(Alignment.CenterStart).padding(start = 10.dp).width(110.dp))
			}
			CardRow(art, Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp))
		}
	}
}

/** Top bar: a menu across the top, the focused title's artwork filling the screen, a row of cards. */
@Composable
private fun TopBarPreview(art: PreviewArt?) {
	Box(Modifier.fillMaxSize().background(LumaFinPalette.Background)) {
		Artwork(art?.hero)
		Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, LumaFinPalette.Background))))
		Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(LumaFinPalette.Background.copy(alpha = 0.85f), Color.Transparent))))
		Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
			Block(Modifier.size(24.dp, 7.dp), LumaFinPalette.Accent)
			repeat(3) { Block(Modifier.size(20.dp, 7.dp), LumaFinPalette.Raised) }
			Spacer(Modifier.weight(1f))
			Block(Modifier.size(7.dp), LumaFinPalette.Raised)
		}
		Column(Modifier.fillMaxSize()) {
			Box(Modifier.fillMaxWidth().weight(1.3f)) {
				InfoBlock(art?.title, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 4.dp).width(120.dp))
			}
			CardRow(art, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp))
		}
	}
}

@Composable
private fun InfoBlock(title: String?, modifier: Modifier) {
	Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
		if (title != null) Text(title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
			overflow = TextOverflow.Ellipsis)
		else Block(Modifier.size(70.dp, 8.dp), LumaFinPalette.Text)
		Block(Modifier.size(90.dp, 4.dp), LumaFinPalette.Muted)
		Block(Modifier.size(60.dp, 4.dp), LumaFinPalette.Muted)
		Block(Modifier.size(28.dp, 8.dp), LumaFinPalette.Accent)
	}
}

@Composable
private fun CardRow(art: PreviewArt?, modifier: Modifier) {
	Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
		repeat(PREVIEW_CARDS) { index ->
			val shape = RoundedCornerShape(3.dp)
			Box(
				Modifier.weight(1f).aspectRatio(16f / 9f).clip(shape).background(LumaFinPalette.Raised)
					.border(if (index == 0) 1.5.dp else 0.dp, if (index == 0) LumaFinPalette.Accent else Color.Transparent, shape),
			) {
				Artwork(art?.cards?.getOrNull(index))
			}
		}
	}
}

@Composable
private fun BoxScope.Artwork(url: String?) {
	if (url == null) return
	val painter = rememberAsyncImagePainter(url)
	val state by painter.state.collectAsState()
	if (state is AsyncImagePainter.State.Success) {
		Image(painter, contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
	}
}

@Composable
private fun Block(modifier: Modifier, color: Color, radius: Dp = 2.dp) {
	Box(modifier.background(color, RoundedCornerShape(radius)))
}
