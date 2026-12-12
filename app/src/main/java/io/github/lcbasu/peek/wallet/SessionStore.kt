package io.github.lcbasu.peek.wallet

import android.content.Context
import android.content.SharedPreferences
import io.github.lcbasu.peek.core.SolanaAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The signed-in wallet, whether onboarding is done, and whether the Quick Settings tile is added. */
interface SessionStore {
    val session: StateFlow<WalletSession?>
    val onboarded: StateFlow<Boolean>
    val tileAdded: StateFlow<Boolean>

    fun save(session: WalletSession)

    fun clear()

    fun setOnboarded()

    /** Kept across restarts: set from the add-tile dialog and from TileService.onTileAdded/Removed. */
    fun setTileAdded(added: Boolean)
}

/**
 * App-private SharedPreferences. The MWA auth token only lets this app re-authorize with the same
 * wallet, and Peek never signs transactions, so it needs no stronger store.
 */
class PrefsSessionStore(
    context: Context,
) : SessionStore {
    private val prefs: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val sessionState = MutableStateFlow(read())
    private val onboardedState = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDED, false))
    private val tileState = MutableStateFlow(prefs.getBoolean(KEY_TILE_ADDED, false))

    override val session: StateFlow<WalletSession?> = sessionState.asStateFlow()
    override val onboarded: StateFlow<Boolean> = onboardedState.asStateFlow()
    override val tileAdded: StateFlow<Boolean> = tileState.asStateFlow()

    override fun save(session: WalletSession) {
        prefs
            .edit()
            .putString(KEY_ADDRESS, session.address.value)
            .putString(KEY_TOKEN, session.authToken)
            .putLong(KEY_SIGNED_IN_AT, session.signedInAtMillis)
            .putBoolean(KEY_GENESIS, session.hasGenesisToken)
            .apply()
        sessionState.value = session
    }

    override fun clear() {
        prefs
            .edit()
            .remove(KEY_ADDRESS)
            .remove(KEY_TOKEN)
            .remove(KEY_SIGNED_IN_AT)
            .remove(KEY_GENESIS)
            .apply()
        sessionState.value = null
    }

    override fun setOnboarded() {
        prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
        onboardedState.value = true
    }

    override fun setTileAdded(added: Boolean) {
        prefs.edit().putBoolean(KEY_TILE_ADDED, added).apply()
        tileState.value = added
    }

    private fun read(): WalletSession? {
        val address = prefs.getString(KEY_ADDRESS, null)?.let { SolanaAddress.parseOrNull(it) } ?: return null
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        return WalletSession(
            address = address,
            authToken = token,
            signedInAtMillis = prefs.getLong(KEY_SIGNED_IN_AT, 0L),
            hasGenesisToken = prefs.getBoolean(KEY_GENESIS, false),
        )
    }

    private companion object {
        const val FILE = "peek.session"
        const val KEY_ADDRESS = "address"
        const val KEY_TOKEN = "auth_token"
        const val KEY_SIGNED_IN_AT = "signed_in_at"
        const val KEY_GENESIS = "genesis"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_TILE_ADDED = "tile_added"
    }
}

/** In-memory store for tests and previews. */
class MemorySessionStore(
    initial: WalletSession? = null,
    onboarded: Boolean = false,
) : SessionStore {
    private val sessionState = MutableStateFlow(initial)
    private val onboardedState = MutableStateFlow(onboarded)
    private val tileState = MutableStateFlow(false)
    override val session: StateFlow<WalletSession?> = sessionState.asStateFlow()
    override val onboarded: StateFlow<Boolean> = onboardedState.asStateFlow()
    override val tileAdded: StateFlow<Boolean> = tileState.asStateFlow()

    override fun save(session: WalletSession) {
        sessionState.value = session
    }

    override fun clear() {
        sessionState.value = null
    }

    override fun setOnboarded() {
        onboardedState.value = true
    }

    override fun setTileAdded(added: Boolean) {
        tileState.value = added
    }
}
