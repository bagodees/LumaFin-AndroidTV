package org.jellyfin.androidtv.ui.startup.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.model.ApiClientErrorLoginState
import org.jellyfin.androidtv.auth.model.AuthenticatedState
import org.jellyfin.androidtv.auth.model.AuthenticatingState
import org.jellyfin.androidtv.auth.model.ConnectedQuickConnectState
import org.jellyfin.androidtv.auth.model.ConnectionFailure
import org.jellyfin.androidtv.auth.model.LoginState
import org.jellyfin.androidtv.auth.model.PendingQuickConnectState
import org.jellyfin.androidtv.auth.model.QuickConnectState
import org.jellyfin.androidtv.auth.model.RequireSignInState
import org.jellyfin.androidtv.auth.model.ServerUnavailableState
import org.jellyfin.androidtv.auth.model.ServerVersionNotSupported
import org.jellyfin.androidtv.auth.model.UnavailableQuickConnectState
import org.jellyfin.androidtv.auth.model.classifyConnectionFailure
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.setup.SetupButton
import org.jellyfin.androidtv.ui.setup.FirstRunSetup
import org.jellyfin.androidtv.ui.setup.SetupProblem
import org.jellyfin.androidtv.ui.setup.SetupScreen
import org.jellyfin.androidtv.ui.setup.SetupStatus
import org.jellyfin.androidtv.ui.setup.SetupTextField
import org.jellyfin.androidtv.ui.startup.UserLoginViewModel
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.activityViewModel

/** Step 3: sign in with a Quick Connect code, or with a name and password. */
class UserLoginFragment : Fragment() {
	companion object {
		const val ARG_USERNAME = "user_name"
		const val ARG_SERVER_ID = "server_id"
		const val ARG_SKIP_QUICKCONNECT = "skip_quickconnect"
	}

	private enum class Method { QUICK_CONNECT, PASSWORD }

	private val userLoginViewModel: UserLoginViewModel by activityViewModel()
	private val firstRunSetup: FirstRunSetup by inject()

	private val usernameArgument get() = arguments?.getString(ARG_USERNAME)?.ifBlank { null }
	private val serverIdArgument get() = arguments?.getString(ARG_SERVER_ID)?.ifBlank { null }
	private val skipQuickConnect get() = arguments?.getBoolean(ARG_SKIP_QUICKCONNECT) ?: false

