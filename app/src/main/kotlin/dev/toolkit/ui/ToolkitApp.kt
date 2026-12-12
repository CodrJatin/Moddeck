package dev.toolkit.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.toolkit.FeatureRegistry
import dev.toolkit.R
import dev.toolkit.ui.theme.AppSettings
import dev.toolkit.ui.theme.Moddeck

/** The app's top-level places, in the docked bottom bar. */
enum class Tab(val label: String, @DrawableRes val icon: Int) {
    Tools("Tools", R.drawable.ic_nav_tools),
    Quick("Quick access", R.drawable.ic_nav_quick),
    Settings("Settings", R.drawable.ic_nav_settings),
}

/** What's showing over the tabs: a tool's page or the edge panel studio. */
private sealed interface Page {
    data class Tool(val id: String) : Page
    data object Studio : Page
}

private fun Page?.key(): String? = when (this) {
    is Page.Tool -> "tool:$id"
    Page.Studio -> "studio"
    null -> null
}

private fun pageOf(key: String?): Page? = when {
    key == null -> null
    key == "studio" -> Page.Studio
    key.startsWith("tool:") -> Page.Tool(key.removePrefix("tool:"))
    else -> null
}

/**
 * The app: three tabs (Tools, Quick access, Settings) and, over them, one page at a time.
 * Back closes the page, then returns to Tools.
 */
@Composable
fun ModdeckApp() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pageKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Bumped whenever state may have changed outside Compose: coming back to the app,
    // switching something, finishing a setup step.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val bump: () -> Unit = { refresh++ }
    val nav = remember {
        Nav(
            openTool = { pageKey = "tool:$it" },
            openStudio = { pageKey = "studio" },
            openTab = { pageKey = null; tab = it.ordinal },
            back = { pageKey = null },
        )
    }

    BackHandler(enabled = pageKey != null || tab != 0) {
        if (pageKey != null) pageKey = null else tab = 0
    }

    val motion = Moddeck.motion
    val c = Moddeck.colors
    AnimatedContent(
        targetState = pageOf(pageKey),
        modifier = Modifier.fillMaxSize().background(c.ground),
        transitionSpec = {
            when (motion) {
                AppSettings.Motion.Off -> fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                AppSettings.Motion.Calm -> fadeIn(androidx.compose.animation.core.tween(150)) togetherWith fadeOut(androidx.compose.animation.core.tween(150))
                AppSettings.Motion.Full -> if (targetState != null) {
                    (slideInHorizontally { it / 5 } + fadeIn()) togetherWith fadeOut()
                } else {
                    fadeIn() togetherWith (slideOutHorizontally { it / 5 } + fadeOut())
                }
            }
        },
        contentKey = { it.key() },
        label = "page",
    ) { page ->
        when (page) {
            is Page.Tool -> {
                val feature = FeatureRegistry.all.firstOrNull { it.id == page.id }
                if (feature != null) FeatureScreen(feature, refresh, onChanged = bump, nav = nav)
            }
            Page.Studio -> PanelStudioScreen(refresh, onBack = nav.back)
            null -> Tabs(tab, refresh, bump, nav, onTab = { tab = it })
        }
    }
}

/** Ways for a screen to move around the app. */
class Nav(
    val openTool: (String) -> Unit,
    val openStudio: () -> Unit,
    val openTab: (Tab) -> Unit,
    val back: () -> Unit,
)

@Composable
private fun Tabs(tab: Int, refresh: Int, bump: () -> Unit, nav: Nav, onTab: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).windowInsetsPadding(WindowInsets.statusBars)) {
            val padding = PaddingValues(0.dp)
            AnimatedContent(
                targetState = Tab.entries[tab],
                transitionSpec = crossFade(200, 120),
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.Tools -> ToolsScreen(refresh, padding, onChanged = bump, nav = nav)
                    Tab.Quick -> QuickScreen(refresh, padding, onChanged = bump, nav = nav)
                    Tab.Settings -> SettingsScreen(refresh, padding, onChanged = bump, nav = nav)
                }
            }
        }
        BottomBar(tab, onTab)
    }
}

/** Docked to the bottom edge: three equal tabs, each with its icon and label. */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth().background(c.bar).windowInsetsPadding(WindowInsets.navigationBars)) {
        HorizontalDivider(thickness = 1.dp, color = c.line)
        BoxWithConstraints(Modifier.fillMaxWidth().height(72.dp)) {
            val slot = maxWidth / Tab.entries.size
            // The pill slides between tabs.
            val x by animateDpAsState(slot * selected + (slot - 60.dp) / 2, touchSpec(), label = "pill")
            Box(
                Modifier
                    .offset { IntOffset(x.roundToPx(), 10.dp.roundToPx()) }
                    .size(60.dp, 32.dp)
                    .clip(CircleShape)
                    .background(c.accentTint),
            )
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEachIndexed { i, t ->
                    val on = i == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .selectable(on, role = Role.Tab) { if (!on) haptics.tick(); onSelect(i) }
                            .padding(top = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top,
                    ) {
                        Box(Modifier.size(60.dp, 32.dp), contentAlignment = Alignment.Center) {
                            Icon(painterResource(t.icon), null, Modifier.size(21.dp), tint = if (on) c.accentText else c.textMuted)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            t.label,
                            style = Moddeck.type.caption.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                            color = if (on) c.text else c.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
