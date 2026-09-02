package com.seeker.app.ui.cellscanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seeker.app.core.model.CellTowerInfo
import com.seeker.app.ui.components.WifiCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CellScannerScreen(
    onBack: () -> Unit,
    viewModel: CellScannerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text("Scanner Celle", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                }
            },
            actions = {
                IconButton(onClick = { viewModel.scanCells() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Scansiona")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            // Stato
            if (uiState.isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                Text("Scansione celle in corso…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Errore
            uiState.error?.let { error ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(error, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp))
                }
            }

            // Info ultima scansione
            uiState.lastScanTime?.let { time ->
                val count = uiState.towers.size
                Text(
                    "$count celle rilevate • ${android.text.format.DateFormat.format("HH:mm:ss", time)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // Lista celle
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (uiState.towers.isEmpty() && !uiState.isScanning && uiState.error == null) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            Text("Nessuna cella rilevata", style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                items(uiState.towers, key = { "${it.ci}-${it.technology}" }) { tower ->
                    CellTowerCard(tower = tower)
                }
            }
        }
    }
}

@Composable
private fun CellTowerCard(tower: CellTowerInfo) {
    WifiCard {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            // Header: tecnologia + operatore
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Icona tecnologia
                    val iconColor = when (tower.technology) {
                        "5G" -> MaterialTheme.colorScheme.tertiary
                        "LTE" -> MaterialTheme.colorScheme.primary
                        "3G" -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(
                        Icons.Default.SignalCellularAlt, contentDescription = null,
                        tint = iconColor, modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tower.technology,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = iconColor
                    )
                    if (tower.isRegistered) {
                        Spacer(Modifier.width(6.dp))
                        SuggestionChip(
                            onClick = {},
                            label = { Text("Connesso", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(24.dp)
                        )
                    }
                }

                // Segnale
                if (tower.signalDbm != null) {
                    Text(
                        "${tower.signalDbm} dBm",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = signalColor(tower.signalDbm)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Operatore
            if (tower.operatorName != null) {
                Row {
                    Text("Operatore: ", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(tower.operatorName, style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium)
                }
            }

            // Banda
            if (tower.bandName != null) {
                Row {
                    Text("Banda: ", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(tower.bandName, style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium)
                }
            }

            // Cell ID + TAC
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row {
                    Text("Cell: ", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${tower.ci}", style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (tower.tac > 0) {
                    Row {
                        Text("TAC: ", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${tower.tac}", style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // PCI
            if (tower.pci != null && tower.pci >= 0) {
                Row {
                    Text("PCI: ", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${tower.pci}", style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                }
            }

            // MCC-MNC
            Row {
                Text("MCC-MNC: ", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${tower.mcc}-${tower.mnc}", style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun signalColor(dbm: Int): Color = when {
    dbm >= -50 -> MaterialTheme.colorScheme.primary
    dbm >= -65 -> Color(0xFF8BC34A) // verde chiaro
    dbm >= -80 -> Color(0xFFFFC107) // giallo
    dbm >= -95 -> Color(0xFFFF9800) // arancione
    else -> MaterialTheme.colorScheme.error
}
