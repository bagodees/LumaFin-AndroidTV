package org.jellyfin.androidtv.ui.setup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.base.dialog.DialogBase
import org.koin.compose.koinInject

private data class TourCard(val icon: Int, val title: Int, val text: Int)

private val tourCards = listOf(
	TourCard(R.drawable.ic_house_edit, R.string.first_run_tour_home_title, R.string.first_run_tour_home_text),
	TourCard(R.drawable.ic_settings, R.string.first_run_tour_settings_title, R.string.first_run_tour_settings_text),
	TourCard(R.drawable.ic_check, R.string.first_run_tour_menu_title, R.string.first_run_tour_menu_text),
)

/** A short tour of Home after the guided setup: three cards, closed any time with Back or Close. */
@Composable
fun HomeTour(onDone: () -> Unit) {
	val preferences = koinInject<UserPreferences>()
	var index by remember { mutableIntStateOf(0) }
	val nextFocus = remember { FocusRequester() }
	val card = tourCards[index]
	val last = index == tourCards.lastIndex

	LaunchedEffect(index) {
		// The last card explains holding OK, so the one-time hint on Home isn't needed as well
		if (last) preferences[UserPreferences.cardMenuHintSeen] = true
		withFrameNanos { }
		runCatching { nextFocus.requestFocus() }
	}

	DialogBase(visible = true, onDismissRequest = onDone) {
		Column(
			modifier = Modifier.width(560.dp).background(LumaFinPalette.Surface, RoundedCornerShape(16.dp)).padding(32.dp),
		) {
			Text(stringResource(R.string.first_run_tour_progress, index + 1, tourCards.size),
				color = LumaFinPalette.Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
			Spacer(Modifier.height(14.dp))
			Row(verticalAlignment = Alignment.CenterVertically) {
				Image(painterResource(card.icon), contentDescription = null, colorFilter = ColorFilter.tint(LumaFinPalette.Cyan),
					modifier = Modifier.size(32.dp))
				Spacer(Modifier.width(14.dp))
				Text(stringResource(card.title), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
			}
			Spacer(Modifier.height(12.dp))
			Text(stringResource(card.text), color = LumaFinPalette.SecondaryText, fontSize = 17.sp)
			Spacer(Modifier.height(28.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				Button(onClick = { if (last) onDone() else index++ }, modifier = Modifier.focusRequester(nextFocus)) {
					Text(stringResource(if (last) R.string.first_run_tour_done else R.string.first_run_tour_next))
				}
				if (!last) Button(onClick = onDone) { Text(stringResource(R.string.first_run_close)) }
			}
		}
	}
}
