package com.seeker.app.ui.channelanalyzer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelAnalyzerScreen(
    onBack: () -> Unit,
    viewModel: ChannelAnalyzerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Canali WiFi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                }
            },
            actions = {
                IconButton(onClick = { viewModel.scan() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Scansiona")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("Scansione in corso…", style = MaterialTheme.typography.bodySmall)
            }

            uiState.error?.let { error ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(error, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            // Info rete corrente
            uiState.currentSsid?.let { ssid ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Connesso a", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(ssid, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.weight(1f))
                        Text("${uiState.totalNetworks} reti",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Legenda
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Legenda(color = MaterialTheme.colorScheme.primary, label = "Tua rete")
                    Legenda(color = Color(0xFF42A5F5), label = "Occupato")
                    Legenda(color = Color(0xFF66BB6A), label = "Migliore")
                }
            }

            // 2.4 GHz
            if (uiState.channels24.isNotEmpty()) {
                BandSection(
                    title = "2.4 GHz",
                    channels = uiState.channels24,
                    bestChannel = uiState.bestChannel24,
                    currentChannel = uiState.currentChannel24
                )
            }

            // 5 GHz
            if (uiState.channels5.isNotEmpty()) {
                BandSection(
                    title = "5 GHz",
                    channels = uiState.channels5,
                    bestChannel = uiState.bestChannel5,
                    currentChannel = uiState.currentChannel5
                )
            }

            // 6 GHz (WiFi 6E)
            if (uiState.channels6.isNotEmpty()) {
                BandSection(
                    title = "6 GHz (WiFi 6E)",
                    channels = uiState.channels6,
                    bestChannel = uiState.bestChannel6,
                    currentChannel = uiState.currentChannel6
                )
            }

            if (uiState.channels24.isEmpty() && uiState.channels5.isEmpty() && uiState.channels6.isEmpty()
                && !uiState.isScanning && uiState.error == null) {
                Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                    Text("Nessuna rete rilevata", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BandSection(
    title: String,
    channels: List<ChannelInfo>,
    bestChannel: Int?,
    currentChannel: Int?
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (bestChannel != null) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text("Migliore: CH $bestChannel",
                            style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Lista canali con barra + conteggio
            channels.forEach { ch ->
                ChannelBar(channel = ch, maxCount = channels.maxOf { it.count },
                    currentChannel = currentChannel, bestChannel = bestChannel)
                if (ch != channels.last()) {
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun ChannelBar(
    channel: ChannelInfo,
    maxCount: Int,
    currentChannel: Int?,
    bestChannel: Int?
) {
    val barColor = when {
        channel.channel == currentChannel -> MaterialTheme.colorScheme.primary
        channel.channel == bestChannel -> Color(0xFF66BB6A)
        else -> Color(0xFF42A5F5)
    }

    val barAlpha = if (channel.channel == currentChannel) 1f else 0.7f
    val fraction = if (maxCount > 0) channel.count.toFloat() / maxCount else 0f

    Row(
        modifier = Modifier.fillMaxWidth().height(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Numero canale
        Text(
            "CH ${channel.channel}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (channel.channel == currentChannel) FontWeight.Bold else FontWeight.Normal,
            color = if (channel.channel == currentChannel) MaterialTheme.colorScheme.primary
                     else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(50.dp)
        )

        // Barra
        Box(
            modifier = Modifier
                .weight(1f)
                .height(20.dp)
        ) {
            // Sfondo
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = Color(0xFFE0E0E0),
                    size = size,
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            // Barra proporzionale
            if (fraction > 0f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val barWidth = size.width * fraction.coerceAtLeast(0.05f)
                    drawRoundRect(
                        color = barColor.copy(alpha = barAlpha),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        // Conteggio
        Text(
            "${channel.count}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            modifier = Modifier.width(28.dp)
        )

        // Indicatore canale corrente
        if (channel.channel == currentChannel) {
            Spacer(Modifier.width(4.dp))
            Text("◄", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Legenda(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(12.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(color = color, size = size, cornerRadius = CornerRadius(2f, 2f))
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
