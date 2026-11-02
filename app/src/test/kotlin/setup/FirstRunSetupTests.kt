package org.jellyfin.androidtv.setup

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.auth.model.ConnectionFailure
import org.jellyfin.androidtv.auth.model.PrivateUser
import org.jellyfin.androidtv.auth.model.PublicUser
import org.jellyfin.androidtv.ui.setup.FirstRunSetup
import org.jellyfin.androidtv.ui.setup.serverAdditionFailure
import org.jellyfin.androidtv.ui.setup.shouldStartGuidedSetup
import org.jellyfin.androidtv.ui.setup.DirectSignIn
import org.jellyfin.androidtv.ui.setup.directSignIn
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.SecureConnectionException
import org.jellyfin.sdk.api.client.exception.TimeoutException
import org.jellyfin.sdk.discovery.RecommendedServerIssue
import org.jellyfin.sdk.model.ServerVersion
import java.util.UUID

class FirstRunSetupTests : FunSpec({
	val server = UUID.randomUUID()
	fun public(name: String) = PublicUser(UUID.randomUUID(), server, name, null, null)
	fun saved(name: String) = PrivateUser(UUID.randomUUID(), server, name, "token", null, 0)

	test("the guided path only starts on a fresh install") {
		shouldStartGuidedSetup(hasSession = false, storedServerCount = 0, addingAccount = false) shouldBe true
		shouldStartGuidedSetup(hasSession = false, storedServerCount = 1, addingAccount = false) shouldBe false
		shouldStartGuidedSetup(hasSession = true, storedServerCount = 0, addingAccount = false) shouldBe false
		shouldStartGuidedSetup(hasSession = false, storedServerCount = 0, addingAccount = true) shouldBe false
	}

	test("Who's watching is skipped when a new server shows one user or none") {
		directSignIn(emptyList(), listOf(public("Sam"))) shouldBe DirectSignIn("Sam")
		// A server that hides its users goes straight to the Quick Connect code
		directSignIn(emptyList(), emptyList()) shouldBe DirectSignIn(null)
		directSignIn(emptyList(), listOf(public("Sam"), public("Alex"))) shouldBe null
		directSignIn(listOf(saved("Sam")), emptyList()) shouldBe null
	}

	test("step 4 shows its step label only when it follows the guided path") {
		val setup = FirstRunSetup()
		setup.guided = true
		setup.showPersonalize(firstRun = true)
		setup.personalize.value?.guided shouldBe true
		setup.closePersonalize()
		setup.guided shouldBe false
		setup.personalize.value shouldBe null
		setup.showPersonalize(firstRun = true)
		setup.personalize.value?.guided shouldBe false
		setup.guided = true
		setup.showPersonalize(firstRun = false)
		setup.personalize.value?.guided shouldBe false
	}

	test("a server that can't be reached is explained as unreachable") {
		serverAdditionFailure(mapOf(
			"http://tv.example:8096" to listOf(RecommendedServerIssue.ServerUnreachable(TimeoutException())),
			"https://tv.example:8920" to listOf(RecommendedServerIssue.SlowResponse(5_000)),
		)) shouldBe ConnectionFailure.UNREACHABLE
		// An address that timed out has no version or product name either; that isn't a wrong address
		val timedOut = listOf(
			RecommendedServerIssue.ServerUnreachable(TimeoutException()),
			RecommendedServerIssue.MissingVersion,
			RecommendedServerIssue.InvalidProductName(null),
		)
		serverAdditionFailure(mapOf("https://192.0.2.1" to timedOut, "http://192.0.2.1:8096" to timedOut)) shouldBe
			ConnectionFailure.UNREACHABLE
		serverAdditionFailure(mapOf(
			"http://192.0.2.1" to listOf(RecommendedServerIssue.MissingSystemInfo(TimeoutException()), RecommendedServerIssue.MissingVersion),
		)) shouldBe ConnectionFailure.UNREACHABLE
	}

	test("a wrong path or a server that isn't Jellyfin asks to check the address") {
		serverAdditionFailure(mapOf(
			"http://tv.example/wrong" to listOf(RecommendedServerIssue.MissingSystemInfo(InvalidStatusException(404))),
		)) shouldBe ConnectionFailure.ADDRESS
		serverAdditionFailure(mapOf(
			"http://tv.example" to listOf(RecommendedServerIssue.InvalidProductName("Plex")),
		)) shouldBe ConnectionFailure.ADDRESS
	}

	test("certificate problems and server versions keep their own explanations") {
		serverAdditionFailure(mapOf(
			"https://tv.example" to listOf(RecommendedServerIssue.SecureConnectionFailed(SecureConnectionException())),
			"http://tv.example" to listOf(RecommendedServerIssue.ServerUnreachable(TimeoutException())),
		)) shouldBe ConnectionFailure.SECURE_CONNECTION
		serverAdditionFailure(mapOf(
			"http://tv.example" to listOf(RecommendedServerIssue.UnsupportedServerVersion(ServerVersion(10, 7, 0))),
		)) shouldBe null
	}
})
