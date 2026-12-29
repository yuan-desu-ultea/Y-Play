package com.yplay.player.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extractor.DnsProbeResult
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.YPlayDnsCatalog
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ServerBackendInfo(
    val id: String,
    val label: String,
    val badge: String,
    val description: String,
    val needsUrl: Boolean,
    val urlHint: String
)

object ServerBackendCatalog {
    val backends: List<ServerBackendInfo> = listOf(
        ServerBackendInfo(
            id = "native",
            label = "Native (Recommended)",
            badge = "On-Device",
            description = "Resolves streams directly on your phone using NewPipeExtractor, yt-dlp, and AUNIX's MediaSniffer. Fastest start, zero external proxy tracking.",
            needsUrl = false,
            urlHint = ""
        ),
        ServerBackendInfo(
            id = "piped",
            label = "Piped Proxy",
            badge = "Privacy Relay",
            description = "Routes YouTube resolution through a Piped API instance you choose so your IP isn't exposed directly. Requires a Piped API base URL.",
            needsUrl = true,
            urlHint = "https://piped.example"
        ),
        ServerBackendInfo(
            id = "invidious",
            label = "Invidious",
            badge = "Open API",
            description = "Queries a public or self-hosted Invidious REST API for adaptive & DASH streams when YouTube blocks local extraction. Requires an instance URL.",
            needsUrl = true,
            urlHint = "https://invidious.example"
        ),
        ServerBackendInfo(
            id = "cobalt",
            label = "Cobalt",
            badge = "Media Relay",
            description = "Uses a Cobalt v7/v10 instance to fetch direct muxed streams or audio across YouTube & social platforms. Paste your Cobalt instance URL below.",
            needsUrl = true,
            urlHint = "https://cobalt.example"
        ),
        ServerBackendInfo(
            id = "custom",
            label = "Custom Relay",
            badge = "Self-Hosted",
            description = "Calls your personal resolver endpoint expecting a Piped/Invidious/Cobalt compatible JSON response with automatic Native fallback.",
            needsUrl = true,
            urlHint = "https://your-resolver.example"
        )
    )

    fun infoFor(mode: String): ServerBackendInfo {
        return backends.firstOrNull { it.id.equals(mode, ignoreCase = true) } ?: backends.first()
    }
}

@Composable
fun ServerBackendSelectorBlock(
    settings: YPlaySettings,
    onSelectMode: (String) -> Unit,
    onUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val activeInfo = ServerBackendCatalog.infoFor(settings.serverMode)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YSelectOptionList(
            options = ServerBackendCatalog.backends.map { it.id to it.label.substringBefore(" (") },
            selectedKey = settings.serverMode,
            onSelect = onSelectMode
        )

        YMatteCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeInfo.label,
                    color = p.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = activeInfo.badge,
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = activeInfo.description,
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            if (activeInfo.needsUrl) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = settings.customServerUrl,
                    onValueChange = onUpdateUrl,
                    singleLine = true,
                    label = { Text("${activeInfo.label.substringBefore(" ")} instance URL") },
                    placeholder = { Text(activeInfo.urlHint) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun DnsSelectorBlock(
    selectedDnsMode: String,
    customDnsHost: String = "",
    onSelectDns: (String) -> Unit,
    onUpdateCustomDnsHost: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val scope = rememberCoroutineScope()
    val activeInfo = YPlayDnsCatalog.infoFor(selectedDnsMode, customDnsHost)
    var probing by remember { mutableStateOf(false) }
    var probeResult by remember(activeInfo.id, customDnsHost) { mutableStateOf<DnsProbeResult?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YSelectOptionList(
            options = YPlayDnsCatalog.providers.map { it.id to it.displayName },
            selectedKey = activeInfo.id,
            onSelect = onSelectDns
        )

        if (activeInfo.id == YPlayDnsCatalog.CUSTOM_MODE) {
            OutlinedTextField(
                value = customDnsHost,
                onValueChange = { raw -> onUpdateCustomDnsHost(raw.replace(" ", "")) },
                singleLine = true,
                label = { Text("Custom DNS host or DoH URL") },
                placeholder = { Text(YPlayDnsCatalog.CUSTOM_PLACEHOLDER) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Examples: ${YPlayDnsCatalog.CUSTOM_PLACEHOLDER}, dns.adguard-dns.com, https://dns.quad9.net/dns-query, or 94.140.14.14",
                color = p.textMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }

        YMatteCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeInfo.displayName,
                    color = p.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = activeInfo.badge,
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = activeInfo.description,
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YGhostChip(
                    label = if (probing) "Testing..." else "Test DNS",
                    selected = false,
                    onClick = {
                        if (!probing) {
                            probing = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    SharedHttpClient.instance.dnsResolver.probeLatency(activeInfo.id, customDnsHost)
                                }
                                probeResult = res
                                probing = false
                            }
                        }
                    }
                )
                probeResult?.let { res ->
                    Text(
                        text = res.statusText,
                        color = if (res.ok) p.accentText else p.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerBackendPickerSheet(
    settings: YPlaySettings,
    onSelectMode: (String) -> Unit,
    onUpdateUrl: (String) -> Unit,
    onSelectDns: (String) -> Unit = {},
    onUpdateCustomDnsHost: (String) -> Unit = {},
    onOpenStreamingSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val activeDns = YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Streaming Backend Server",
                color = p.textPrimary,
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Choose how AUNIX resolves YouTube & social links. If an external relay is empty or unavailable, AUNIX falls back safely to Native.",
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            ServerBackendSelectorBlock(
                settings = settings,
                onSelectMode = onSelectMode,
                onUpdateUrl = onUpdateUrl
            )
            YSectionLabel("Private DNS · ${activeDns.displayName}")
            YSegmentedPills(
                options = YPlayDnsCatalog.providers.map { it.id to it.displayName },
                selectedKey = activeDns.id,
                onSelect = onSelectDns
            )
            if (activeDns.id == YPlayDnsCatalog.CUSTOM_MODE) {
                OutlinedTextField(
                    value = settings.customDnsHost,
                    onValueChange = { raw -> onUpdateCustomDnsHost(raw.replace(" ", "")) },
                    singleLine = true,
                    label = { Text("Custom DNS host or DoH URL") },
                    placeholder = { Text(YPlayDnsCatalog.CUSTOM_PLACEHOLDER) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YSecondaryPill(
                    text = "Streaming Settings",
                    onClick = {
                        onDismiss()
                        onOpenStreamingSettings()
                    },
                    modifier = Modifier.weight(1f)
                )
                YAccentButton(
                    text = "Done",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
