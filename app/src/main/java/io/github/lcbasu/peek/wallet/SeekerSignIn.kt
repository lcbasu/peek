package io.github.lcbasu.peek.wallet

import androidx.activity.ComponentActivity
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerConnectException.Code
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerSignInResult
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.net.Clock
import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/**
 * Sign In With Solana through Seeker Connect, the Solana Mobile template's wallet layer over Mobile
 * Wallet Adapter: on a Seeker it opens the certified wallet directly, elsewhere any MWA wallet.
 * This is the only call Peek makes to a wallet: no signTransactions, no signAndSendTransactions,
 * anywhere in the app. (A wallet without SIWS is asked by Seeker Connect to sign the same SIWS
 * text as a message; it is checked the same way.)
 *
 * A new client per attempt: every sign-in is fresh consent, and Peek's [SessionStore], not
 * Seeker Connect's cache, remembers who is signed in.
 */
class SeekerSignIn(
    private val host: ComponentActivity,
    private val clock: Clock,
    private val connect: SeekerConnect<ComponentActivity> = newConnect(host),
    private val random: Random = SecureRandom().asKotlinRandom(),
) : WalletSignIn {
    override suspend fun signIn(): SignInResult {
        val request = SignInMessage.newRequest(clock.nowMillis(), random)
        val signedIn =
            try {
                connect.signIn(host, payload(request))
            } catch (e: SeekerConnectException) {
                return classifyFailure(e.code)
            }
        return accept(signedIn, connect.authorization.value?.authToken, request, clock.nowMillis())
    }

    companion object {
        private const val WRONG_KEY =
            "Your wallet returned an account Peek can't read. Try again or use another wallet."
        private const val WRONG_MESSAGE = "Your wallet signed a different message. Try again or use another wallet."
        private const val WALLET_ERROR =
            "Your wallet hit a problem before it finished. Try again, or use another wallet."
        private const val NOT_CONNECTED = "Your wallet didn't connect. Open it, then try again."

        /** The chain Peek reads from; Seeker Connect's CAIP-2 name for Solana mainnet. */
        const val CHAIN = "solana:mainnet"

        val CONFIG =
            SeekerConnectConfig(
                identity = DappIdentity(SignInMessage.APP_NAME, SignInMessage.URI, SignInMessage.ICON),
                chain = CHAIN,
            )

        fun newConnect(host: ComponentActivity): SeekerConnect<ComponentActivity> =
            SeekerConnect(CONFIG, MwaSeekerLink(host.applicationContext))

        /** Every SIWS field set, so the wallet shows the full request; the wallet fills in the address. */
        fun payload(request: SignInRequest): SeekerSignInPayload =
            SeekerSignInPayload(
                domain = SignInMessage.DOMAIN,
                statement = SignInMessage.STATEMENT,
                uri = SignInMessage.URI,
                version = SignInMessage.VERSION,
                chainId = SignInMessage.CHAIN_ID,
                nonce = request.nonce,
                issuedAt = request.issuedAt,
            )

        /**
         * The wallet's answer is trusted only if its key is a Solana address, the address it reports
         * is that key, and the signed text is our SIWS message for that address and this nonce.
         */
        fun accept(
            signedIn: SeekerSignInResult,
            authToken: String?,
            request: SignInRequest,
            nowMillis: Long,
        ): SignInResult {
            val address =
                runCatching { SolanaAddress.fromBytes(signedIn.publicKey) }.getOrNull()
                    ?.takeIf { it.value == signedIn.address }
                    ?: return SignInResult.Failed(WRONG_KEY)
            if (!SignInMessage.isForUs(signedIn.signedMessage, address, request)) {
                return SignInResult.Failed(WRONG_MESSAGE)
            }
            if (authToken.isNullOrBlank()) return SignInResult.Failed(WALLET_ERROR)
            return SignInResult.Success(WalletSession(address, authToken, nowMillis))
        }

        /**
         * A wallet "no" and a dismissed wallet screen are both a decline, not an error. Anything else
         * gets plain copy: the library's own messages are for developers, not for the person.
         */
        fun classifyFailure(code: Code): SignInResult =
            when (code) {
                Code.NO_WALLET_FOUND -> SignInResult.NoWallet
                Code.AUTHORIZATION_DECLINED, Code.REQUEST_DECLINED, Code.CANCELLED -> SignInResult.Declined
                Code.ASSOCIATION_FAILED -> SignInResult.Failed(NOT_CONNECTED)
                Code.SESSION_CLOSED, Code.WALLET_ERROR -> SignInResult.Failed(WALLET_ERROR)
            }
    }
}
