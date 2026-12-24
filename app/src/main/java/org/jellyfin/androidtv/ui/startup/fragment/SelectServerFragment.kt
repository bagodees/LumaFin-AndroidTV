package org.jellyfin.androidtv.ui.startup.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.app.add
import androidx.fragment.app.commit
import androidx.fragment.app.replace
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.model.ConnectedState
import org.jellyfin.androidtv.auth.model.ConnectingState
import org.jellyfin.androidtv.auth.model.Server
import org.jellyfin.androidtv.auth.model.ServerAdditionState
import org.jellyfin.androidtv.auth.model.UnableToConnectState
import org.jellyfin.androidtv.data.repository.NotificationsRepository
import org.jellyfin.androidtv.ui.base.CircularProgressIndicator
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.LumaFinPalette
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.setup.SetupButton
import org.jellyfin.androidtv.ui.setup.FirstRunSetup
import org.jellyfin.androidtv.ui.setup.SetupCard
import org.jellyfin.androidtv.ui.setup.SetupError
import org.jellyfin.androidtv.ui.setup.SetupScreen
import org.jellyfin.androidtv.ui.setup.SetupStatus
import org.jellyfin.androidtv.ui.setup.serverAdditionFailure
import org.jellyfin.androidtv.ui.shared.toolbar.StartupToolbarActions
import org.jellyfin.androidtv.ui.startup.StartupViewModel
import org.jellyfin.androidtv.util.AppVersionLabel
import org.jellyfin.androidtv.util.createBundle
import org.jellyfin.androidtv.util.getSummary
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import org.koin.compose.koinInject

