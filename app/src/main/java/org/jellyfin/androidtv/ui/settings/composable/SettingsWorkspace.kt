package org.jellyfin.androidtv.ui.settings.composable

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.ButtonBase
import org.jellyfin.androidtv.ui.base.button.ButtonDefaults
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.settings.Routes

/** True inside the full-screen settings, where pages opened from the category list leave focus on it. */
val LocalInSettingsWorkspace = staticCompositionLocalOf { false }

/** [description] shows under the highlighted category (#124), so people can find a setting without opening each one. */
private data class SettingsCategory(val route: String, val title: Int, val icon: Int, val description: Int? = null)

private val backToHome = SettingsCategory("", R.string.settings_back_to_home, R.drawable.ic_arrow_back)

private val categories = listOf(
	SettingsCategory(Routes.HOME, R.string.home_prefs, R.drawable.ic_house, R.string.settings_category_home_description),
	SettingsCategory(Routes.CUSTOMIZATION, R.string.settings_category_appearance, R.drawable.ic_adjust, R.string.settings_category_appearance_description),
	SettingsCategory(Routes.LIBRARIES, R.string.pref_libraries, R.drawable.ic_grid, R.string.settings_category_libraries_description),
	SettingsCategory(Routes.PLAYBACK, R.string.pref_playback, R.drawable.ic_next, R.string.settings_category_playback_description),
	SettingsCategory(Routes.CUSTOMIZATION_SUBTITLES, R.string.pref_subtitles, R.drawable.ic_subtitles, R.string.settings_category_subtitles_description),
	SettingsCategory(Routes.AUTHENTICATION, R.string.settings_group_accounts, R.drawable.ic_users, R.string.settings_category_accounts_description),
	SettingsCategory(Routes.HELP, R.string.settings_group_help, R.drawable.ic_maintenance, R.string.settings_category_help_description),
	SettingsCategory(Routes.SEARCH, R.string.settings_search_title, R.drawable.ic_search, R.string.settings_category_search_description),
)

/**
 * Full-screen settings (#83): categories on the left and the chosen category's options on the right.
 * Moving through the categories shows each one; Right or OK goes into its options. Back from the
 * options returns to the categories, and Back from there closes settings. Every existing route and
 * preference store is reused unchanged.
 */
