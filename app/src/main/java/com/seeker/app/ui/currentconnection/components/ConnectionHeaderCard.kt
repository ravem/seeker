package com.seeker.app.ui.currentconnection.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.seeker.app.core.model.ConnectedNetwork
import com.seeker.app.ui.components.StatusPill
import com.seeker.app.ui.components.WifiCard
import com.seeker.app.ui.theme.SignalColors

/**
 * Card principale della rete connessa: hero con SSID, stato e dettagli chiave.
 */
@Composable
fun ConnectionHeaderCard(
    network: ConnectedNetwork?,
    modifier: Modifier = Modifier
) {
    WifiCard(modifier = modifier.fillMaxWidth()) {
        if (network != null) {
            val isWifi = network.isWifi
            val icon = if (isWifi) Icons.Default.Wifi else Icons.Default.SettingsEthernet
            val accent = MaterialTheme.colorScheme.primary
            val title = network.displayName.ifBlank { "Rete connessa" }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to accent.copy(alpha = 0.18f),
                            0.35f to accent.copy(alpha = 0.07f),
                            0.7f to accent.copy(alpha = 0.02f),
                            1.0f to Color.Transparent
                        )
                    )
            ) {
            // Hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(SignalColors.excellent)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isWifi) "Connesso via Wi-Fi" else "Connesso via Ethernet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        label = if (isWifi) "Wi-Fi" else "ETH",
                        color = accent
                    )
                }
            }

            // Dettagli
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (isWifi) {
                    if (!network.apName.isNullOrBlank()) {
                        DetailRow(label = "Access Point", value = network.apName, highlight = true)
                    }
                    DetailRow(label = "BSSID", value = network.bssid.ifBlank { "N/D" })
                    network.apVendor?.let { vendor ->
                        DetailRow(label = "Produttore", value = vendor)
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Banda",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(96.dp)
                        )
                        BandChip(band = network.band)
                        if (network.channelWidthMhz > 0) {
                            Spacer(Modifier.width(6.dp))
                            ChannelWidthChip(channelWidthMhz = network.channelWidthMhz)
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                    DetailRow(label = "Standard", value = network.wifiStandard?.displayName ?: "N/D")

                    if (network.txLinkSpeedMbps != null || network.rxLinkSpeedMbps != null) {
                        DetailRow(
                            label = "TX / RX",
                            value = "${network.txLinkSpeedMbps ?: "?"} / ${network.rxLinkSpeedMbps ?: "?"} Mbps"
                        )
                    }
                } else {
                    DetailRow(label = "Tipo", value = "Ethernet (USB-C)")
                    network.interfaceName?.let { DetailRow(label = "Interfaccia", value = it) }
                }
            }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Non connesso a una rete Wi-Fi",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BandChip(
    band: com.seeker.app.core.model.WifiBand,
    modifier: Modifier = Modifier
) {
    val color = when (band) {
        com.seeker.app.core.model.WifiBand.GHZ_2_4 -> com.seeker.app.ui.theme.BandColors.ghz24
        com.seeker.app.core.model.WifiBand.GHZ_5 -> com.seeker.app.ui.theme.BandColors.ghz5
        com.seeker.app.core.model.WifiBand.GHZ_6 -> com.seeker.app.ui.theme.BandColors.ghz6
    }
    StatusPill(label = band.label, color = color, modifier = modifier)
}

@Composable
private fun ChannelWidthChip(
    channelWidthMhz: Int,
    modifier: Modifier = Modifier
) {
    val (label, color) = when (channelWidthMhz) {
        20 -> "20 MHz" to Color(0xFF90A4AE)
        40 -> "40 MHz" to Color(0xFF80CBC4)
        80 -> "80 MHz" to Color(0xFF81D4FA)
        160 -> "160 MHz" to Color(0xFFCE93D8)
        320 -> "320 MHz" to Color(0xFFEF9A9A)
        else -> "${channelWidthMhz} MHz" to Color(0xFFBDBDBD)
    }
    StatusPill(label = label, color = color, modifier = modifier)
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
