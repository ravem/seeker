package com.seeker.app.ui.cellscanner

import android.content.Context
import android.os.Build
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seeker.app.core.model.CellTowerInfo
import com.seeker.app.data.telephony.MobileNetworkMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "SeekerCellScan"

data class CellScannerUiState(
    val towers: List<CellTowerInfo> = emptyList(),
    val isScanning: Boolean = false,
    val error: String? = null,
    val lastScanTime: Long? = null
)

@HiltViewModel
class CellScannerViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(CellScannerUiState())
    val uiState: StateFlow<CellScannerUiState> = _uiState.asStateFlow()

    private var pollingJob: kotlinx.coroutines.Job? = null

    init {
        scanCells()
        startPolling()
    }

    fun scanCells() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isScanning = true, error = null) }

            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            if (tm == null) {
                _uiState.update { it.copy(isScanning = false, error = "Servizio telefono non disponibile") }
                return@launch
            }

            try {
                val cellInfos = tm.allCellInfo ?: emptyList()
                val towers = cellInfos.mapNotNull { info ->
                    try {
                        cellInfoToTower(info, tm)
                    } catch (e: Exception) {
                        Log.w(TAG, "Errore parsing cella", e)
                        null
                    }
                }.distinctBy { it.ci to it.technology } // evita duplicati
                    .sortedByDescending { it.signalDbm ?: Int.MIN_VALUE }

                _uiState.update {
                    it.copy(
                        towers = towers,
                        isScanning = false,
                        lastScanTime = System.currentTimeMillis(),
                        error = if (towers.isEmpty()) "Nessuna cella rilevata" else null
                    )
                }
            } catch (e: SecurityException) {
                _uiState.update {
                    it.copy(isScanning = false, error = "Permesso negato: serve il permesso di accesso alla posizione")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Errore scansione celle", e)
                _uiState.update { it.copy(isScanning = false, error = "Errore: ${e.message}") }
            }
        }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(5000) // refresh ogni 5 secondi
                scanCells()
            }
        }
    }

    private fun cellInfoToTower(info: android.telephony.CellInfo, tm: TelephonyManager): CellTowerInfo? {
        return when (info) {
            is CellInfoLte -> {
                val cid = info.cellIdentity
                CellTowerInfo(
                    ci = cid.ci.toLong(),
                    tac = cid.tac,
                    mcc = cid.mcc,
                    mnc = cid.mnc,
                    operatorName = resolveOperator(cid.mcc, cid.mnc, tm),
                    technology = "LTE",
                    bandNumber = if (Build.VERSION.SDK_INT >= 30) cid.bands?.firstOrNull() else null,
                    bandName = if (Build.VERSION.SDK_INT >= 30 && cid.bands?.isNotEmpty() == true)
                        MobileNetworkMonitor.bandDisplayName(cid.bands.first()) else null,
                    frequencyMhz = null, // non direttamente disponibile da CellIdentityLte
                    signalDbm = info.cellSignalStrength.dbm,
                    isRegistered = info.isRegistered,
                    pci = cid.pci
                )
            }
            is CellInfoNr -> {
                if (Build.VERSION.SDK_INT >= 29) {
                    val cid = info.cellIdentity as? android.telephony.CellIdentityNr ?: return null
                    CellTowerInfo(
                        ci = cid.nci,
                        tac = cid.tac,
                        mcc = cid.mccString?.toIntOrNull() ?: 0,
                        mnc = cid.mncString?.toIntOrNull() ?: 0,
                        operatorName = resolveOperator(
                            cid.mccString?.toIntOrNull() ?: 0,
                            cid.mncString?.toIntOrNull() ?: 0,
                            tm
                        ),
                        technology = "5G",
                        bandNumber = null, // NR bands non disponibili direttamente
                        bandName = null,
                        frequencyMhz = null,
                        signalDbm = info.cellSignalStrength.dbm,
                        isRegistered = info.isRegistered,
                        pci = cid.pci
                    )
                } else null
            }
            is CellInfoWcdma -> {
                val cid = info.cellIdentity
                CellTowerInfo(
                    ci = cid.cid.toLong(),
                    tac = cid.lac,
                    mcc = cid.mcc,
                    mnc = cid.mnc,
                    operatorName = resolveOperator(cid.mcc, cid.mnc, tm),
                    technology = "3G",
                    signalDbm = info.cellSignalStrength.dbm,
                    isRegistered = info.isRegistered,
                    pci = null
                )
            }
            is CellInfoGsm -> {
                val cid = info.cellIdentity
                CellTowerInfo(
                    ci = cid.cid.toLong(),
                    tac = cid.lac,
                    mcc = cid.mcc,
                    mnc = cid.mnc,
                    operatorName = resolveOperator(cid.mcc, cid.mnc, tm),
                    technology = "GSM",
                    signalDbm = info.cellSignalStrength.dbm,
                    isRegistered = info.isRegistered,
                    pci = null
                )
            }
            else -> null
        }
    }

    /**
     * Risolve il nome operatore da MCC+MNC, con fallback al SIM operator name.
     */
    private fun resolveOperator(mcc: Int, mnc: Int, tm: TelephonyManager): String? {
        if (mcc <= 0 || mnc < 0) return null
        val key = "$mcc-$mnc"
        val known = KNOWN_OPERATORS[key]
        if (known != null) return known
        // Fallback: usa il nome dell'operatore della SIM se MCC/MNC coincidono
        return try {
            val simOp = tm.simOperator ?: ""
            if (simOp == key) tm.simOperatorName else null
        } catch (_: Exception) { null }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
    }

    companion object {
        /** Mappa MCC-MNC → nome operatore (Italia e principali EU). */
        private val KNOWN_OPERATORS = mapOf(
            // Italia
            "222-01" to "TIM",
            "222-10" to "TIM",
            "222-02" to "Vodafone",
            "222-05" to "Vodafone",
            "222-77" to "Vodafone",
            "222-88" to "Wind Tre",
            "222-38" to "Wind Tre",
            "222-99" to "Wind Tre",
            "222-07" to "CoopVoce (Wind)",
            "222-08" to "Fastweb",
            "222-43" to "Iliad",
            "222-50" to "Iliad",
            "222-04" to "Vodafone (Tiscali)",
            "222-30" to "RFI (Rete Ferroviaria)",
            // San Marino
            "292-01" to "San Marino Telecom",
            // Svizzera (confine)
            "228-01" to "Swisscom",
            "228-02" to "Sunrise",
            "228-03" to "Salt"
        )
    }
}

private fun <T> MutableStateFlow<T>.update(block: (T) -> T) {
    value = block(value)
}
