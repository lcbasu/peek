package io.github.lcbasu.peek.ui.main

import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.testing.FakeChain
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.MainDispatcherRule
import io.github.lcbasu.peek.wallet.MemorySessionStore
import io.github.lcbasu.peek.wallet.SignInResult
import io.github.lcbasu.peek.wallet.WalletSession
import io.github.lcbasu.peek.wallet.WalletSignIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val sessions = MemorySessionStore()
    private val chain = FakeChain()
    private val vm by lazy { AppViewModel(sessions, chain) }
    private val session = WalletSession(Fixtures.WALLET, "auth", 0)

    private fun wallet(result: SignInResult) = WalletSignIn { result }

    @Test
    fun `starts on welcome, not onboarded, signed out`() {
        val state = vm.state.value
        assertFalse(state.onboarded)
        assertEquals(OnboardingStep.WELCOME, state.step)
        assertNull(state.session)
    }

    @Test
    fun `successful sign-in saves the session and moves to setup`() =
        runTest {
            vm.signIn(wallet(SignInResult.Success(session)))
            assertEquals(Fixtures.WALLET, vm.state.value.session?.address)
            assertEquals(OnboardingStep.SETUP, vm.state.value.step)
            assertEquals(SignInState.Idle, vm.state.value.signIn)
        }

    @Test
    fun `holding a Genesis Token adds the badge`() =
        runTest {
            chain.genesis = listOf(Fixtures.KITE)
            vm.signIn(wallet(SignInResult.Success(session)))
            assertTrue(vm.state.value.session!!.hasGenesisToken)
        }

    @Test
    fun `a failed Genesis lookup never blocks sign-in`() =
        runTest {
            chain.failWith = ApiError.Timeout
            vm.signIn(wallet(SignInResult.Success(session)))
            assertEquals(Fixtures.WALLET, vm.state.value.session?.address)
            assertFalse(vm.state.value.session!!.hasGenesisToken)
        }

    @Test
    fun `declined sign-in stays on welcome with the declined message`() =
        runTest {
            vm.signIn(wallet(SignInResult.Declined))
            assertEquals(SignInState.Declined, vm.state.value.signIn)
            assertEquals(OnboardingStep.WELCOME, vm.state.value.step)
            assertNull(vm.state.value.session)
        }

    @Test
    fun `no wallet and failures are explicit`() =
        runTest {
            vm.signIn(wallet(SignInResult.NoWallet))
            assertEquals(SignInState.NoWallet, vm.state.value.signIn)
            vm.signIn(wallet(SignInResult.Failed("Timed out")))
            assertEquals(SignInState.Failed("Timed out"), vm.state.value.signIn)
        }

    @Test
    fun `continue without a wallet goes to setup and finishing marks onboarded`() =
        runTest {
            vm.signIn(wallet(SignInResult.Declined))
            vm.continueWithoutWallet()
            assertEquals(OnboardingStep.SETUP, vm.state.value.step)
            assertEquals(SignInState.Idle, vm.state.value.signIn)
            vm.finishSetup()
            assertTrue(vm.state.value.onboarded)
        }

    @Test
    fun `sign out clears the session`() =
        runTest {
            vm.signIn(wallet(SignInResult.Success(session)))
            vm.signOut()
            assertNull(vm.state.value.session)
        }

    @Test
    fun `tile added is remembered`() {
        vm.tileAdded()
        assertTrue(vm.state.value.tileAdded)
        assertTrue(sessions.tileAdded.value)
    }

    @Test
    fun `tile added survives a restart and follows removal`() {
        sessions.setTileAdded(true)
        // A new ViewModel over the same store, as after the process is killed and relaunched.
        assertTrue(AppViewModel(sessions, chain).state.value.tileAdded)
        sessions.setTileAdded(false)
        assertFalse(AppViewModel(sessions, chain).state.value.tileAdded)
    }
}