@Composable
fun SettingsWorkspace(onDismissRequest: () -> Unit, onBackToHome: () -> Unit = onDismissRequest) {
	val router = LocalRouter.current
	val categoryFocus = remember { FocusRequester() }
	val contentFocus = remember { FocusRequester() }
	val backToHomeFocus = remember { FocusRequester() }
	var selected by remember { mutableStateOf(Routes.HOME) }
	var categoriesFocused by remember { mutableStateOf(true) }
	// Set by Up/Down in the category list, so only moving through it switches the page. Focus that falls
	// back onto a category (when a page's focused option disappears) must not reopen that category.
	var movingThroughCategories by remember { mutableStateOf(false) }
	// Pages opened from the category list keep focus there; any other page change (a search result,
	// a nested link) moves focus into the options. Starts true for the page shown on opening.
	var openedFromCategory by remember { mutableStateOf(true) }
	// Where focus last was, and whether the user chose to leave the options (Left or Back). When a page
	// changes under focus, the system can drop it onto the categories; it's sent back into the options.
	var focusInContent by remember { mutableStateOf(false) }
	var leavingContent by remember { mutableStateOf(false) }
	val scope = rememberCoroutineScope()
	val currentRoute = router.backStack.lastOrNull()?.route

	fun open(route: String) {
		if (router.backStack.lastOrNull()?.route == route && router.backStack.size == 2) { openedFromCategory = false; return }
		router.backStack.clear()
		router.push(Routes.MAIN)
		router.push(route)
	}

	LaunchedEffect(currentRoute) {
		// Search results and nested pages keep their category highlighted
		categories.sortedByDescending { it.route.length }.firstOrNull {
			currentRoute == it.route || currentRoute?.startsWith("${it.route}/") == true
		}?.let { selected = it.route }
	}
	LaunchedEffect(Unit) { runCatching { categoryFocus.requestFocus() } }
	// A page opened from inside the options (a search result, a nested link) keeps focus in the options
	// Going back a page leaves focus to the page, which returns it to the row that was opened
	var previousDepth by remember { mutableStateOf(router.backStack.size) }
	LaunchedEffect(currentRoute) {
		val wentBack = router.backStack.size < previousDepth
		previousDepth = router.backStack.size
		val moveIntoOptions = !openedFromCategory && !wentBack
		openedFromCategory = false
		// Wait for the previous page to leave first; focusing it on its way out would make Back return to its first row
		if (moveIntoOptions) { withFrameNanos { }; withFrameNanos { }; runCatching { contentFocus.requestFocus() } }
	}

	// The menu needs about 480dp of height; a 1080p TV gives 540, so the padding stays tight
	Row(Modifier.fillMaxSize().background(LumaFinPalette.Background).padding(horizontal = 48.dp, vertical = 24.dp)) {
		Column(
			verticalArrangement = Arrangement.spacedBy(2.dp),
			modifier = Modifier
				.width(300.dp)
				.fillMaxHeight()
				.onFocusChanged {
					if (it.hasFocus && !categoriesFocused && focusInContent && !leavingContent) {
						scope.launch { withFrameNanos { }; runCatching { contentFocus.requestFocus() } }
					}
					// Coming back from the options always lands on the highlighted category
					if (it.hasFocus && !categoriesFocused && leavingContent) scope.launch { runCatching { categoryFocus.requestFocus() } }
					if (it.hasFocus) { focusInContent = false; leavingContent = false }
					categoriesFocused = it.hasFocus
				}
				.onPreviewKeyEvent {
					if (it.type == KeyEventType.KeyDown && (it.key == Key.DirectionUp || it.key == Key.DirectionDown)) movingThroughCategories = true
					false
				}
				.focusRestorer(categoryFocus)
				.focusGroup(),
		) {
			Text(
				stringResource(R.string.settings),
				fontSize = 28.sp,
				fontWeight = FontWeight.Bold,
				color = LumaFinPalette.Text,
				// Kept tight so every category, the divider and Back to Home fit on a 1080p screen
				modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
			)
			for (category in categories) {
				val active = selected == category.route
				CategoryItem(
					category = category,
					active = active,
					modifier = Modifier
						.then(if (active) Modifier.focusRequester(categoryFocus) else Modifier)
						.focusProperties {
							right = contentFocus
							if (category == categories.last()) down = backToHomeFocus
						}
						.onFocusChanged {
						if (it.isFocused) {
							if (movingThroughCategories) { selected = category.route; openedFromCategory = true; open(category.route) }
							movingThroughCategories = false
						}
					},
					onClick = { open(category.route); runCatching { contentFocus.requestFocus() } },
				)
			}
			// Closes settings from the menu, for remotes where Back isn't obvious
			Spacer(Modifier.weight(1f))
			// A divider sets it apart from the categories, since it leaves settings instead of opening a page
			Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(1.dp).background(LumaFinPalette.Raised))
			CategoryItem(
				category = backToHome,
				active = false,
				modifier = Modifier.focusRequester(backToHomeFocus).focusProperties { right = contentFocus },
				onClick = onBackToHome,
			)
		}
		Box(
			modifier = Modifier
				.padding(start = 32.dp)
				.weight(1f)
				.widthIn(max = 1100.dp)
				.fillMaxHeight()
				.focusRequester(contentFocus)
				.onFocusChanged { if (it.hasFocus) focusInContent = true }
				.onPreviewKeyEvent {
					if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionLeft) leavingContent = true
					false
				}
				.focusRestorer()
				.focusGroup(),
		) {
			CompositionLocalProvider(LocalInSettingsWorkspace provides true) { SettingsRouterContent() }
		}
	}

	// Inside a category's options, Back first returns to the categories (deeper pages still go back a level)
	BackHandler(enabled = !categoriesFocused && router.backStack.size <= 2) { leavingContent = true; runCatching { categoryFocus.requestFocus() } }
	BackHandler(enabled = categoriesFocused, onBack = onDismissRequest)
}

@Composable
private fun CategoryItem(category: SettingsCategory, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
	ButtonBase(
		onClick = onClick,
		shape = RoundedCornerShape(12.dp),
		colors = ButtonDefaults.colors(
			containerColor = if (active) LumaFinPalette.Raised else Color.Transparent,
			contentColor = if (active) LumaFinPalette.Accent else LumaFinPalette.SecondaryText,
		),
		// Only the highlighted category grows for its description, so the whole menu still fits a 1080p screen
		modifier = modifier.fillMaxWidth().height(if (active && category.description != null) 60.dp else 42.dp),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp),
		) {
			Icon(imageVector = ImageVector.vectorResource(category.icon), contentDescription = null, modifier = Modifier.size(22.dp))
			Column(Modifier.padding(start = 14.dp)) {
				Text(
					stringResource(category.title),
					fontSize = 17.sp,
					fontWeight = FontWeight.SemiBold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				if (active && category.description != null) Text(
					stringResource(category.description),
					fontSize = 12.sp,
					lineHeight = 15.sp,
					// Follows the button's text color, so it stays readable on the focused (cyan) background
					color = org.jellyfin.androidtv.ui.base.LocalTextStyle.current.color.copy(alpha = 0.75f),
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
		}
	}
}
