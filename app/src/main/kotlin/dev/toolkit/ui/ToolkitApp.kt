package dev.toolkit.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.toolkit.FeatureRegistry
import dev.toolkit.R

/** The app's top-level places, shown in the bottom bar. */
enum class Tab(val label: String, @DrawableRes val icon: Int) {
    Tools("Tools", R.drawable.ic_nav_tools),
    Shortcuts("Shortcuts", R.drawable.ic_nav_shortcuts),
    About("About", R.drawable.ic_nav_about),
}

/**
 * The app: three tabs (Tools, Shortcuts, About) and, over them, a page for one tool when
 * it's opened from the Tools tab. Back closes the page, then returns to Tools.
 */
@Composable
fun ToolkitApp() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openFeature by rememberSaveable { mutableStateOf<String?>(null) }
    // Bumped whenever state may have changed outside Compose: coming back to the app,
    // switching something, finishing a setup step.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val bump: () -> Unit = { refresh++ }

    BackHandler(enabled = openFeature != null || tab != 0) {
        if (openFeature != null) openFeature = null else tab = 0
    }

    val feature = openFeature?.let { id -> FeatureRegistry.all.firstOrNull { it.id == id } }
    AnimatedContent(
        targetState = feature,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
            }
        },
        label = "page",
    ) { page ->
        if (page != null) {
            FeatureScreen(page, refresh, onChanged = bump, onBack = { openFeature = null })
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Tab.entries.forEachIndexed { i, t ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = { Icon(painterResource(t.icon), contentDescription = null) },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }
                },
            ) { inner ->
                val padding = PaddingValues(top = inner.calculateTopPadding(), bottom = inner.calculateBottomPadding())
                when (Tab.entries[tab]) {
                    Tab.Tools -> ToolsScreen(refresh, padding, onChanged = bump, onOpen = { openFeature = it.id })
                    Tab.Shortcuts -> ShortcutsScreen(refresh, padding, onOpenTools = { tab = 0 })
                    Tab.About -> AboutScreen(padding)
                }
            }
        }
    }
}

/** Content padding for a tab's scrolling list: the bars' insets plus the page margins. */
fun PaddingValues.page(): PaddingValues = PaddingValues(
    start = 16.dp,
    end = 16.dp,
    top = calculateTopPadding() + 8.dp,
    bottom = calculateBottomPadding() + 24.dp,
)
