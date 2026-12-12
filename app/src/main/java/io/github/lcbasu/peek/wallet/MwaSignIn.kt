package io.github.lcbasu.peek.wallet

import android.net.Uri
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import com.solana.mobilewalletadapter.clientlib.ConnectionIdentity
import com.solana.mobilewalletadapter.clientlib.MobileWalletAdapter
import com.solana.mobilewalletadapter.clientlib.Solana
import com.solana.mobilewalletadapter.clientlib.TransactionResult
import com.solana.mobilewalletadapter.clientlib.protocol.JsonRpc20Client
import com.solana.mobilewalletadapter.clientlib.protocol.MobileWalletAdapterClient.AuthorizationResult.SignInResult as MwaSignInResult
import com.solana.mobilewalletadapter.common.ProtocolContract
import com.solana.mobilewalletadapter.common.signin.SignInWithSolana
import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.net.Clock
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException

/**
 * Mobile Wallet Adapter authorize + Sign In With Solana, mainnet. This is the only call Peek makes
 * to a wallet: no signTransactions, no signAndSendTransactions, anywhere in the app.
 */
class MwaSignIn(
    private val sender: ActivityResultSender,
    private val clock: Clock,
    private val adapter: MobileWalletAdapter = newAdapter(),
) : WalletSignIn {
    override suspend fun signIn(): SignInResult {
        val payload = SignInWithSolana.Payload(SignInMessage.DOMAIN, SignInMessage.STATEMENT)
        return when (val result = adapter.signIn(sender, payload)) {
            is TransactionResult.Success -> success(result.payload, result.authResult.authToken)
            is TransactionResult.NoWalletFound -> SignInResult.NoWallet
            is TransactionResult.Failure -> classifyFailure(result.e, result.message)
        }
    }

    private fun success(
        signIn: MwaSignInResult,
        authToken: String,
    ): SignInResult {
        val address =
            runCatching { SolanaAddress.fromBytes(signIn.publicKey) }.getOrNull()
                ?: return SignInResult.Failed(WRONG_KEY)
        if (!SignInMessage.isForUs(signIn.signedMessage, address)) return SignInResult.Failed(WRONG_MESSAGE)
        return SignInResult.Success(WalletSession(address, authToken, clock.nowMillis()))
    }

    companion object {
        private const val WRONG_KEY =
            "Your wallet returned an account Peek can't read. Try again or use another wallet."
        private const val WRONG_MESSAGE = "Your wallet signed a different message. Try again or use another wallet."
        private const val TIMED_OUT = "Your wallet didn't answer in time. Open it, then try again."

        fun newAdapter(): MobileWalletAdapter =
            MobileWalletAdapter(
                connectionIdentity =
                    ConnectionIdentity(
                        identityUri = Uri.parse(SignInMessage.URI),
                        iconUri = Uri.parse(SignInMessage.ICON),
                        identityName = SignInMessage.APP_NAME,
                    ),
            ).apply { blockchain = Solana.Mainnet }

        /** A wallet "no" and a dismissed wallet screen are both a decline, not an error. */
        fun classifyFailure(
            e: Exception,
            message: String,
        ): SignInResult {
            val causes = generateSequence<Throwable>(e) { it.cause }.take(MAX_CAUSE_DEPTH).toList()
            val declined =
                causes.any { cause ->
                    cause is CancellationException ||
                        (
                            cause is JsonRpc20Client.JsonRpc20RemoteException &&
                                cause.code == ProtocolContract.ERROR_AUTHORIZATION_FAILED
                        )
                }
            return when {
                declined -> SignInResult.Declined
                causes.any { it is TimeoutException } -> SignInResult.Failed(TIMED_OUT)
                else -> SignInResult.Failed(message)
            }
        }

        private const val MAX_CAUSE_DEPTH = 8
    }
}
