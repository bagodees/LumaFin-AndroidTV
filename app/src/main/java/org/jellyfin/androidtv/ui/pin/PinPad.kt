package org.jellyfin.androidtv.ui.pin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.model.Server
import org.jellyfin.androidtv.auth.pin.PinCheck
import org.jellyfin.androidtv.auth.pin.PinLock
import org.jellyfin.androidtv.auth.pin.PinRecovery
import org.jellyfin.androidtv.auth.pin.QuickConnectCheck
import org.jellyfin.androidtv.auth.pin.RecoveryResult
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.ProfilePicture
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.koin.compose.koinInject
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Asks for [userName]'s PIN before going on (#98), with "Forgot PIN?" once [server]'s address is known.
 * Fills its parent with the app background, so it can sit over a picker or stand alone.
 */
@Composable
fun PinGate(
	serverId: UUID,
	server: Server?,
	userId: UUID,
	userName: String,
	imageUrl: String?,
	onUnlocked: () -> Unit,
	onCancel: () -> Unit,
	title: String = stringResource(R.string.pin_enter_title, userName),
	// In the narrow Settings panel: no profile picture, so the pad fits
	compact: Boolean = false,
) {
	val pinLock = koinInject<PinLock>()
	var recovering by remember { mutableStateOf(false) }
	if (recovering && server != null) PinRecoveryScreen(server, userId, userName, onRecovered = onUnlocked, onBack = { recovering = false })
	else PinPadScreen(
		title = title,
		userName = userName.takeUnless { compact },
		imageUrl = imageUrl,
		lockedUntil = { pinLock.lockedUntil(serverId, userId) },
		onCheck = { pin -> pinLock.check(serverId, userId, pin) },
		onDone = { onUnlocked() },
		onCancel = onCancel,
		onForgot = if (server != null) ({ recovering = true }) else null,
		// In Settings the pad shows beside the menu; moving through the menu mustn't pull focus into it
		autoFocus = !compact,
	)
}

