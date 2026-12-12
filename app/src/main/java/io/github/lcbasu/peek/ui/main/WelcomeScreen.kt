package io.github.lcbasu.peek.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.ui.components.BigButton
import io.github.lcbasu.peek.ui.components.Wordmark
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekFonts
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.peekType

private const val DIMMED_ALPHA = 0.35f

/** Mock 9 (welcome) and mock 24 (sign-in declined, as a message over the dimmed welcome). */
@Composable
fun WelcomeScreen(
    signIn: SignInState,
    actions: MainActions,
) {
    val message = signInMessage(signIn)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .alpha(if (message != null) DIMMED_ALPHA else 1f)
                .padding(start = 24.dp, end = 24.dp, top = 30.dp),
        ) {
            Wordmark(markSize = 32.dp)
            Spacer(Modifier.size(26.dp))
            SelectionIllustration()
            Text(
                "Check any token without leaving the chat.",
                style = peekType.display,
                color = PeekColors.Ink,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                "Long-press a Solana address anywhere, tap Peek, read five plain facts from CoinGecko.",
                style = peekType.body,
                color = PeekColors.Ink2,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.weight(1f))
            BigButton(
                if (signIn == SignInState.Working) "Waiting for your wallet…" else "Connect wallet",
                actions.signIn,
                icon = PeekIcons.Wallet,
                enabled = signIn != SignInState.Working && message == null,
            )
            Text(
                "Skip for now",
                style = peekType.body,
                color = PeekColors.Ink2,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clickable(role = Role.Button, onClick = actions.continueWithout)
                        .padding(vertical = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 44.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PeekIcons.Lock, contentDescription = null, tint = PeekColors.Ink3, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Sign-in only. Peek never asks to send, swap or trade.",
                    style = peekType.small,
                    color = PeekColors.Ink3,
                )
            }
        }
        if (message != null) {
            SignInMessageCard(message, actions, Modifier.align(Alignment.BottomCenter))
        }
    }
}

private data class SignInMessage(
    val title: String,
    val body: String,
    val canRetry: Boolean,
)

private fun signInMessage(state: SignInState): SignInMessage? =
    when (state) {
        SignInState.Declined ->
            SignInMessage(
                "Sign-in cancelled in your wallet.",
                "Peek still checks tokens. Your holdings stay hidden until you sign in.",
                canRetry = true,
            )
        SignInState.NoWallet ->
            SignInMessage(
                "No Solana wallet found.",
                "Install a Mobile Wallet Adapter wallet such as Phantom or Solflare (Seed Vault on Seeker), " +
                    "or keep using Peek without one.",
                canRetry = false,
            )
        is SignInState.Failed -> SignInMessage("Sign-in didn't finish.", state.message, canRetry = true)
        SignInState.Idle, SignInState.Working -> null
    }

@Composable
private fun SignInMessageCard(
    message: SignInMessage,
    actions: MainActions,
    modifier: Modifier,
) {
    Column(
        modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 40.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PeekColors.Snackbar)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            message.title,
            style = peekType.body.copy(fontWeight = FontWeight.SemiBold),
            color = PeekColors.SnackbarText,
        )
        Text(
            message.body,
            style = peekType.small,
            color = PeekColors.SnackbarMuted,
            modifier = Modifier.padding(top = 2.dp),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (message.canRetry) {
                SnackbarAction("Try again") {
                    actions.dismissSignIn()
                    actions.signIn()
                }
            }
            SnackbarAction("Continue without", actions.continueWithout)
        }
    }
}

@Composable
private fun SnackbarAction(
    label: String,
    onClick: () -> Unit,
) {
    Text(
        label,
        style = peekType.body.copy(fontWeight = FontWeight.Medium),
        color = PeekColors.SnackbarAction,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** A chat bubble with a selected address and the text menu showing Peek: the product in one picture. */
@Composable
private fun SelectionIllustration() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PeekColors.Paper2)
            .padding(18.dp),
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(PeekColors.Panel)
                .border(1.dp, PeekColors.Rule, RoundedCornerShape(10.dp)),
        ) {
            listOf("Copy", "Peek", "Share").forEach { item ->
                val isPeek = item == "Peek"
                Text(
                    item,
                    style = peekType.small.copy(fontWeight = if (isPeek) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (isPeek) PeekColors.CitronInk else PeekColors.Ink,
                    modifier =
                        Modifier
                            .background(if (isPeek) PeekColors.Citron2 else PeekColors.Panel)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        Spacer(Modifier.size(10.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("alpha_caller\n") }
                append("CA ")
                withStyle(SpanStyle(background = PeekColors.Citron, fontFamily = PeekFonts.Mono)) {
                    append("7xKpVk…H9Rpump")
                }
            },
            style = peekType.body,
            color = PeekColors.Ink,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp))
                    .background(PeekColors.Panel)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}
