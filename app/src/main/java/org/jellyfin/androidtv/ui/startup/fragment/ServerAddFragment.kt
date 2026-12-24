package org.jellyfin.androidtv.ui.startup.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.add
import androidx.fragment.app.commit
import androidx.fragment.app.replace
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.model.ConnectedState
import org.jellyfin.androidtv.auth.model.ConnectingState
import org.jellyfin.androidtv.auth.model.UnableToConnectState
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.setup.SetupButton
import org.jellyfin.androidtv.ui.setup.FirstRunSetup
import org.jellyfin.androidtv.ui.setup.SetupProblem
import org.jellyfin.androidtv.ui.setup.SetupScreen
import org.jellyfin.androidtv.ui.setup.SetupStatus
import org.jellyfin.androidtv.ui.setup.SetupTextField
import org.jellyfin.androidtv.ui.setup.serverAdditionFailure
import org.jellyfin.androidtv.ui.startup.ServerAddViewModel
import org.jellyfin.androidtv.util.createBundle
import org.jellyfin.androidtv.util.getSummary
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/** Step 1, by address: type the server's address and connect. */
class ServerAddFragment : Fragment() {
	companion object {
		const val ARG_SERVER_ADDRESS = "server_address"
	}

	private val startupViewModel: ServerAddViewModel by viewModel()
	private val firstRunSetup: FirstRunSetup by inject()
	// An address passed in is submitted once, not again on Back from the server
	private var submittedArgument = false
	private var addressField: EditText? = null

	private val serverAddressArgument get() = arguments?.getString(ARG_SERVER_ADDRESS)?.ifBlank { null }

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
		ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent { JellyfinTheme { Screen() } }
		}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)

		startupViewModel.state.filterIsInstance<ConnectedState>().onEach { state ->
			startupViewModel.clearState()
			parentFragmentManager.commit {
				// Open server view
				replace<StartupToolbarFragment>(R.id.content_view)
				add<ServerFragment>(R.id.content_view, null, createBundle {
					putString(ServerFragment.ARG_SERVER_ID, state.id.toString())
				})
				// Back from "Who's watching?" returns to the address
				addToBackStack(null)
			}
		}.launchIn(viewLifecycleOwner.lifecycleScope)
	}

	override fun onDestroyView() {
		addressField = null
		super.onDestroyView()
	}

	@Composable
	private fun Screen() {
		val state by startupViewModel.state.collectAsState()
		var address by rememberSaveable { mutableStateOf(serverAddressArgument.orEmpty()) }
		var emptyError by rememberSaveable { mutableStateOf(false) }
		val connecting = state is ConnectingState

		fun submit() {
			emptyError = address.isBlank()
			if (!emptyError) startupViewModel.addServer(address.trim())
		}

		LaunchedEffect(Unit) {
			if (serverAddressArgument != null && !submittedArgument) {
				submittedArgument = true
				submit()
			} else addressField?.requestFocus()
		}

		SetupScreen(
			title = stringResource(R.string.lbl_enter_server_address),
			step = firstRunSetup.stepLabel(requireContext(), FirstRunSetup.STEP_SERVER),
			caption = stringResource(R.string.first_run_address_caption),
		) {
			SetupTextField(
				value = address,
				onValueChange = { address = it; emptyError = false },
				hint = stringResource(R.string.first_run_address_hint),
				uri = true,
				enabled = !connecting,
				onAction = ::submit,
				onCreated = { addressField = it },
			)
			Spacer(Modifier.height(16.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				SetupButton(onClick = ::submit, enabled = !connecting) { Text(stringResource(R.string.action_connect)) }
				SetupButton(onClick = { parentFragmentManager.popBackStack() }) { Text(stringResource(R.string.btn_cancel)) }
			}
			Spacer(Modifier.height(20.dp))
			when (val current = state) {
				is ConnectingState -> SetupStatus(getString(R.string.server_connecting, current.address), busy = true)
				is UnableToConnectState -> {
					val failure = serverAdditionFailure(current.addressCandidates)
					SetupProblem(
						title = if (failure != null) getString(failure.title)
							else current.addressCandidates.values.flatten().getSummary(requireContext()).orEmpty(),
						message = failure?.let { getString(it.message) },
						detail = getString(R.string.first_run_addresses_tried, current.addressCandidates.keys.joinToString(", ")),
					)
				}
				else -> if (emptyError) SetupProblem(title = getString(R.string.server_field_empty), message = null)
			}
		}
	}
}
