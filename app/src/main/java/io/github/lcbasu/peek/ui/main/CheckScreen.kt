package io.github.lcbasu.peek.ui.main

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.ui.components.Attribution
import io.github.lcbasu.peek.ui.components.BigButton
import io.github.lcbasu.peek.ui.components.ButtonKind
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.peekType

/** The Check tab: paste or type an address or $ticker when there is no app to long-press in. */
@Composable
fun CheckScreen(actions: MainActions) {
    var text by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val submit = { if (text.isNotBlank()) actions.check(text, CheckSource.CHECK_TAB) }
    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
        Text("Check a token", style = peekType.title, color = PeekColors.Ink)
        Text(
            "Paste a Solana token address, a DexScreener or pump.fun link, or a \$ticker.",
            style = peekType.small,
            color = PeekColors.Ink2,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(MAX_FIELD_CHARS) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Address, link or \$ticker", style = peekType.body, color = PeekColors.Ink3) },
            textStyle = peekType.body.copy(color = PeekColors.Ink),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PeekColors.Ink,
                    unfocusedBorderColor = PeekColors.Rule2,
                    focusedContainerColor = PeekColors.Panel,
                    unfocusedContainerColor = PeekColors.Panel,
                    cursorColor = PeekColors.Ink,
                ),
        )
        Spacer(Modifier.size(12.dp))
        BigButton("Check", submit, icon = PeekIcons.Search, enabled = text.isNotBlank())
        Spacer(Modifier.size(10.dp))
        BigButton(
            "Paste from clipboard",
            {
                val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                if (!pasted.isNullOrBlank()) text = pasted.trim().take(MAX_FIELD_CHARS)
            },
            kind = ButtonKind.SECONDARY,
            icon = PeekIcons.Copy,
        )
        Text(
            "Faster from any app: long-press an address and tap Peek in the text menu.",
            style = peekType.small,
            color = PeekColors.Ink3,
            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
        )
        Attribution()
    }
}

/** Long enough for any link someone would paste; the parser caps further. */
private const val MAX_FIELD_CHARS = 512
