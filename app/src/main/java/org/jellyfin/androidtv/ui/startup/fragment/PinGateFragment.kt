package org.jellyfin.androidtv.ui.startup.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.fragment.compose.content
import org.jellyfin.androidtv.auth.repository.AuthenticationRepository
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.auth.repository.ServerUserRepository
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.pin.PinGate
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.android.ext.android.inject

/** Asks for the PIN when the app opens straight into a PIN-protected account (#98). */
class PinGateFragment : Fragment() {
	companion object {
		const val ARG_SERVER_ID = "server_id"
		const val ARG_USER_ID = "user_id"
		const val RESULT_KEY = "pin_gate"
		const val RESULT_UNLOCKED = "unlocked"
	}

	private val serverRepository: ServerRepository by inject()
	private val serverUserRepository: ServerUserRepository by inject()
	private val authenticationRepository: AuthenticationRepository by inject()
	private val userRepository: UserRepository by inject()

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?) = content {
		val serverId = requireArguments().getString(ARG_SERVER_ID)?.toUUIDOrNull()
		val userId = requireArguments().getString(ARG_USER_ID)?.toUUIDOrNull()
		LaunchedEffect(Unit) { serverRepository.loadStoredServers() }
		val servers by serverRepository.storedServers.collectAsState()
		val server = servers.firstOrNull { it.id == serverId }
		val storedUser = server?.let(serverUserRepository::getStoredServerUsers)?.firstOrNull { it.id == userId }
		val name = storedUser?.name ?: userRepository.currentUser.value?.name.orEmpty()
		JellyfinTheme {
			PinGate(
				serverId = serverId ?: return@JellyfinTheme,
				server = server,
				userId = userId ?: return@JellyfinTheme,
				userName = name,
				imageUrl = if (server != null && storedUser != null) authenticationRepository.getUserImageUrl(server, storedUser) else null,
				onUnlocked = { finish(true) },
				onCancel = { finish(false) },
			)
		}
	}

	private fun finish(unlocked: Boolean) = setFragmentResult(RESULT_KEY, Bundle().apply { putBoolean(RESULT_UNLOCKED, unlocked) })
}
