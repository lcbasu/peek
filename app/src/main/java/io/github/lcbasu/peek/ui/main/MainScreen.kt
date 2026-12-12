package io.github.lcbasu.peek.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lcbasu.peek.ui.components.Hairline
import io.github.lcbasu.peek.ui.theme.PeekColors
import io.github.lcbasu.peek.ui.theme.PeekIcons
import io.github.lcbasu.peek.ui.theme.peekType

@Composable
fun MainScreen(
    app: AppViewModel,
    home: HomeViewModel,
    history: HistoryViewModel,
    actions: MainActions,
) {
    val state by app.state.collectAsStateWithLifecycle()
    Box(
        Modifier
            .fillMaxSize()
            .background(PeekColors.Paper)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (!state.onboarded) {
            when (state.step) {
                OnboardingStep.WELCOME -> WelcomeScreen(state.signIn, actions)
                OnboardingStep.SETUP -> SetupScreen(state, actions, onboarding = true)
            }
        } else {
            Tabs(state, home, history, actions)
        }
    }
}

@Composable
private fun Tabs(
    state: AppState,
    home: HomeViewModel,
    history: HistoryViewModel,
    actions: MainActions,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val owner = state.session?.address
    LaunchedEffect(owner, tab) { if (tab == Tab.HOME) actions.refreshHome() }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.HOME -> {
                    val homeState by home.home.collectAsStateWithLifecycle()
                    HomeScreen(homeState, state.session, actions)
                }
                Tab.CHECK -> CheckScreen(actions)
                Tab.HISTORY -> {
                    val ui by history.ui.collectAsStateWithLifecycle()
                    HistoryScreen(ui, history, actions)
                }
                Tab.SETTINGS -> SetupScreen(state, actions, onboarding = false)
            }
        }
        Hairline()
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Tab.entries.forEach { item -> TabItem(item, selected = item == tab) { tab = item } }
        }
    }
}

@Composable
private fun TabItem(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = if (selected) PeekColors.Ink else PeekColors.Ink3
    Column(
        Modifier
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(tab.label, style = peekType.tiny, color = color)
    }
}

/** Bottom bar destinations. */
enum class Tab(
    val label: String,
    val icon: ImageVector,
) {
    HOME("Home", PeekIcons.Home),
    CHECK("Check", PeekIcons.Search),
    HISTORY("History", PeekIcons.History),
    SETTINGS("Settings", PeekIcons.Gear),
}
