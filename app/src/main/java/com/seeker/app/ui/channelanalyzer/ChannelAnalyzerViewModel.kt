package com.seeker.app.ui.channelanalyzer

import android.content.Context
import android.net.wifi.WifiManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChannelInfo(
    val channel: Int,
    val count: Int,
    val isCurrentChannel: Boolean = false,
    val band: String           // "2.4 GHz", "5 GHz" o "6 GHz"
)

data class ChannelAnalyzerUiState(
    val channels24: List<ChannelInfo> = emptyList(),
    val channels5: List<ChannelInfo> = emptyList(),
    val channels6: List<ChannelInfo> = emptyList(),
    val currentChannel24: Int? = null,
    val currentChannel5: Int? = null,
    val currentChannel6: Int? = null,
    val bestChannel24: Int? = null,
    val bestChannel5: Int? = null,
    val bestChannel6: Int? = null,
    val currentSsid: String? = null,
    val totalNetworks: Int = 0,
    val isScanning: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ChannelAnalyzerViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelAnalyzerUiState())
    val uiState: StateFlow<ChannelAnalyzerUiState> = _uiState.asStateFlow()

    private val wifiManager: WifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    init {
        scan()
    }

    fun scan() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isScanning = true, error = null) }

            try {
                wifiManager.startScan()
                delay(800)
                val results = wifiManager.scanResults ?: emptyList()

                if (results.isEmpty()) {
                    _uiState.update { it.copy(isScanning = false, error = "Nessuna rete rilevata") }
                    return@launch
                }

                // Raggruppa per canale
                val channelCounts = mutableMapOf<Int, Int>()
                for (r in results) {
                    val ch = frequencyToChannel(r.frequency) ?: continue
                    channelCounts[ch] = (channelCounts[ch] ?: 0) + 1
                }

                // Canale corrente
                val connInfo = wifiManager.connectionInfo
                val currentFreq = connInfo?.frequency ?: 0
                val currentCh = frequencyToChannel(currentFreq)
                val ssid = connInfo?.ssid?.removeSurrounding("\"")

                // Separa 2.4, 5 e 6 GHz
                val ch24 = mutableListOf<ChannelInfo>()
                val ch5 = mutableListOf<ChannelInfo>()
                val ch6 = mutableListOf<ChannelInfo>()

                for ((ch, count) in channelCounts.entries.sortedBy { it.key }) {
                    val band = when {
                        ch <= 14 -> "2.4 GHz"
                        ch <= 255 -> "5 GHz"
                        else -> "6 GHz"
                    }
                    val info = ChannelInfo(
                        channel = ch,
                        count = count,
                        isCurrentChannel = ch == currentCh,
                        band = band
                    )
                    when {
                        ch <= 14 -> ch24.add(info)
                        ch <= 255 -> ch5.add(info)
                        else -> ch6.add(info)
                    }
                }

                // Miglior canale (meno congestionato)
                val best24 = ch24.minByOrNull { it.count }?.channel
                val best5 = ch5.minByOrNull { it.count }?.channel
                val best6 = ch6.minByOrNull { it.count }?.channel

                _uiState.update {
                    it.copy(
                        channels24 = ch24,
                        channels5 = ch5,
                        channels6 = ch6,
                        currentChannel24 = if (currentCh != null && currentCh <= 14) currentCh else null,
                        currentChannel5 = if (currentCh != null && currentCh in 32..255) currentCh else null,
                        currentChannel6 = if (currentCh != null && currentCh > 255) currentCh else null,
                        bestChannel24 = best24,
                        bestChannel5 = best5,
                        bestChannel6 = best6,
                        currentSsid = ssid,
                        totalNetworks = results.size,
                        isScanning = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isScanning = false, error = "Errore: ${e.message}") }
            }
        }
    }

    companion object {
        /** Converte frequenza MHz → numero canale WiFi. */
        fun frequencyToChannel(freqMhz: Int): Int? = when {
            // 2.4 GHz: canali 1-14
            freqMhz in 2412..2484 -> (freqMhz - 2412) / 5 + 1
            // 5 GHz: canali 32-177
            freqMhz in 5160..5885 -> (freqMhz - 5160) / 5 + 32
            // 6 GHz (WiFi 6E): canali 1-233 (numerazione UNII-5..8)
            // La formula standard: channel = (freq - 5950) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> null
        }
    }
}

private fun <T> MutableStateFlow<T>.update(block: (T) -> T) {
    value = block(value)
}
