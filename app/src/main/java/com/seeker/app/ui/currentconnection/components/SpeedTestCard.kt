package com.seeker.app.ui.currentconnection.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.seeker.app.core.util.SpeedTestResult
import com.seeker.app.ui.components.CardHeader
import com.seeker.app.ui.components.WifiCard

@Composable
fun SpeedTestCard(
    result: SpeedTestResult?,
    isTesting: Boolean,
    showSpeedTest: Boolean,
    onToggle: () -> Unit,
    onRunTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    WifiCard(modifier = modifier.fillMaxWidth()) {
        CardHeader(
            icon = Icons.Default.Speed,
            title = "Speed Test",
            trailing = {
                TextButton(onClick = onToggle) {
                    Text(if (!showSpeedTest) "Mostra" else "Nascondi")
                }
            }
        )

        AnimatedVisibility(visible = showSpeedTest, enter = fadeIn(), exit = fadeOut()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                if (isTesting) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Test in corso…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (result != null && result.error == null) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpeedMetric(
                            label = "Download",
                            value = result.downloadMbps?.let { formatSpeed(it) } ?: "--",
                            unit = "Mbps",
                            modifier = Modifier.weight(1f)
                        )
                        SpeedMetric(
                            label = "Upload",
                            value = result.uploadMbps?.let { formatSpeed(it) } ?: "--",
                            unit = "Mbps",
                            modifier = Modifier.weight(1f)
                        )
                        SpeedMetric(
                            label = "Latenza",
                            value = result.latencyMs?.let { "$it" } ?: "--",
                            unit = "ms",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Server: ${result.server}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (result?.error != null) {
                    Text(
                        result.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onRunTest,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = MaterialTheme.shapes.large,
                    enabled = !isTesting
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Avvia Speed Test")
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedMetric(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = unit,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatSpeed(mbps: Double): String {
    return when {
        mbps >= 1000 -> String.format("%.0f", mbps)
        mbps >= 100 -> String.format("%.0f", mbps)
        mbps >= 10 -> String.format("%.1f", mbps)
        else -> String.format("%.2f", mbps)
    }
}
