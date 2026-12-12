package dev.toolkit.features.privatedns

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
        "Turn Private DNS on or off from a tile or the edge panel, and pick a server " +
            "that blocks ads, trackers or malware."
    override val icon = R.drawable.ic_private_dns
    override val requirements = listOf(SecureSettingsPermission)
    override val tiles = listOf(PrivateDnsTileService::class.java)
    override val hasSettings = true

    override fun status(context: Context) = PrivateDns.status(context)

    // Private DNS lives under Connections > More connection settings; there's no public
    // intent for its own screen.
    override fun systemSettingsIntent(context: Context) = Intent(Settings.ACTION_WIRELESS_SETTINGS)

    @Composable
    override fun SettingsContent() {
        val context = LocalContext.current
        // Bumped after every change so the list re-reads the system and prefs.
        var version by remember { mutableIntStateOf(0) }
        val changed: () -> Unit = { version++ }
        val current = remember(version) { PrivateDns.hostname(context) }
        val on = remember(version) { PrivateDns.isOn(context) }
        val quick = remember(version) { PrivateDns.quickHosts(context) }
        val providers = remember(version) { PrivateDns.providers(context) }

        fun report(error: String?) {
            if (error != null) Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            changed()
        }

        Column {
            Text(
                "Tap a server to use it. Tick the ones that tapping the name in the edge panel switches between.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.padding(top = 4.dp))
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
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            AddServer(onAdded = changed)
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
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(provider.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    listOf(provider.about, provider.host).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (provider.custom) {
                    TextButton(onClick = onRemove, modifier = Modifier.padding(0.dp)) { Text("Remove") }
                }
            }
            Spacer(Modifier.width(8.dp))
            Checkbox(checked = quick, onCheckedChange = onQuick)
        }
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
            Text("Add your own", style = MaterialTheme.typography.titleSmall)
            Text(
                "Any DNS-over-TLS hostname, such as your NextDNS one (abc123.dns.nextdns.io).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name (optional)") },
                singleLine = true,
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
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = {
                    error = PrivateDns.addCustom(context, name, host)
                    if (error == null) {
                        name = ""; host = ""
                        onAdded()
                    }
                },
                enabled = host.isNotBlank(),
            ) { Text("Add server") }
        }
    }
}
