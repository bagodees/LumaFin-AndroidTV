package org.jellyfin.androidtv.ui.settings.screen.authentication

import android.widget.Toast
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.pin.PinCheck
import org.jellyfin.androidtv.auth.pin.PinLock
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.pin.PinGate
import org.jellyfin.androidtv.ui.pin.PinPadScreen
import org.jellyfin.androidtv.ui.settings.composable.SettingsButton
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.ui.settings.composable.SettingsSection
import org.koin.compose.koinInject

/**
 * Settings → Sign-in asks for the signed-in user's PIN when they have one (#98), so whoever has the remote
 * can't change who signs in or remove the PIN. Once entered it lasts a few minutes while moving between these screens.
 */
@Composable
fun SignInSettingsLock(content: @Composable () -> Unit) {
	val sessions = koinInject<SessionRepository>()
	val servers = koinInject<ServerRepository>()
	val pinLock = koinInject<PinLock>()
	val router = LocalRouter.current
	val session by sessions.currentSession.collectAsState()
	val current = session
	var unlocked by remember { mutableStateOf(false) }
	if (current == null || unlocked || !pinLock.hasPin(current.serverId, current.userId) || pinLock.settingsUnlocked()) {
		// Right after the PIN, the pad that had focus is gone: hand focus to this page, not the menu beside it
		val pageFocus = remember { FocusRequester() }
		Box(Modifier.focusRequester(pageFocus).focusGroup()) { content() }
		if (unlocked) LaunchedEffect(Unit) {
			withFrameNanos { }
			runCatching { pageFocus.requestFocus() }
		}
		return
	}
	PinGate(
		serverId = current.serverId,
		server = servers.currentServer.collectAsState().value,
		userId = current.userId,
		userName = koinInject<UserRepository>().currentUser.collectAsState().value?.name.orEmpty(),
		imageUrl = null,
		title = stringResource(R.string.pin_enter_settings),
		compact = true,
		onUnlocked = {
			pinLock.unlockSettings()
			unlocked = true
		},
		onCancel = { router.back() },
	)
}

private enum class PinStep { NONE, NEW, CONFIRM }

@Composable
fun SettingsAuthenticationPinScreen() {
	val sessions = koinInject<SessionRepository>()
	val pinLock = koinInject<PinLock>()
	val userRepository = koinInject<UserRepository>()
	val context = LocalContext.current
	val session = sessions.currentSession.collectAsState().value ?: return
	val name = userRepository.currentUser.collectAsState().value?.name.orEmpty()
	var hasPin by remember { mutableStateOf(pinLock.hasPin(session.serverId, session.userId)) }
	var step by remember { mutableStateOf(PinStep.NONE) }
	var firstPin by remember { mutableStateOf("") }
	var mismatch by remember { mutableStateOf(false) }
	// Back from the pad (saved or cancelled), focus returns to Set/Change PIN rather than the menu beside it
	val setFocus = remember { FocusRequester() }
	var returning by remember { mutableStateOf(false) }
	LaunchedEffect(step) {
		if (step != PinStep.NONE) returning = true
		else if (returning) {
			withFrameNanos { }
			runCatching { setFocus.requestFocus() }
			returning = false
		}
	}

	when (step) {
		PinStep.NEW -> PinPadScreen(
			title = stringResource(R.string.pin_new),
			userName = null,
			imageUrl = null,
			message = if (mismatch) stringResource(R.string.pin_mismatch) else null,
			onCheck = { PinCheck.Correct },
			onDone = { pin ->
				firstPin = pin
				mismatch = false
				step = PinStep.CONFIRM
			},
			onCancel = { step = PinStep.NONE },
		)

		PinStep.CONFIRM -> PinPadScreen(
			title = stringResource(R.string.pin_confirm),
			userName = null,
			imageUrl = null,
			onCheck = { PinCheck.Correct },
			onDone = { pin ->
				if (pin == firstPin) {
					pinLock.setPin(session.serverId, session.userId, pin)
					pinLock.unlockSettings()
					hasPin = true
					step = PinStep.NONE
					Toast.makeText(context, R.string.pin_saved, Toast.LENGTH_SHORT).show()
				} else {
					mismatch = true
					step = PinStep.NEW
				}
				firstPin = ""
			},
			onCancel = { firstPin = ""; step = PinStep.NONE },
		)

		PinStep.NONE -> SettingsColumn {
			item {
				SettingsSection(
					overlineContent = { Text(stringResource(R.string.settings_group_accounts).uppercase()) },
					headingContent = { Text(stringResource(R.string.pin_lock_title)) },
					captionContent = { Text(stringResource(R.string.pin_lock_description, name)) },
				)
			}
			item {
				SettingsButton(
					headingContent = { Text(stringResource(if (hasPin) R.string.pin_change else R.string.pin_set)) },
					onClick = { mismatch = false; step = PinStep.NEW },
					modifier = Modifier.focusKey("pin_set", setFocus),
				)
			}
			if (hasPin) item {
				SettingsButton(
					headingContent = { Text(stringResource(R.string.pin_remove)) },
					onClick = {
						pinLock.removePin(session.serverId, session.userId)
						hasPin = false
						// This button goes away with the PIN; keep focus on the page
						runCatching { setFocus.requestFocus() }
						Toast.makeText(context, R.string.pin_removed, Toast.LENGTH_SHORT).show()
					},
					modifier = Modifier.focusKey("pin_remove"),
				)
			}
			item {
				Text(stringResource(R.string.pin_lock_note), fontSize = 14.sp, color = LumaFinPalette.Muted,
					modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
			}
		}
	}
}
