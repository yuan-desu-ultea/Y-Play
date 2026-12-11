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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.theme.LocalYPlayPalette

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
            description = "Resolves streams directly on your phone using NewPipeExtractor, yt-dlp, and Y Play's MediaSniffer. Fastest start, zero external proxy tracking.",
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
        YSegmentedPills(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerBackendPickerSheet(
    settings: YPlaySettings,
    onSelectMode: (String) -> Unit,
    onUpdateUrl: (String) -> Unit,
    onOpenStreamingSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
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
                text = "Choose how Y Play resolves YouTube & social links. If an external relay is empty or unavailable, Y Play falls back safely to Native.",
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            ServerBackendSelectorBlock(
                settings = settings,
                onSelectMode = onSelectMode,
                onUpdateUrl = onUpdateUrl
            )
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