/** The number pad itself; [onCheck] runs off the main thread. Also used to choose a new PIN. */
@Composable
fun PinPadScreen(
	title: String,
	userName: String?,
	imageUrl: String?,
	onCheck: (String) -> PinCheck,
	onDone: (String) -> Unit,
	onCancel: () -> Unit,
	lockedUntil: () -> Long? = { null },
	onForgot: (() -> Unit)? = null,
	message: String? = null,
	autoFocus: Boolean = true,
) {
	var entered by remember { mutableStateOf("") }
	var checking by remember { mutableStateOf(false) }
	var wrongTriesLeft by remember { mutableStateOf<Int?>(null) }
	var lockedUntilMillis by remember { mutableStateOf(lockedUntil()) }
	var secondsLeft by remember { mutableStateOf(0) }
	val shake = remember { Animatable(0f) }
	val scope = rememberCoroutineScope()
	val firstDigit = remember { FocusRequester() }
	val locked = lockedUntilMillis != null && secondsLeft > 0

	LaunchedEffect(lockedUntilMillis) {
		val until = lockedUntilMillis ?: return@LaunchedEffect
		while (true) {
			secondsLeft = ((until - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
			if (secondsLeft == 0) break
			delay(250)
		}
		lockedUntilMillis = null
		wrongTriesLeft = null
	}
	LaunchedEffect(Unit) { if (autoFocus) firstDigit.requestFocus() }
	var padFocused by remember { mutableStateOf(false) }
	// Beside the Settings menu, Back only cancels while the pad itself has focus
	BackHandler(enabled = autoFocus || padFocused, onBack = onCancel)

	fun type(digit: Char) {
		if (checking || locked || entered.length >= PinLock.LENGTH) return
		entered += digit
		if (entered.length < PinLock.LENGTH) return
		val pin = entered
		checking = true
		scope.launch {
			when (val result = withContext(Dispatchers.Default) { onCheck(pin) }) {
				PinCheck.Correct -> onDone(pin)
				is PinCheck.Wrong -> {
					wrongTriesLeft = result.triesLeft
					shake.animateTo(0f, keyframes { durationMillis = 360; -18f at 60; 18f at 140; -12f at 220; 8f at 300 })
					entered = ""
				}
				is PinCheck.LockedOut -> {
					wrongTriesLeft = null
					lockedUntilMillis = result.untilMillis
					entered = ""
				}
			}
			checking = false
		}
	}

	Column(
		modifier = Modifier
			.fillMaxSize()
			.background(LumaFinPalette.Background)
			.onFocusChanged { padFocused = it.hasFocus }
			.focusGroup()
			.onPreviewKeyEvent { event ->
				if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
				val digit = digitFor(event.key) ?: return@onPreviewKeyEvent false
				type(digit)
				true
			},
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		if (userName != null) {
			ProfilePicture(url = imageUrl, initial = userName.take(1).uppercase(), modifier = Modifier.size(64.dp).clip(CircleShape))
			Spacer(Modifier.height(12.dp))
		}
		Text(title, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = LumaFinPalette.Text, textAlign = TextAlign.Center)
		Spacer(Modifier.height(18.dp))
		val dotsDescription = stringResource(R.string.pin_digit_entered, entered.length)
		Row(
			horizontalArrangement = Arrangement.spacedBy(16.dp),
			modifier = Modifier
				.offset { IntOffset(shake.value.dp.roundToPx(), 0) }
				.semantics { contentDescription = dotsDescription },
		) {
			repeat(PinLock.LENGTH) { index ->
				val filled = index < entered.length
				Box(
					Modifier
						.size(16.dp)
						.clip(CircleShape)
						.background(if (filled) LumaFinPalette.Accent else LumaFinPalette.Raised)
						.border(2.dp, if (filled) LumaFinPalette.Accent else LumaFinPalette.Muted, CircleShape)
				)
			}
		}
		Box(Modifier.height(36.dp).padding(top = 10.dp), contentAlignment = Alignment.Center) {
			val status = when {
				locked -> stringResource(R.string.pin_locked, secondsLeft)
				wrongTriesLeft != null -> pluralStringResource(R.plurals.pin_wrong, wrongTriesLeft!!, wrongTriesLeft!!)
				else -> message
			}
			if (status != null) Text(status, fontSize = 15.sp, color = LumaFinPalette.SecondaryText,
				modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
		}
		Spacer(Modifier.height(6.dp))
		val rows = listOf("123", "456", "789")
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			rows.forEach { row ->
				Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
					row.forEach { digit ->
						PadButton(digit.toString(), enabled = !locked,
							modifier = if (digit == '1') Modifier.focusRequester(firstDigit) else Modifier) { type(digit) }
					}
				}
			}
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				PadButton(stringResource(R.string.pin_delete), small = true) { if (!checking) entered = entered.dropLast(1) }
				PadButton("0", enabled = !locked) { type('0') }
				PadButton(stringResource(android.R.string.cancel), small = true, onClick = onCancel)
			}
		}
		if (onForgot != null) {
			Spacer(Modifier.height(18.dp))
			Button(onClick = onForgot) { Text(stringResource(R.string.pin_forgot)) }
		}
	}
}

@Composable
private fun PadButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, small: Boolean = false, onClick: () -> Unit) {
	Button(
		onClick = onClick,
		enabled = enabled,
		modifier = modifier.width(96.dp).height(56.dp),
		shape = RoundedCornerShape(14.dp),
	) {
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Text(label, fontSize = if (small) 15.sp else 24.sp, fontWeight = FontWeight.SemiBold)
		}
	}
}

private fun digitFor(key: Key): Char? = when (key) {
	Key.Zero, Key.NumPad0 -> '0'
	Key.One, Key.NumPad1 -> '1'
	Key.Two, Key.NumPad2 -> '2'
	Key.Three, Key.NumPad3 -> '3'
	Key.Four, Key.NumPad4 -> '4'
	Key.Five, Key.NumPad5 -> '5'
	Key.Six, Key.NumPad6 -> '6'
	Key.Seven, Key.NumPad7 -> '7'
	Key.Eight, Key.NumPad8 -> '8'
	Key.Nine, Key.NumPad9 -> '9'
	else -> null
}

