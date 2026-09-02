package com.seeker.app.core.model

/**
 * Info su una cella telefonica rilevata dallo scanner.
 */
data class CellTowerInfo(
    val ci: Long,                   // Cell Identity
    val tac: Int,                   // Tracking Area Code
    val mcc: Int,                   // Mobile Country Code
    val mnc: Int,                   // Mobile Network Code
    val operatorName: String? = null, // Nome operatore (risolto da MCC+MNC)
    val technology: String,         // "LTE", "NR", "WCDMA", "GSM"
    val bandNumber: Int? = null,    // Numero banda (es. 20, 3, n78)
    val bandName: String? = null,   // Nome banda (es. "Band 20 (800 MHz)")
    val frequencyMhz: Int? = null,  // Frequenza approssimativa
    val signalDbm: Int?,            // dBm
    val isRegistered: Boolean,       // Cella a cui siamo agganciati
    val pci: Int? = null            // Physical Cell ID (LTE) / Physical Cell Identity (NR)
)
