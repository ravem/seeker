package com.seeker.app.ui.currentconnection.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.seeker.app.core.model.MobileNetworkInfo
import com.seeker.app.core.model.MobileNetworksState
import com.seeker.app.data.telephony.MobileNetworkMonitor
import com.seeker.app.ui.components.CardHeader
import com.seeker.app.ui.components.WifiCard

@Composable
fun MobileNetworkCard(
    mobileState: MobileNetworksState,
    modifier: Modifier = Modifier
) {
    val sim1 = mobileState.sim1
    val sim2 = mobileState.sim2

    if (sim1 == null && sim2 == null) return

    WifiCard(modifier = modifier.fillMaxWidth()) {
        CardHeader(icon = Icons.Default.SignalCellularAlt, title = "Rete Mobile")

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
            if (sim1 != null) {
                SimInfo(sim = sim1, label = if (sim2 != null) "SIM1" else null)
            }
            if (sim2 != null) {
                Spacer(Modifier.height(8.dp))
                HorizontalDividerStyled()
                Spacer(Modifier.height(8.dp))
                SimInfo(sim = sim2, label = "SIM2")
            }
        }
    }
}

@Composable
private fun SimInfo(sim: MobileNetworkInfo, label: String?) {
    // Intestazione SIM
    val tipo = if (sim.isEmbedded) " (eSIM)" else " (fisica)"
    val labelText = label ?: "SIM"
    Text("$labelText$tipo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))

    // Operatore
    MobileDetailRow("Operatore", sim.carrierName ?: "N/D")
    MobileDetailDivider()

    // Stato dati
    if (!sim.isConnected) {
        MobileDetailRow("Dati", "Non attivi")
        MobileDetailDivider()
    }

    // Tecnologia
    MobileDetailRow("Tecnologia", sim.networkType ?: "N/D")
    MobileDetailDivider()

    // Segnale (dBm + barre)
    if (sim.signalDbm != null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Segnale", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.4f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SignalBars(dbm = sim.signalDbm, modifier = Modifier.height(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("${sim.signalDbm} dBm", style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        MobileDetailDivider()
    }

    // Banda
    if (!sim.bands.isNullOrEmpty()) {
        val bandLabels = sim.bands.map { MobileNetworkMonitor.bandDisplayName(it) }
        MobileDetailRow("Banda", bandLabels.joinToString(", "))
        MobileDetailDivider()
    }

    // Cella (mostrata solo se contiene dati utili)
    val cellLabel = sim.cellId?.takeIf { it.any(Char::isDigit) && !it.contains("?") } ?: "N/D"
    MobileDetailRow("Cella", cellLabel)

    // ICCID / Card ID (sempre visibili)
    if (sim.iccid != null) {
        MobileDetailDivider()
        MobileDetailRow("ICCID", "···${sim.iccid.takeLast(4)}")
    } else if (sim.cardId != null && sim.cardId >= 0) {
        MobileDetailDivider()
        MobileDetailRow("Card ID", "#${sim.cardId}")
    }

    // Numero
    if (sim.phoneNumber != null) {
        MobileDetailDivider()
        MobileDetailRow("Numero", sim.phoneNumber)
    }
}

// ---- Signal bars ----

@Composable
private fun SignalBars(dbm: Int, modifier: Modifier = Modifier) {
    val level = when {
        dbm >= -50 -> 4
        dbm >= -65 -> 3
        dbm >= -80 -> 2
        dbm >= -95 -> 1
        else -> 0
    }

    val activeColor = Color(0xFF4CAF50) // verde
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)

    Canvas(modifier = modifier.width(36.dp)) {
        val barWidth = size.width / 5f
        val maxHeight = size.height
        val spacing = barWidth * 0.3f

        for (i in 0 until 4) {
            val barHeight = maxHeight * ((i + 1) / 4f)
            val x = i * (barWidth + spacing)
            val y = maxHeight - barHeight
            val color = if (i < level) activeColor else inactiveColor

            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = androidx.compose.ui.geometry.Size(barWidth * 0.8f, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f)
            )
        }
    }
}

// ---- Stessa MobileDetailRow di prima ----

@Composable
private fun MobileDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.6f))
    }
}

@Composable
private fun MobileDetailDivider() {
    Spacer(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(0.5.dp))
}

@Composable
private fun HorizontalDividerStyled() {
    Spacer(modifier = Modifier.fillMaxWidth().height(0.5.dp))
}
