package org.jellyfin.androidtv.ui.setup

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.model.ConnectionFailure
import org.jellyfin.androidtv.auth.model.User
import org.jellyfin.androidtv.auth.model.classifyConnectionFailure
import org.jellyfin.sdk.discovery.RecommendedServerIssue

/**
 * The guided first-run path (#88): find a server, choose who's watching, sign in, then make it yours.
 * It only runs on a fresh install; saved servers and accounts keep the regular startup screens.
 */
class FirstRunSetup {
	/** True from a start with no saved servers until "Make it yours" closes. */
	var guided = false

	private val _personalize = MutableStateFlow<PersonalizeRequest?>(null)
	/** The "Make it yours" screen to show over Home, if any. */
	val personalize = _personalize.asStateFlow()

	fun showPersonalize(firstRun: Boolean) {
		_personalize.value = PersonalizeRequest(firstRun = firstRun, guided = firstRun && guided)
	}

	fun closePersonalize() {
		_personalize.value = null
		guided = false
	}

	/** Step label for a startup screen, or null outside the guided path. */
	fun stepLabel(context: Context, step: Int): String? =
		if (guided) context.getString(R.string.first_run_step, step, STEP_COUNT) else null

	companion object {
		const val STEP_SERVER = 1
		const val STEP_USER = 2
		const val STEP_SIGN_IN = 3
		const val STEP_PERSONALIZE = 4
		const val STEP_COUNT = 4
	}
}

data class PersonalizeRequest(val firstRun: Boolean, val guided: Boolean)

/** The guided path is only for a fresh start: no session, no saved servers, and not adding an account. */
fun shouldStartGuidedSetup(hasSession: Boolean, storedServerCount: Int, addingAccount: Boolean) =
	!hasSession && storedServerCount == 0 && !addingAccount

/** Go straight to sign-in, with the user's name when there is one to show. */
data class DirectSignIn(val username: String?)

/**
 * "Who's watching?" is skipped when a new server shows one user or none (a server that hides its
 * users) and none are saved: sign-in opens on the Quick Connect code.
 */
fun directSignIn(storedUsers: List<User>, publicUsers: List<User>): DirectSignIn? =
	if (storedUsers.isEmpty() && publicUsers.size <= 1) DirectSignIn(publicUsers.singleOrNull()?.name) else null

/** Most telling first; an address that couldn't be reached at all says the least. */
private val failurePriority = listOf(
	ConnectionFailure.SIGN_IN,
	ConnectionFailure.PERMISSION,
	ConnectionFailure.ADDRESS,
	ConnectionFailure.SERVER,
	ConnectionFailure.RATE_LIMIT,
	ConnectionFailure.SECURE_CONNECTION,
	ConnectionFailure.UNREACHABLE,
)

/**
 * Plain-language reason a server address didn't work. Each address tried is judged on its own, then
 * the most telling reason wins. Null when the server's version is the problem, which keeps its own
 * message with the version numbers.
 */
fun serverAdditionFailure(candidates: Map<String, Collection<RecommendedServerIssue>>): ConnectionFailure? {
	val issues = candidates.values.flatten()
	if (issues.any { it is RecommendedServerIssue.UnsupportedServerVersion || it is RecommendedServerIssue.OutdatedServerVersion }) return null
	val failures = candidates.values.map(::candidateFailure)
	return failurePriority.firstOrNull { it in failures } ?: ConnectionFailure.UNREACHABLE
}

private fun candidateFailure(issues: Collection<RecommendedServerIssue>): ConnectionFailure {
	// An address that didn't answer also has no version or product name; those aren't the cause
	issues.filterIsInstance<RecommendedServerIssue.MissingSystemInfo>().firstOrNull()?.let {
		return classifyConnectionFailure(it.throwable).takeUnless { failure -> failure == ConnectionFailure.UNKNOWN }
			?: ConnectionFailure.UNREACHABLE
	}
	return when {
		issues.any { it is RecommendedServerIssue.SecureConnectionFailed } -> ConnectionFailure.SECURE_CONNECTION
		issues.any { it is RecommendedServerIssue.ServerUnreachable || it is RecommendedServerIssue.SlowResponse } -> ConnectionFailure.UNREACHABLE
		issues.any { it is RecommendedServerIssue.InvalidProductName || it == RecommendedServerIssue.MissingVersion } -> ConnectionFailure.ADDRESS
		else -> ConnectionFailure.UNREACHABLE
	}
}