	private val method = MutableStateFlow(Method.QUICK_CONNECT)
	private var passwordField: EditText? = null
	private var usernameField: EditText? = null

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		userLoginViewModel.forcedUsername = usernameArgument
		userLoginViewModel.setServer(serverIdArgument?.toUUIDOrNull())
		if (skipQuickConnect) method.value = Method.PASSWORD
	}

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
		ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent { JellyfinTheme { Screen() } }
		}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)

		userLoginViewModel.clearLoginState()

		viewLifecycleOwner.lifecycleScope.launch {
			viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
				// Quick Connect runs only while it is the chosen method
				launch {
					method.collectLatest { current ->
						if (current == Method.QUICK_CONNECT) userLoginViewModel.initiateQuickconnect()
						else userLoginViewModel.stopQuickConnect()
					}
				}

				// A server with Quick Connect turned off signs in with a password
				userLoginViewModel.quickConnectState.onEach { state ->
					if (state == UnavailableQuickConnectState) method.value = Method.PASSWORD
				}.launchIn(this)

				// Connection problems get the shared recovery dialog with a next step
				userLoginViewModel.loginState.onEach { state ->
					if (state is ServerUnavailableState || state is ApiClientErrorLoginState) {
						val failure = if (state is ApiClientErrorLoginState) classifyConnectionFailure(state.error)
							else ConnectionFailure.UNREACHABLE
						showConnectionRecovery(failure, onRetry = ::retry,
							onReviewSignIn = { method.value = Method.PASSWORD },
							onSwitchServer = { userLoginViewModel.clearLoginState() })
					}
				}.launchIn(this)
			}
		}
	}

	override fun onDestroyView() {
		userLoginViewModel.clearLoginState()
		passwordField = null
		usernameField = null
		super.onDestroyView()
	}

	private fun retry() {
		userLoginViewModel.clearLoginState()
		if (method.value == Method.QUICK_CONNECT) viewLifecycleOwner.lifecycleScope.launch { userLoginViewModel.initiateQuickconnect() }
	}

	private fun cancel() {
		if (parentFragmentManager.backStackEntryCount > 0) parentFragmentManager.popBackStack()
		else requireActivity().finish()
	}

	@Composable
	private fun Screen() {
		val server by userLoginViewModel.server.collectAsState()
		val current by method.collectAsState()
		val quickConnect by userLoginViewModel.quickConnectState.collectAsState()
		val loginState by userLoginViewModel.loginState.collectAsState()
		val forcedUsername = userLoginViewModel.forcedUsername
		val serverName = server?.name ?: "Jellyfin"
		val switchFocus = remember { FocusRequester() }

		SetupScreen(
			title = stringResource(R.string.first_run_sign_in_title),
			step = firstRunSetup.stepLabel(requireContext(), FirstRunSetup.STEP_SIGN_IN),
			caption = if (forcedUsername != null) stringResource(R.string.first_run_sign_in_as, forcedUsername, serverName)
				else stringResource(R.string.first_run_sign_in_to, serverName),
		) {
			if (current == Method.QUICK_CONNECT) {
				QuickConnectCode(quickConnect)
				LaunchedEffect(Unit) {
					withFrameNanos { }
					runCatching { switchFocus.requestFocus() }
				}
			} else {
				PasswordForm(forcedUsername, loginState)
			}

			Spacer(Modifier.height(18.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				if (current == Method.QUICK_CONNECT) {
					SetupButton(onClick = { method.value = Method.PASSWORD }, modifier = Modifier.focusRequester(switchFocus)) {
						Text(stringResource(R.string.first_run_use_password))
					}
				} else if (quickConnect != UnavailableQuickConnectState) {
					SetupButton(onClick = {
						userLoginViewModel.clearLoginState()
						method.value = Method.QUICK_CONNECT
					}) { Text(stringResource(R.string.action_use_quickconnect)) }
				}
				SetupButton(onClick = ::cancel) { Text(stringResource(R.string.btn_cancel)) }
			}
			Spacer(Modifier.height(16.dp))
			LoginStatus(loginState)
		}
	}

	@Composable
	private fun QuickConnectCode(state: QuickConnectState) {
		Column(
			modifier = Modifier.fillMaxWidth().background(LumaFinPalette.Surface, RoundedCornerShape(16.dp)).padding(24.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Text(stringResource(R.string.first_run_qc_code_label), color = LumaFinPalette.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
			Spacer(Modifier.height(6.dp))
			if (state is PendingQuickConnectState) {
				Text(state.code.chunked(3).joinToString(" "), color = LumaFinPalette.Accent, fontSize = 52.sp, fontWeight = FontWeight.Bold)
			} else {
				SetupStatus(stringResource(if (state == ConnectedQuickConnectState) R.string.login_authenticating else R.string.first_run_qc_loading),
					busy = true, modifier = Modifier.padding(vertical = 18.dp))
			}
			Spacer(Modifier.height(10.dp))
			Text(stringResource(R.string.first_run_qc_help), color = LumaFinPalette.SecondaryText, fontSize = 15.sp, textAlign = TextAlign.Center)
			if (state is PendingQuickConnectState) {
				Spacer(Modifier.height(10.dp))
				SetupStatus(stringResource(R.string.first_run_qc_waiting), busy = true)
			}
		}
	}

	@Composable
	private fun PasswordForm(forcedUsername: String?, loginState: LoginState?) {
		var username by rememberSaveable { mutableStateOf(forcedUsername.orEmpty()) }
		var password by rememberSaveable { mutableStateOf("") }
		var emptyName by rememberSaveable { mutableStateOf(false) }
		val busy = loginState == AuthenticatingState

		fun submit() {
			emptyName = username.isBlank()
			if (!emptyName) userLoginViewModel.login(username.trim(), password)
		}

		LaunchedEffect(Unit) {
			withFrameNanos { }
			(if (forcedUsername == null) usernameField else passwordField)?.requestFocus()
		}

		Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
			if (forcedUsername == null) SetupTextField(
				value = username,
				onValueChange = { username = it; emptyName = false },
				hint = stringResource(R.string.first_run_username_hint),
				enabled = !busy,
				imeAction = EditorInfo.IME_ACTION_NEXT,
				onAction = { passwordField?.requestFocus() },
				onCreated = { usernameField = it },
			)
			SetupTextField(
				value = password,
				onValueChange = { password = it },
				hint = stringResource(R.string.first_run_password_hint),
				password = true,
				enabled = !busy,
				onAction = ::submit,
				onCreated = { passwordField = it },
			)
			SetupButton(onClick = ::submit, enabled = !busy) { Text(stringResource(R.string.first_run_sign_in_action)) }
			if (emptyName) SetupProblem(title = stringResource(R.string.login_username_field_empty), message = null)
		}
	}

	@Composable
	private fun LoginStatus(state: LoginState?) {
		when (state) {
			AuthenticatingState -> SetupStatus(stringResource(R.string.login_authenticating), busy = true)
			RequireSignInState -> SetupProblem(title = stringResource(R.string.login_invalid_credentials), message = null)
			is ServerVersionNotSupported -> SetupProblem(
				title = stringResource(R.string.server_issue_outdated_version, state.server.version.orEmpty(),
					ServerRepository.recommendedServerVersion.toString()),
				message = null,
			)
			ServerUnavailableState, is ApiClientErrorLoginState -> {
				val failure = if (state is ApiClientErrorLoginState) classifyConnectionFailure(state.error) else ConnectionFailure.UNREACHABLE
				SetupProblem(title = stringResource(failure.title), message = stringResource(failure.message))
			}
			// The activity responds to the new session
			AuthenticatedState, null -> Unit
		}
	}
}
