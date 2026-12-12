package dev.toolkit.features.privatedns

import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import dev.toolkit.ui.ButtonKind
import dev.toolkit.ui.FieldShape
import dev.toolkit.ui.Group
import dev.toolkit.ui.Hint
import dev.toolkit.ui.ModButton
import dev.toolkit.ui.RadioRow
import dev.toolkit.ui.SectionLabel
import dev.toolkit.ui.fieldColors
import dev.toolkit.ui.theme.Moddeck
import dev.toolkit.ui.theme.ToolHue
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.requirements.SecureSettingsPermission

object PrivateDnsFeature : Feature() {
    override val id = "private_dns"
    override val title = "Private DNS"
    override val description =
        "Step through Private DNS servers from a tile or the edge panel, and pick ones " +
            "that block ads, trackers or malware."
    override val icon = R.drawable.ic_private_dns
    override val hue = ToolHue.Violet
    override val requirements = listOf(SecureSettingsPermission)
    override val switchKey = "private_dns"
    override val tiles = listOf(PrivateDnsTileService::class.java)
    override val hasSettings = true
    override val settingsInOwnCards = true

    override fun status(context: Context) = PrivateDns.status(context)

    // Private DNS lives under Connections > More connection settings; there's no public
    // intent for its own screen.
    override fun systemSettingsIntent(context: Context) = Intent(Settings.ACTION_WIRELESS_SETTINGS)

    @Composable
    override fun SettingsContent(onChanged: () -> Unit) {
        val context = LocalContext.current
        // Bumped after every change so the list re-reads the system and prefs.
        var version by remember { mutableIntStateOf(0) }
        val changed: () -> Unit = { version++; onChanged() }
        val current = remember(version) { PrivateDns.hostname(context) }
        val on = remember(version) { PrivateDns.isOn(context) }
        val quick = remember(version) { PrivateDns.quickHosts(context) }
        val providers = remember(version) { PrivateDns.providers(context) }

        fun report(error: String?) {
            if (error != null) Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            changed()
        }

        Column {
            Group {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                    providers.forEach { provider ->
                        ProviderRow(
                            provider = provider,
                            selected = provider.matches(current) && on,
                            quick = provider.host in quick,
                            onSelect = { report(PrivateDns.use(context, provider.host)) },
                            onQuick = { PrivateDns.setQuick(context, provider.host, it); changed() },
                            onRemove = { PrivateDns.removeCustom(context, provider.host); changed() },
                        )
                    }
                }
            }
            Hint(
                "Tap a server to use it. The Quick Settings tile steps through the starred ones and then off; tapping the name in the edge panel steps through them too.",
                Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp),
            )
            SectionLabel("Add your own")
            Group { Column(Modifier.padding(16.dp)) { AddServer(onAdded = changed) } }
        }
    }

    @Composable
    private fun ProviderRow(
        provider: DnsProvider,
        selected: Boolean,
        quick: Boolean,
        onSelect: () -> Unit,
        onQuick: (Boolean) -> Unit,
        onRemove: () -> Unit,
    ) {
        val c = Moddeck.colors
        RadioRow(
            title = provider.name,
            subtitle = listOf(provider.about, provider.host).filter { it.isNotEmpty() }.joinToString(" · "),
            selected = selected,
            onClick = onSelect,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (provider.custom) {
                        IconButton(onClick = onRemove) {
                            Icon(painterResource(R.drawable.ic_trash), "Remove ${provider.name}", Modifier.size(18.dp), tint = c.textMuted)
                        }
                    }
                    IconToggleButton(checked = quick, onCheckedChange = onQuick) {
                        Icon(
                            painterResource(if (quick) R.drawable.ic_star_filled else R.drawable.ic_star),
                            if (quick) "Remove ${provider.name} from the edge panel cycle" else "Add ${provider.name} to the edge panel cycle",
                            Modifier.size(20.dp),
                            tint = if (quick) c.text else c.textMuted,
                        )
                    }
                }
            },
        )
    }

    @Composable
    private fun AddServer(onAdded: () -> Unit) {
        val context = LocalContext.current
        var name by remember { mutableStateOf("") }
        var host by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        // Once the keyboard is up, show the whole form, not just the line being typed on.
        val form = remember { BringIntoViewRequester() }
        val scope = rememberCoroutineScope()
        Column(
            Modifier
                .bringIntoViewRequester(form)
                .onFocusEvent { if (it.hasFocus) scope.launch { delay(350); form.bringIntoView() } },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Hint("Any DNS-over-TLS hostname, such as your NextDNS one (abc123.dns.nextdns.io).")
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name (optional)") },
                singleLine = true,
                shape = FieldShape,
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = host,
                onValueChange = { host = it; error = null },
                label = { Text("Hostname") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                shape = FieldShape,
                colors = fieldColors(),
                textStyle = Moddeck.type.mono.copy(fontSize = Moddeck.type.body.fontSize),
                modifier = Modifier.fillMaxWidth(),
            )
            ModButton(
                "Add server",
                onClick = {
                    error = PrivateDns.addCustom(context, name, host)
                    if (error == null) {
                        name = ""; host = ""
                        onAdded()
                    }
                },
                kind = ButtonKind.Secondary,
                enabled = host.isNotBlank(),
                icon = R.drawable.ic_plus,
            )
        }
    }
}
