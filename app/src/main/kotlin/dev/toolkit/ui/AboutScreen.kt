package dev.toolkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.toolkit.BuildConfig
import dev.toolkit.FeatureRegistry
import dev.toolkit.R

/** The About tab: the privacy promise, what each tool is allowed to do, and the version. */
@Composable
fun AboutScreen(padding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item { ScreenTitle("About", "Small tools for this phone, in one app you control.") }

        item { SectionLabel("Privacy") }
        item {
            Group {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    IconTile(R.drawable.ic_shield, active = true)
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Your data stays on this phone", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "The only thing that uses the internet is WhatsApp summaries, and only when you " +
                                "choose Gemini to write them: then the chat being summarised goes to Google. " +
                                "Each permission Toolkit asks for belongs to one tool, and a tool that's off is " +
                                "removed from the system.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { SectionLabel("What each tool needs") }
        item {
            Group {
                FeatureRegistry.all.forEachIndexed { i, feature ->
                    if (i > 0) GroupDivider(inset = 70.dp)
                    ListRow(
                        title = feature.title,
                        subtitle = feature.requirements.joinToString { it.title }.ifEmpty { "No special permissions" },
                        leading = { IconTile(feature.icon, active = false) },
                    )
                }
            }
        }

        item { SectionLabel("App") }
        item {
            Group {
                ListRow(title = "Version", trailing = {
                    Text(BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                })
                GroupDivider()
                ListRow(title = "Build", trailing = {
                    Text(if (BuildConfig.DEBUG) "Debug" else "Release", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                })
            }
        }
        item {
            Row(Modifier.padding(top = 20.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_nav_about), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Tools are listed in FeatureRegistry; each lives in its own package.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
