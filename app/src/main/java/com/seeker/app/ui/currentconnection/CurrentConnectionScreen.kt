package com.seeker.app.ui.currentconnection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seeker.app.ui.currentconnection.components.ConnectionHeaderCard
import com.seeker.app.ui.currentconnection.components.IpConfigCard
import com.seeker.app.ui.currentconnection.components.LatencyCard
import com.seeker.app.ui.currentconnection.components.MobileNetworkCard
import com.seeker.app.ui.currentconnection.components.SignalGaugeCard
import com.seeker.app.ui.currentconnection.components.SpeedTestCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentConnectionScreen(
    onSettings: () -> Unit = {},
    onCellScanner: () -> Unit = {},
    viewModel: CurrentConnectionViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text("Rete Attuale", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            },
            actions = {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Aggiorna")
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Impostazioni")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Text("Rilevamento connessione…", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                if (uiState.connectedNetwork != null) {
                    val network = uiState.connectedNetwork!!
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ConnectionHeaderCard(network = network)
                        if (network.isWifi) {
                            SignalGaugeCard(
                                network = network,
                                signalHistory = uiState.signalHistory
                            )
                        }
                        IpConfigCard(network = network)
                        LatencyCard(
                            gatewayMs = network.latencyGatewayMs,
                            internetMs = network.latencyInternetMs
                        )

                        // QR Code WiFi (solo per reti WiFi)
                        if (network.isWifi && network.ssid.isNotBlank()) {
                            WifiQrCodeCard(ssid = network.ssid)
                        }
                    }
                } else if (!uiState.isLoading) {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("⚡", style = MaterialTheme.typography.displayMedium)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = uiState.errorMessage ?: "Non sei connesso a nessuna rete WiFi",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Speed Test — sempre visibile (funziona anche su rete mobile)
                SpeedTestCard(
                    result = uiState.speedTestResult,
                    isTesting = uiState.isSpeedTesting,
                    showSpeedTest = uiState.showSpeedTest,
                    onToggle = { viewModel.toggleSpeedTest() },
                    onRunTest = { viewModel.runSpeedTest() }
                )

                // Rete Mobile (sempre visibile, anche senza Wi-Fi)
                MobileNetworkCard(mobileState = uiState.mobileNetworks)

                // Pulsante Scanner Celle
                Button(
                    onClick = onCellScanner,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Default.SignalCellularAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scanner Celle Telefoniche")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WifiQrCodeCard(ssid: String) {
    val context = androidx.compose.ui.platform.LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.QrCode, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Condividi WiFi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
            }

            Spacer(Modifier.height(12.dp))

            Text("Rete: $ssid", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).apply {
                            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Apri impostazioni WiFi")
            }

            Spacer(Modifier.height(8.dp))

            Text("Nelle impostazioni WiFi, tocca la rete connessa e seleziona \"Condividi\" per mostrare il QR code nativo di Android",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