/** "Forgot PIN?": the server password, or Quick Connect for accounts without one. */
@Composable
private fun PinRecoveryScreen(server: Server, userId: UUID, userName: String, onRecovered: () -> Unit, onBack: () -> Unit) {
	val recovery = koinInject<PinRecovery>()
	val scope = rememberCoroutineScope()
	var password by remember { mutableStateOf("") }
	var busy by remember { mutableStateOf(false) }
	var error by remember { mutableStateOf<Int?>(null) }
	var quickConnect by remember { mutableStateOf<QuickConnectCheck?>(null) }
	var quickConnectOff by remember { mutableStateOf(false) }
	val passwordFocus = remember { FocusRequester() }
	val cancelFocus = remember { FocusRequester() }
	val focusManager = LocalFocusManager.current
	BackHandler(onBack = onBack)
	LaunchedEffect(Unit) { passwordFocus.requestFocus() }

	fun handle(result: RecoveryResult) {
		when (result) {
			RecoveryResult.RECOVERED -> onRecovered()
			RecoveryResult.WRONG_PASSWORD -> error = R.string.pin_recovery_wrong
			RecoveryResult.OTHER_USER -> error = R.string.pin_recovery_other_user
			RecoveryResult.UNAVAILABLE -> error = R.string.pin_recovery_unavailable
		}
	}

	fun submit() {
		if (busy || password.isEmpty()) return
		busy = true
		error = null
		scope.launch {
			handle(recovery.withPassword(server, userId, userName, password))
			busy = false
		}
	}

	val check = quickConnect
	LaunchedEffect(check) {
		if (check == null) return@LaunchedEffect
		// The Quick Connect button goes away; don't let focus fall back into the password box and its keyboard
		cancelFocus.requestFocus()
		while (true) {
			delay(5_000)
			val result = recovery.pollQuickConnect(server, userId, check) ?: continue
			quickConnect = null
			handle(result)
			break
		}
	}

	Column(
		modifier = Modifier.fillMaxSize().background(LumaFinPalette.Background).padding(horizontal = 24.dp).focusGroup(),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		Text(stringResource(R.string.pin_recovery_title), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = LumaFinPalette.Text)
		Spacer(Modifier.height(10.dp))
		Text(stringResource(R.string.pin_recovery_message, userName), fontSize = 16.sp, color = LumaFinPalette.SecondaryText,
			textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 560.dp))
		Spacer(Modifier.height(20.dp))
		val interaction = remember { MutableInteractionSource() }
		val focused by interaction.collectIsFocusedAsState()
		val placeholder = stringResource(R.string.pin_recovery_password)
		BasicTextField(
			value = password,
			onValueChange = { password = it; error = null },
			singleLine = true,
			enabled = !busy,
			interactionSource = interaction,
			visualTransformation = PasswordVisualTransformation(),
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
			keyboardActions = KeyboardActions { submit() },
			textStyle = TextStyle(color = LumaFinPalette.Text, fontSize = 18.sp),
			cursorBrush = SolidColor(LumaFinPalette.Accent),
			modifier = Modifier
				.widthIn(max = 420.dp)
				.fillMaxWidth()
				.focusRequester(passwordFocus)
				.semantics { contentDescription = placeholder }
				.onPreviewKeyEvent { event ->
					if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
					when (event.key) {
						Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
						Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
						else -> false
					}
				},
			decorationBox = { inner ->
				Box(
					Modifier
						.border(2.dp, if (focused) LumaFinPalette.Accent else LumaFinPalette.Muted, RoundedCornerShape(12.dp))
						.padding(14.dp)
				) {
					if (password.isEmpty()) Text(placeholder, color = LumaFinPalette.Muted, fontSize = 18.sp)
					inner()
				}
			},
		)
		Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
			val status = when {
				busy -> stringResource(R.string.pin_recovery_checking)
				error != null -> stringResource(error!!)
				else -> null
			}
			if (status != null) Text(status, fontSize = 15.sp, color = LumaFinPalette.SecondaryText,
				modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
		}
		Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
			Button(onClick = ::submit, enabled = !busy && password.isNotEmpty()) { Text(stringResource(R.string.pin_recovery_continue)) }
			Button(onClick = onBack, enabled = !busy, modifier = Modifier.focusRequester(cancelFocus)) {
				Text(stringResource(android.R.string.cancel))
			}
		}
		Spacer(Modifier.height(28.dp))
		when {
			check != null -> {
				Text(stringResource(R.string.pin_recovery_quick_connect_code, userName), fontSize = 15.sp,
					color = LumaFinPalette.SecondaryText, textAlign = TextAlign.Center)
				Spacer(Modifier.height(8.dp))
				Text(check.code, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = LumaFinPalette.Accent)
			}
			quickConnectOff -> Text(stringResource(R.string.pin_recovery_quick_connect_off), fontSize = 15.sp,
				color = LumaFinPalette.SecondaryText)
			else -> Button(onClick = {
				scope.launch {
					val started = recovery.startQuickConnect(server)
					if (started == null) quickConnectOff = true else quickConnect = started
				}
			}, enabled = !busy) { Text(stringResource(R.string.pin_recovery_quick_connect)) }
		}
		Spacer(Modifier.height(24.dp))
		Text(stringResource(R.string.pin_recovery_note), fontSize = 13.sp, color = LumaFinPalette.Muted)
	}
}
