package org.jellyfin.androidtv.ui.settings.screen.authentication

import org.jellyfin.androidtv.ui.settings.composable.SettingsValue
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.auth.repository.ServerUserRepository
import org.jellyfin.androidtv.auth.store.AuthenticationPreferences
import org.jellyfin.androidtv.preference.constant.UserSelectBehavior
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.settings.composable.SettingsSwitch
import org.jellyfin.androidtv.ui.settings.composable.SettingsButton as ListButton
import org.jellyfin.androidtv.ui.settings.composable.SettingsSection as ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.compat.rememberPreference
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.compose.koinInject

@Composable
fun SettingsAuthenticationScreen(launchedFromLogin: Boolean = false) {
	val router = LocalRouter.current
	val serverRepository = koinInject<ServerRepository>()
	val serverUserRepository = koinInject<ServerUserRepository>()
	val authenticationPreferences = koinInject<AuthenticationPreferences>()
	val pinLock = koinInject<org.jellyfin.androidtv.auth.pin.PinLock>()
	val session by koinInject<org.jellyfin.androidtv.auth.repository.SessionRepository>().currentSession.collectAsState()

	LaunchedEffect(serverRepository) { serverRepository.loadStoredServers() }

	val storedServers by serverRepository.storedServers.collectAsState()

	SettingsColumn {
		if (launchedFromLogin) item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.app_name).uppercase()) },
				headingContent = { Text(stringResource(if (launchedFromLogin) R.string.pref_login else R.string.settings_group_accounts)) },
			)
		} else item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.settings).uppercase()) },
				headingContent = { Text(stringResource(if (launchedFromLogin) R.string.pref_login else R.string.settings_group_accounts)) },
			)
		}

		item {
			var autoLoginUserBehavior by rememberPreference(authenticationPreferences, AuthenticationPreferences.autoLoginUserBehavior)
			var autoLoginServerId by rememberPreference(authenticationPreferences, AuthenticationPreferences.autoLoginServerId)
			var autoLoginUserId by rememberPreference(authenticationPreferences, AuthenticationPreferences.autoLoginUserId)
			val autoLoginServer = remember(storedServers, autoLoginServerId) {
				storedServers.find { server -> server.id == autoLoginServerId.toUUIDOrNull() }
			}
			val autoLoginUser = remember(autoLoginServer, autoLoginUserId) {
				val users = autoLoginServer?.let(serverUserRepository::getStoredServerUsers)
				users?.find { user -> user.id == autoLoginUserId.toUUIDOrNull() }
			}

			ListButton(

				navigates = true,
				headingContent = { Text(stringResource(R.string.auto_sign_in)) },
				captionContent = {
					when (autoLoginUserBehavior) {
						UserSelectBehavior.DISABLED -> Text(stringResource(R.string.user_picker_disable_title))
						UserSelectBehavior.LAST_USER -> Text(stringResource(R.string.user_picker_last_user_title))
						UserSelectBehavior.SPECIFIC_USER -> Text(autoLoginUser?.name ?: stringResource(R.string.loading))
					}
				},
				onClick = { router.push(Routes.AUTHENTICATION_AUTO_SIGN_IN) },
				modifier = Modifier.focusKey(Routes.AUTHENTICATION_AUTO_SIGN_IN)
			)
		}

		// PIN lock for the signed-in user (#98); not from the sign-in screen, where nobody is signed in
		if (!launchedFromLogin && session != null) item {
			val hasPin = remember(session) { pinLock.hasPin(session!!.serverId, session!!.userId) }
			ListButton(
				navigates = true,
				headingContent = { Text(stringResource(R.string.pin_lock_title)) },
				trailingContent = { SettingsValue(stringResource(if (hasPin) R.string.pin_lock_on else R.string.pin_lock_off)) },
				onClick = { router.push(Routes.AUTHENTICATION_PIN) },
				modifier = Modifier.focusKey(Routes.AUTHENTICATION_PIN)
			)
		}

		item {
			var sortBy by rememberPreference(authenticationPreferences, AuthenticationPreferences.sortBy)
			ListButton(
				navigates = true,
				headingContent = { Text(stringResource(R.string.sort_accounts_by)) },
				trailingContent = { SettingsValue(stringResource(sortBy.nameRes)) },
				onClick = { router.push(Routes.AUTHENTICATION_SORT_BY) },
				modifier = Modifier.focusKey(Routes.AUTHENTICATION_SORT_BY)
			)
		}

		if (storedServers.isNotEmpty()) {
			item { ListSection(headingContent = { Text(stringResource(R.string.lbl_manage_servers)) }) }

			items(storedServers) { server ->
				ListButton(
					navigates = true,
					leadingContent = { Icon(painterResource(R.drawable.ic_house), contentDescription = null) },
					headingContent = { Text(server.name) },
					captionContent = { Text(server.address) },
					onClick = {
						router.push(
							route = Routes.AUTHENTICATION_SERVER,
							parameters = mapOf(
								"serverId" to server.id.toString(),
							),
						)
					},
					modifier = Modifier.focusKey("server_${server.id}")
				)
			}
		}

		// Disallow changing the "always authenticate" option from the login screen
		// because that could allow a kid to disable the function to access a parent's account
		if (!launchedFromLogin) {
			item { ListSection(headingContent = { Text(stringResource(R.string.advanced_settings)) }) }

			item {
				var alwaysAuthenticate by rememberPreference(authenticationPreferences, AuthenticationPreferences.alwaysAuthenticate)
				ListButton(
					toggleState = alwaysAuthenticate,
					headingContent = { Text(stringResource(R.string.always_authenticate)) },
					trailingContent = { SettingsSwitch(checked = alwaysAuthenticate) },
					captionContent = { Text(stringResource(R.string.always_authenticate_description)) },
					onClick = { alwaysAuthenticate = !alwaysAuthenticate },
					modifier = Modifier.focusKey("always_authenticate")
				)
			}
		}

		if (launchedFromLogin) item {
			ListButton(
				navigates = true,
				leadingContent = { Icon(painterResource(R.drawable.ic_jellyfin), contentDescription = null, modifier = Modifier.size(24.dp)) },
				headingContent = { Text(stringResource(R.string.pref_about_title)) },
				onClick = { router.push(Routes.ABOUT, mapOf("fromLogin" to "true")) },
				modifier = Modifier.focusKey(Routes.ABOUT)
			)
		}
	}
}