/** Step 1 of the setup: servers saved on this TV and found on the network, or enter an address. */
class SelectServerFragment : Fragment() {
	private val startupViewModel: StartupViewModel by activityViewModel()
	private val firstRunSetup: FirstRunSetup by inject()
	private val toolbar = StartupToolbarHider(this)
	// Connection state of servers found on the network, while connecting or after it failed
	private val discoveryStates = mutableStateMapOf<java.util.UUID, ServerAdditionState>()

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
		ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent { JellyfinTheme { Screen() } }
		}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		toolbar.hide()
	}

	override fun onDestroyView() {
		toolbar.restore()
		super.onDestroyView()
	}

	override fun onResume() {
		super.onResume()

		startupViewModel.reloadStoredServers()
		startupViewModel.loadDiscoveryServers()
	}

	@Composable
	private fun Screen() {
		val stored by startupViewModel.storedServers.collectAsState()
		val discovered by startupViewModel.discoveredServers.collectAsState()
		val discovering by startupViewModel.discovering.collectAsState()
		val notifications by koinInject<NotificationsRepository>().notifications.collectAsState()
		val firstFocus = remember { FocusRequester() }
		LaunchedEffect(Unit) {
			withFrameNanos { }
			runCatching { firstFocus.requestFocus() }
		}

		SetupScreen(
			title = stringResource(R.string.first_run_find_title),
			step = firstRunSetup.stepLabel(requireContext(), FirstRunSetup.STEP_SERVER),
			caption = stringResource(R.string.first_run_find_caption),
			topEnd = { StartupToolbarActions(openHelp = ::openHelp) },
			bottomEnd = {
				Text(AppVersionLabel.format(BuildConfig.VERSION_NAME, BuildConfig.BUILD_TYPE, BuildConfig.NEXT_VERSION),
					color = LumaFinPalette.Muted, fontSize = 13.sp)
			},
		) {
			LazyColumn(
				modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
				verticalArrangement = Arrangement.spacedBy(10.dp),
				contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp),
			) {
				for (notification in notifications.filter { it.public }) item {
					Text(notification.message, color = LumaFinPalette.SecondaryText, fontSize = 14.sp,
						modifier = Modifier.fillMaxWidth().background(LumaFinPalette.Surface, RoundedCornerShape(12.dp)).padding(12.dp))
				}
				if (stored.isNotEmpty()) {
					item { SectionHeading(stringResource(R.string.saved_servers)) }
					items(stored, key = { "saved-${it.id}" }) { server ->
						SetupCard(
							name = server.name,
							detail = server.address,
							onClick = { openServer(server) },
							onLongClick = { confirmRemove(server) },
							modifier = if (server == stored.first()) Modifier.focusRequester(firstFocus) else Modifier,
						)
					}
				}
				item {
					Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
						SectionHeading(stringResource(R.string.first_run_on_network), Modifier.weight(1f))
						if (discovering) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LumaFinPalette.Accent)
					}
				}
				if (discovered.isEmpty()) item {
					SetupStatus(stringResource(if (discovering) R.string.first_run_searching else R.string.first_run_none_found), busy = false)
				}
				items(discovered, key = { "found-${it.id}" }) { server ->
					val state = discoveryStates[server.id]
					SetupCard(
						name = server.name,
						detail = listOfNotNull(server.address, server.version).joinToString(" · "),
						onClick = { connectDiscovered(server) },
						modifier = if (stored.isEmpty() && server == discovered.first()) Modifier.focusRequester(firstFocus) else Modifier,
						trailing = when (state) {
							is ConnectingState -> ({ CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LumaFinPalette.Accent) })
							is UnableToConnectState -> ({
								Text(stringResource(R.string.first_run_connect_failed), color = SetupError, fontSize = 13.sp)
							})
							else -> null
						},
					)
				}
			}
			Spacer(Modifier.height(16.dp))
			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				val enterModifier = if (stored.isEmpty() && discovered.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier
				SetupButton(onClick = ::openAddress, modifier = enterModifier) { Text(stringResource(R.string.connect_manually_by_address)) }
				SetupButton(onClick = { startupViewModel.loadDiscoveryServers() }, enabled = !discovering) {
					Text(stringResource(R.string.first_run_search_again))
				}
			}
		}
	}

	@Composable
	private fun SectionHeading(text: String, modifier: Modifier = Modifier) {
		Text(text.uppercase(), color = LumaFinPalette.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold,
			modifier = modifier.padding(top = 6.dp))
	}

	private fun openServer(server: Server) = requireActivity().supportFragmentManager.commit {
		replace<StartupToolbarFragment>(R.id.content_view)
		add<ServerFragment>(R.id.content_view, null, createBundle {
			putString(ServerFragment.ARG_SERVER_ID, server.id.toString())
		})
		addToBackStack(null)
	}

	private fun connectDiscovered(server: Server) {
		if (discoveryStates[server.id] is ConnectingState) return
		startupViewModel.addServer(server.address).onEach { state ->
			if (state is ConnectedState) {
				discoveryStates.remove(server.id)
				parentFragmentManager.commit {
					replace<StartupToolbarFragment>(R.id.content_view)
					add<ServerFragment>(R.id.content_view, null, createBundle {
						putString(ServerFragment.ARG_SERVER_ID, state.id.toString())
					})
					// Back from "Who's watching?" returns to this list
					addToBackStack(null)
				}
				return@onEach
			}
			discoveryStates[server.id] = state
			// Explain the failure in plain words, with a next step
			if (state is UnableToConnectState) {
				val failure = serverAdditionFailure(state.addressCandidates)
				if (failure != null) {
					showConnectionRecovery(failure, onRetry = { connectDiscovered(server) })
				} else {
					AlertDialog.Builder(requireContext())
						.setMessage(state.addressCandidates.values.flatten().getSummary(requireContext()))
						.setPositiveButton(android.R.string.ok, null)
						.show()
				}
			}
		}.launchIn(viewLifecycleOwner.lifecycleScope)
	}

	private fun confirmRemove(server: Server) {
		AlertDialog.Builder(requireContext())
			.setTitle(server.name)
			.setItems(arrayOf(getString(R.string.lbl_remove))) { _, _ -> startupViewModel.deleteServer(server.id) }
			.show()
	}

	private fun openAddress() = parentFragmentManager.commit {
		addToBackStack(null)
		replace<ServerAddFragment>(R.id.content_view)
	}

	private fun openHelp() = parentFragmentManager.commit {
		addToBackStack(null)
		replace<ConnectHelpAlertFragment>(R.id.content_view)
	}
}
