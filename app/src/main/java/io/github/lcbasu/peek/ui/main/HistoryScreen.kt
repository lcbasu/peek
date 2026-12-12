package io.github.lcbasu.peek.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.ui.components.Attribution
import io.github.lcbasu.peek.ui.components.Chip
import io.github.lcbasu.peek.ui.components.Hairline
import io.github.lcbasu.peek.ui.components.ListRow
import io.github.lcbasu.peek.ui.components.PeekCard
import io.github.lcbasu.peek.ui.components.TokenAvatar
import io.github.lcbasu.peek.ui.sheet.HistoryPill
import io.github.lcbasu.peek.ui.sheet.SheetBodyText
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.peekType

/** Mock 27: every check kept on this phone; tap one to re-check it. */
@Composable
fun HistoryScreen(
    ui: HistoryUi,
    viewModel: HistoryViewModel,
    actions: MainActions,
) {
    var searching by remember { mutableStateOf(ui.query.isNotEmpty()) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("History", style = peekType.title, color = PeekColors.Ink, modifier = Modifier.weight(1f))
                Chip("Search", icon = PeekIcons.Search, highlighted = searching, onClick = { searching = !searching })
            }
            if (searching) SearchField(ui.query, actions.searchHistory)
        }
        if (ui.isEmpty) {
            item { SheetBodyText("No checks yet. Long-press an address in any app and tap Peek.") }
        }
        ui.sections.forEach { section ->
            item(key = "title-${section.title}") {
                Text(
                    section.title,
                    style = peekType.small,
                    color = PeekColors.Ink3,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
            }
            item(key = "card-${section.title}") {
                PeekCard(Modifier.fillMaxWidth()) {
                    Column {
                        section.entries.forEachIndexed { index, entry ->
                            if (index > 0) Hairline()
                            HistoryRow(entry, viewModel) { actions.check(entry.address, CheckSource.HISTORY) }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Kept on this phone only. Re-check pulls fresh data; nothing runs in the background.",
                style = peekType.small,
                color = PeekColors.Ink3,
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
            )
            Attribution(Modifier.padding(bottom = 16.dp))
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
) {
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = peekType.body.copy(color = PeekColors.Ink),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PeekColors.Panel)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        decorationBox = { field ->
            if (query.isEmpty()) Text("Name, ticker or address", style = peekType.body, color = PeekColors.Ink3)
            field()
        },
    )
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    viewModel: HistoryViewModel,
    onClick: () -> Unit,
) {
    val change = viewModel.change(entry)
    ListRow(
        title = HistoryCopy.title(entry),
        subtitle = viewModel.origin(entry),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        leading = { TokenAvatar(entry.symbol, entry.address, 36.dp) },
        trailing = { HistoryPill(entry.verdict, entry.flagCount, entry.severity) },
        below = {
            if (change != null) {
                Spacer(Modifier.padding(top = 6.dp))
                Text(
                    change.text,
                    style = peekType.small,
                    color = if (change.shrank) PeekColors.Stop else PeekColors.Clear,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (change.shrank) PeekColors.StopBg else PeekColors.ClearBg)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        },
    )
}
