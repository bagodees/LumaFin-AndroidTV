package org.jellyfin.androidtv.ui.base

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

@Composable
fun JellyfinTheme(
	// Built here rather than read from the local, so a new accent color (#90) applies right away
	colorScheme: ColorScheme = colorScheme(),
	shapes: Shapes = JellyfinTheme.shapes,
	typography: Typography = JellyfinTheme.typography,
	content: @Composable () -> Unit
) {
	val accessibility = rememberAccessibilityOptions()
	CompositionLocalProvider(
		LocalColorScheme provides if (accessibility.highContrast) colorScheme.highContrast() else colorScheme,
		LocalAccessibility provides accessibility,
		LocalShapes provides shapes,
		LocalTypography provides typography,
		LocalTextStyle provides LocalTextStyle.current.merge(typography.default),
		// Disable overscroll
		LocalOverscrollFactory provides null,
	) {
		content()
	}
}

object JellyfinTheme {
	val colorScheme: ColorScheme
		@Composable @ReadOnlyComposable get() = LocalColorScheme.current

	val typography: Typography
		@Composable @ReadOnlyComposable get() = LocalTypography.current

	val shapes: Shapes
		@Composable @ReadOnlyComposable get() = LocalShapes.current
}
