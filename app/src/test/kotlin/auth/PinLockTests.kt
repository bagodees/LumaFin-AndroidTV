package org.jellyfin.androidtv.auth

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.jellyfin.androidtv.auth.pin.PinCheck
import org.jellyfin.androidtv.auth.pin.PinLock
import org.jellyfin.androidtv.auth.pin.PinStore
import java.util.UUID

private class MemoryPinStore : PinStore {
	val values = mutableMapOf<String, String>()
	override fun get(key: String) = values[key]
	override fun put(key: String, value: String?) {
		if (value == null) values.remove(key) else values[key] = value
	}
}

class PinLockTests : FunSpec({
	val server = UUID.randomUUID()
	val parent = UUID.randomUUID()
	val child = UUID.randomUUID()

	fun setup(): Triple<PinLock, MemoryPinStore, LongArray> {
		val store = MemoryPinStore()
		val clock = longArrayOf(1_000_000L)
		return Triple(PinLock(store) { clock[0] }, store, clock)
	}

	test("Only 4 digits make a PIN") {
		PinLock.isValid("1234") shouldBe true
		PinLock.isValid("123") shouldBe false
		PinLock.isValid("12345") shouldBe false
		PinLock.isValid("12a4") shouldBe false
	}

	test("The PIN is stored as a salted hash, not the digits") {
		val (lock, store) = setup()
		lock.setPin(server, parent, "2468")
		store.values.values.joinToString() shouldNotContain "2468"
		val first = store.values["pin.$server:$parent"]
		lock.setPin(server, parent, "2468")
		store.values["pin.$server:$parent"] shouldNotBe first
	}

	test("Users without a PIN never get asked") {
		val (lock) = setup()
		lock.needsPin(server, child) shouldBe false
	}

	test("A PIN user is asked until they enter it, and again after someone else signs in") {
		val (_, store) = setup()
		PinLock(store).setPin(server, parent, "2468")
		// A fresh start of the app forgets who was confirmed
		val lock = PinLock(store)
		lock.needsPin(server, parent) shouldBe true
		lock.check(server, parent, "2468") shouldBe PinCheck.Correct
		lock.needsPin(server, parent) shouldBe false
		lock.markVerified(server, child)
		lock.needsPin(server, parent) shouldBe true
	}

	test("Signing in with the password counts as confirmed") {
		val (lock) = setup()
		lock.setPin(server, parent, "2468")
		lock.markVerified(server, child)
		lock.markVerified(server, parent)
		lock.needsPin(server, parent) shouldBe false
	}

	test("Wrong PINs count down, then lock for 30 seconds") {
		val (lock, _, clock) = setup()
		lock.setPin(server, parent, "2468")
		lock.check(server, parent, "0000") shouldBe PinCheck.Wrong(4)
		lock.check(server, parent, "1111") shouldBe PinCheck.Wrong(3)
		lock.check(server, parent, "2222") shouldBe PinCheck.Wrong(2)
		lock.check(server, parent, "3333") shouldBe PinCheck.Wrong(1)
		lock.check(server, parent, "4444").shouldBeInstanceOf<PinCheck.LockedOut>()
		// Even the right PIN waits out the lockout
		lock.check(server, parent, "2468").shouldBeInstanceOf<PinCheck.LockedOut>()
		clock[0] += PinLock.LOCKOUT_MILLIS
		lock.lockedUntil(server, parent) shouldBe null
		lock.check(server, parent, "2468") shouldBe PinCheck.Correct
	}

	test("The lockout survives restarting the app") {
		val (lock, store, clock) = setup()
		lock.setPin(server, parent, "2468")
		repeat(PinLock.MAX_TRIES) { lock.check(server, parent, "0000") }
		PinLock(store) { clock[0] }.check(server, parent, "2468").shouldBeInstanceOf<PinCheck.LockedOut>()
	}

	test("A right PIN resets the wrong tries") {
		val (lock) = setup()
		lock.setPin(server, parent, "2468")
		lock.check(server, parent, "0000") shouldBe PinCheck.Wrong(4)
		lock.check(server, parent, "2468") shouldBe PinCheck.Correct
		lock.check(server, parent, "0000") shouldBe PinCheck.Wrong(4)
	}

	test("PINs are per user") {
		val (lock) = setup()
		lock.setPin(server, parent, "2468")
		lock.hasPin(server, child) shouldBe false
		lock.hasPin(UUID.randomUUID(), parent) shouldBe false
	}

	test("Recovering removes the PIN and lets the user in") {
		val (_, store) = setup()
		PinLock(store).setPin(server, parent, "2468")
		val lock = PinLock(store)
		lock.recovered(server, parent)
		lock.hasPin(server, parent) shouldBe false
		lock.needsPin(server, parent) shouldBe false
	}

	test("Settings stay unlocked for a few minutes") {
		val (lock, _, clock) = setup()
		lock.settingsUnlocked() shouldBe false
		lock.unlockSettings()
		lock.settingsUnlocked() shouldBe true
		clock[0] += PinLock.SETTINGS_UNLOCK_MILLIS
		lock.settingsUnlocked() shouldBe false
	}
})
