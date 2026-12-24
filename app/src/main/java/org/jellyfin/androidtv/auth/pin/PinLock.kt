package org.jellyfin.androidtv.auth.pin

import android.content.Context
import androidx.core.content.edit
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Where the PIN hashes and lockout times are kept: only on this TV, never backed up (#98). */
interface PinStore {
	fun get(key: String): String?
	fun put(key: String, value: String?)
}

/** A preferences file that the backup rules leave out, because they only list the files to include. */
class SharedPreferencesPinStore(context: Context) : PinStore {
	private val preferences = context.getSharedPreferences("lumafin_pin_lock", Context.MODE_PRIVATE)
	override fun get(key: String): String? = preferences.getString(key, null)
	override fun put(key: String, value: String?) = preferences.edit {
		if (value == null) remove(key) else putString(key, value)
	}
}

sealed interface PinCheck {
	data object Correct : PinCheck
	data class Wrong(val triesLeft: Int) : PinCheck
	data class LockedOut(val untilMillis: Long) : PinCheck
}

/**
 * An optional 4-digit PIN per user on this TV (#98). It's a family lock, not account security: the server
 * password or Quick Connect still opens the account, and clearing the app's data removes every PIN.
 */
class PinLock(
	private val store: PinStore,
	private val now: () -> Long = System::currentTimeMillis,
) {
	companion object {
		const val LENGTH = 4
		const val MAX_TRIES = 5
		const val LOCKOUT_MILLIS = 30_000L
		/** How long a PIN entered for Settings → Sign-in lasts while moving around those screens. */
		const val SETTINGS_UNLOCK_MILLIS = 5 * 60_000L
		private const val ITERATIONS = 20_000

		fun isValid(pin: String) = pin.length == LENGTH && pin.all { it in '0'..'9' }
	}

	/** The user this TV last confirmed with a PIN or a password, until another user signs in. */
	@Volatile private var verifiedUser: String? = null
	@Volatile private var settingsUnlockedUntil = 0L

	private fun key(serverId: UUID, userId: UUID) = "$serverId:$userId"

	fun hasPin(serverId: UUID, userId: UUID) = store.get("pin.${key(serverId, userId)}") != null

	/** True when signing in as this user has to ask for the PIN first. */
	fun needsPin(serverId: UUID, userId: UUID) = hasPin(serverId, userId) && verifiedUser != key(serverId, userId)

	fun markVerified(serverId: UUID, userId: UUID) {
		verifiedUser = key(serverId, userId)
	}

	fun setPin(serverId: UUID, userId: UUID, pin: String) {
		require(isValid(pin))
		val salt = ByteArray(16).also(SecureRandom()::nextBytes)
		store.put("pin.${key(serverId, userId)}", "${salt.hex()}:${hash(pin, salt).hex()}")
		clearTries(serverId, userId)
		markVerified(serverId, userId)
	}

	fun removePin(serverId: UUID, userId: UUID) {
		store.put("pin.${key(serverId, userId)}", null)
		clearTries(serverId, userId)
	}

	fun lockedUntil(serverId: UUID, userId: UUID): Long? =
		store.get("locked.${key(serverId, userId)}")?.toLongOrNull()?.takeIf { it > now() }

	fun check(serverId: UUID, userId: UUID, pin: String): PinCheck {
		lockedUntil(serverId, userId)?.let { return PinCheck.LockedOut(it) }
		val stored = store.get("pin.${key(serverId, userId)}") ?: return PinCheck.Correct
		val (salt, expected) = stored.split(':').let { it[0].unhex() to it[1].unhex() }
		if (isValid(pin) && java.security.MessageDigest.isEqual(hash(pin, salt), expected)) {
			clearTries(serverId, userId)
			markVerified(serverId, userId)
			return PinCheck.Correct
		}
		val tries = (store.get("tries.${key(serverId, userId)}")?.toIntOrNull() ?: 0) + 1
		if (tries >= MAX_TRIES) {
			val until = now() + LOCKOUT_MILLIS
			store.put("tries.${key(serverId, userId)}", null)
			store.put("locked.${key(serverId, userId)}", until.toString())
			return PinCheck.LockedOut(until)
		}
		store.put("tries.${key(serverId, userId)}", tries.toString())
		return PinCheck.Wrong(MAX_TRIES - tries)
	}

	/** The user proved who they are another way (server password or Quick Connect), so their PIN is cleared. */
	fun recovered(serverId: UUID, userId: UUID) {
		removePin(serverId, userId)
		markVerified(serverId, userId)
	}

	fun settingsUnlocked() = settingsUnlockedUntil > now()
	fun unlockSettings() {
		settingsUnlockedUntil = now() + SETTINGS_UNLOCK_MILLIS
	}

	private fun clearTries(serverId: UUID, userId: UUID) {
		store.put("tries.${key(serverId, userId)}", null)
		store.put("locked.${key(serverId, userId)}", null)
	}

	private fun hash(pin: String, salt: ByteArray): ByteArray = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
		.generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)).encoded

	private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
	private fun String.unhex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
