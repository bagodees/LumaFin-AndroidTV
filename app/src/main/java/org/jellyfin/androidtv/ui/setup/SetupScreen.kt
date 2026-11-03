package org.jellyfin.androidtv.ui.setup

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.CircularProgressIndicator
import org.jellyfin.androidtv.ui.base.LocalTextStyle
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.ProvideTextStyle
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.base.button.ButtonBase
import org.jellyfin.androidtv.ui.base.button.ButtonDefaults
import org.jellyfin.androidtv.ui.base.rememberAccessibilityOptions

/** Error text on the setup screens: readable on the navy background without shouting. */
internal val SetupError = Color(0xFFFF9C9C)

/**
 * The shared frame of the setup screens: LumaFin logo, optional step label, title and caption,
 * then the screen's own content in a centered column. [topEnd] holds Help and Settings on step 1.
 */
@Composable
fun SetupScreen(
	title: String,
	modifier: Modifier = Modifier,
	step: String? = null,
	caption: String? = null,
	topEnd: (@Composable RowScope.() -> Unit)? = null,
	bottomEnd: (@Composable () -> Unit)? = null,
	content: @Composable ColumnScope.() -> Unit,
) {
	Box(modifier.fillMaxSize().background(LumaFinPalette.Background)) {
		if (topEnd != null) Row(
			modifier = Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 48.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			content = topEnd,
		)
		if (bottomEnd != null) Box(Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 24.dp)) { bottomEnd() }
		Column(
			modifier = Modifier.fillMaxSize().padding(top = 32.dp, bottom = 24.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Image(painterResource(R.drawable.app_logo), contentDescription = null, modifier = Modifier.height(40.dp))
			Spacer(Modifier.height(20.dp))
			if (step != null) {
				Text(step, color = LumaFinPalette.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
				Spacer(Modifier.height(4.dp))
			}
			Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
			if (caption != null) {
				Spacer(Modifier.height(6.dp))
				Text(caption, color = LumaFinPalette.SecondaryText, fontSize = 15.sp, textAlign = TextAlign.Center,
					modifier = Modifier.widthIn(max = 640.dp))
			}
			Spacer(Modifier.height(22.dp))
			Column(
				modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f),
				horizontalAlignment = Alignment.CenterHorizontally,
				content = content,
			)
		}
	}
}

/**
 * The setup screens' button: white, larger, semi-bold text on a lighter navy, so labels read from the
 * couch; navy text on cyan when focused.
 */
@Composable
fun SetupButton(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	content: @Composable RowScope.() -> Unit,
) {
	Button(
		onClick = onClick,
		modifier = modifier,
		enabled = enabled,
		colors = ButtonDefaults.colors(
			containerColor = SetupButtonColor,
			contentColor = Color.White,
			disabledContainerColor = SetupButtonColor.copy(alpha = 0.5f),
			disabledContentColor = LumaFinPalette.SecondaryText,
		),
		contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
	) {
		ProvideTextStyle(LocalTextStyle.current.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)) {
			content()
		}
	}
}

private val SetupButtonColor = Color(0xFF26395E)

/** A focusable row card: a round badge, a name and a detail line, and an optional trailing status. */
@Composable
fun SetupCard(
	name: String,
	detail: String?,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	onLongClick: (() -> Unit)? = null,
	badge: String = name.trim().take(1).uppercase(),
	trailing: (@Composable RowScope.() -> Unit)? = null,
) {
	val interactions = remember { MutableInteractionSource() }
	val focused by interactions.collectIsFocusedAsState()
	val accessibility = rememberAccessibilityOptions()
	val scale by animateFloatAsState(if (focused) 1.02f else 1f)
	val shape = RoundedCornerShape(12.dp)
	ButtonBase(
		onClick = onClick, onLongClick = onLongClick, interactionSource = interactions, shape = shape,
		colors = ButtonDefaults.colors(containerColor = LumaFinPalette.Surface, focusedContainerColor = LumaFinPalette.FocusedRow,
			contentColor = Color.White, focusedContentColor = Color.White),
		modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
			.border(2.dp, if (!focused) Color.Transparent else if (accessibility.strongFocus) Color.White else LumaFinPalette.Accent, shape),
	) {
		Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			Box(Modifier.size(40.dp).background(LumaFinPalette.Raised, CircleShape), contentAlignment = Alignment.Center) {
				Text(badge, color = LumaFinPalette.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
			}
			Spacer(Modifier.width(14.dp))
			Column(Modifier.weight(1f)) {
				Text(name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
				if (detail != null) Text(detail, color = LumaFinPalette.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
			if (trailing != null) {
				Spacer(Modifier.width(12.dp))
				trailing()
			}
		}
	}
}

/** A quiet status line: a spinner while something is happening, or just the text. */
@Composable
fun SetupStatus(text: String, busy: Boolean, modifier: Modifier = Modifier, color: Color = LumaFinPalette.SecondaryText) {
	Row(modifier, verticalAlignment = Alignment.CenterVertically) {
		if (busy) {
			CircularProgressIndicator(modifier = Modifier.size(18.dp), color = LumaFinPalette.Accent)
			Spacer(Modifier.width(10.dp))
		}
		Text(text, color = color, fontSize = 15.sp)
	}
}

/** A problem explained in plain words: a title, what to try, and optional small print. */
@Composable
fun SetupProblem(title: String, message: String?, modifier: Modifier = Modifier, detail: String? = null) {
	Column(
		modifier.fillMaxWidth().background(LumaFinPalette.Surface, RoundedCornerShape(12.dp))
			.border(1.dp, SetupError.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(4.dp),
	) {
		Text(title, color = SetupError, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
		if (message != null) Text(message, color = LumaFinPalette.SecondaryText, fontSize = 14.sp)
		if (detail != null) Text(detail, color = LumaFinPalette.Muted, fontSize = 12.sp)
	}
}

/**
 * A text box for addresses, names and passwords. It is the platform EditText, which opens the
 * keyboard reliably on every TV (Compose text fields don't on some, including Fire TV).
 */
@Composable
fun SetupTextField(
	value: String,
	onValueChange: (String) -> Unit,
	hint: String,
	modifier: Modifier = Modifier,
	password: Boolean = false,
	uri: Boolean = false,
	enabled: Boolean = true,
	imeAction: Int = EditorInfo.IME_ACTION_DONE,
	onAction: () -> Unit = {},
	onCreated: (EditText) -> Unit = {},
) {
	AndroidView(
		modifier = modifier.fillMaxWidth(),
		factory = { context ->
			EditText(context).apply {
				setBackgroundResource(R.drawable.setup_input_back)
				setTextColor(LumaFinPalette.Text.toArgb())
				setHintTextColor(LumaFinPalette.Muted.toArgb())
				textSize = 18f
				setPadding(36, 24, 36, 24)
				isSingleLine = true
				this.hint = hint
				inputType = when {
					password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
					uri -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
					else -> InputType.TYPE_CLASS_TEXT
				}
				// Password boxes default to a monospace font; keep the app's font
				typeface = android.graphics.Typeface.DEFAULT
				imeOptions = imeAction
				setText(value)
				doAfterTextChanged { onValueChange(it?.toString().orEmpty()) }
				setOnEditorActionListener { _, actionId, event ->
					val done = actionId == imeAction || (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
					if (done) onAction()
					done
				}
				onCreated(this)
			}
		},
		update = { view ->
			view.isEnabled = enabled
			view.isFocusable = enabled
			if (view.text.toString() != value) view.setText(value)
		},
	)
}
