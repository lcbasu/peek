package io.github.lcbasu.peek.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lcbasu.peek.data.solana.ChainReader
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.wallet.SessionStore
import io.github.lcbasu.peek.wallet.SignInResult
import io.github.lcbasu.peek.wallet.WalletSession
import io.github.lcbasu.peek.wallet.WalletSignIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Onboarding steps before Home: mock 9 (welcome) and 11 (setup). */
enum class OnboardingStep { WELCOME, SETUP }

/** The sign-in attempt, as the welcome screen shows it (mock 24 for declined). */
sealed interface SignInState {
    data object Idle : SignInState

    data object Working : SignInState

    data object Declined : SignInState

    data object NoWallet : SignInState

    data class Failed(
        val message: String,
    ) : SignInState
}

/** Where the app is: onboarding or the tabs, and who is signed in. */
data class AppState(
    val onboarded: Boolean,
    val step: OnboardingStep,
    val session: WalletSession?,
    val signIn: SignInState,
    val tileAdded: Boolean,
)

/** Owns sign-in, onboarding and the session; every tab reads the session from here. */
class AppViewModel(
    private val sessions: SessionStore,
    private val chain: ChainReader,
) : ViewModel() {
    private val step = MutableStateFlow(OnboardingStep.WELCOME)
    private val signIn = MutableStateFlow<SignInState>(SignInState.Idle)

    val state: StateFlow<AppState> =
        combine(
            sessions.onboarded,
            step,
            sessions.session,
            signIn,
            sessions.tileAdded,
        ) { onboarded, current, session, attempt, tile ->
            AppState(onboarded, current, session, attempt, tile)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            AppState(
                sessions.onboarded.value,
                OnboardingStep.WELCOME,
                sessions.session.value,
                SignInState.Idle,
                sessions.tileAdded.value,
            ),
        )

    /** Runs one wallet sign-in. Success moves on to setup and starts the read-only Genesis check. */
    fun signIn(wallet: WalletSignIn) {
        if (signIn.value == SignInState.Working) return
        signIn.value = SignInState.Working
        viewModelScope.launch {
            when (val result = wallet.signIn()) {
                is SignInResult.Success -> {
                    sessions.save(result.session)
                    signIn.value = SignInState.Idle
                    step.value = OnboardingStep.SETUP
                    checkGenesis(result.session)
                }
                SignInResult.Declined -> signIn.value = SignInState.Declined
                SignInResult.NoWallet -> signIn.value = SignInState.NoWallet
                is SignInResult.Failed -> signIn.value = SignInState.Failed(result.message)
            }
        }
    }

    /** "Skip for now" and "Continue without": Peek works signed out; holdings stay hidden. */
    fun continueWithoutWallet() {
        signIn.value = SignInState.Idle
        step.value = OnboardingStep.SETUP
    }

    fun dismissSignInMessage() {
        signIn.value = SignInState.Idle
    }

    fun finishSetup() = sessions.setOnboarded()

    fun signOut() = sessions.clear()

    fun tileAdded() = sessions.setTileAdded(true)

    /** A failed Genesis lookup only means no badge; it never blocks sign-in. */
    private suspend fun checkGenesis(session: WalletSession) {
        val mints =
            try {
                chain.genesisTokenMints(session.address)
            } catch (ignored: ApiException) {
                return
            }
        if (mints.isNotEmpty() && sessions.session.value?.address == session.address) {
            sessions.save(session.copy(hasGenesisToken = true))
        }
    }
}
