package com.seeker.app.data.telephony

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.telephony.*
import android.util.Log
import java.net.Inet4Address
import com.seeker.app.core.model.MobileNetworkInfo
import com.seeker.app.core.model.MobileNetworksState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SeekerMobile"

@Singleton
class MobileNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /**
     * Ottiene lo stato di tutte le SIM attive.
     * Su API 30+ usa [SubscriptionManager] per enumerare le subscription.
     */
    fun getMobileNetworks(): MobileNetworksState {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return MobileNetworksState()

        if (Build.VERSION.SDK_INT < 30) {
            // Fallback pre-30: solo SIM predefinita
            val sim = getNetworkInfo(tm, simSlot = 0)
            return MobileNetworksState(sim1 = sim)
        }

        return try {
            val subsManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subs = subsManager?.activeSubscriptionInfoList ?: emptyList()
            if (subs.isEmpty()) {
                // Nessuna subscription attiva, prova fallback
                val sim = getNetworkInfo(tm, simSlot = 0)
                return MobileNetworksState(sim1 = sim)
            }

            // Ordina per slot: SIM fisica (slot 0) poi eSIM (slot 1)
            // Su SubscriptionInfo: simSlotIndex indica lo slot fisico
            val sorted = subs.sortedBy { it.simSlotIndex }

            val sim1Info = getNetworkInfoForSub(sorted.getOrNull(0), tm)
            val sim2Info = getNetworkInfoForSub(sorted.getOrNull(1), tm)

            MobileNetworksState(
                sim1 = sim1Info,
                sim2 = sim2Info
            )
        } catch (e: Exception) {
            Log.w(TAG, "Dual SIM enumeration failed", e)
            val sim = getNetworkInfo(tm, simSlot = 0)
            MobileNetworksState(sim1 = sim)
        }
    }

    /**
     * Ottiene [MobileNetworkInfo] per una subscription specifica.
     */
    private fun getNetworkInfoForSub(sub: SubscriptionInfo?, defaultTm: TelephonyManager): MobileNetworkInfo? {
        if (sub == null) return null

        val subId = sub.subscriptionId
        val simSlot = sub.simSlotIndex

        // Crea TelephonyManager per questa subscription
        val tm = if (Build.VERSION.SDK_INT >= 30) {
            defaultTm.createForSubscriptionId(subId)
        } else defaultTm

        val info = getNetworkInfo(tm, simSlot = simSlot) ?: return null

        // Arricchisce con dati della subscription
        return info.copy(
            iccid = try { sub.iccId?.takeIf { it.isNotBlank() } } catch (_: Exception) { null },
            carrierName = runCatching { sub.carrierName?.toString()?.takeIf { it.isNotBlank() } }.getOrNull() ?: info.carrierName,
            cardId = try { if (Build.VERSION.SDK_INT >= 30) sub.cardId else null } catch (_: Exception) { null },
            isEmbedded = try { if (Build.VERSION.SDK_INT >= 30) sub.isEmbedded else false } catch (_: Exception) { false },
            subscriptionId = subId
        )
    }

    /**
     * Legge le info di rete per un dato [TelephonyManager] (legato a una SIM specifica).
     */
    /**
     * Legge le info di rete per un dato [TelephonyManager] (legato a una SIM specifica).
     *
     * [allCellInfo] funziona a livello modem e restituisce celle visibili
     * anche senza dati attivi. Solo [dataNetworkType] e l'IP richiedono
     * una connessione dati attiva.
     */
    private fun getNetworkInfo(tm: TelephonyManager, simSlot: Int): MobileNetworkInfo? {
        try {
            val carrierName = try { tm.simOperatorName?.takeIf { it.isNotBlank() } } catch (e: Exception) { Log.w(TAG,"carrierName",e); null }
            val dataConnected = try { tm.dataState == TelephonyManager.DATA_CONNECTED } catch (e: Exception) { false }

            // Network type: prima da dataNetworkType (solo se dati attivi),
            // poi fallback via CellInfo (funziona sempre)
            var networkType: String? = null
            var rawNetworkType = TelephonyManager.NETWORK_TYPE_UNKNOWN
            if (dataConnected) {
                try {
                    rawNetworkType = tm.dataNetworkType
                    networkType = getNetworkTypeString(rawNetworkType)
                } catch (e: SecurityException) {
                    try {
                        @Suppress("DEPRECATION")
                        rawNetworkType = tm.networkType
                        networkType = getNetworkTypeString(rawNetworkType)
                    } catch (e2: Exception) {
                        Log.w(TAG,"networkType fallback failed", e2)
                    }
                }
            }
            // Fallback CellInfo sempre disponibile (funziona anche senza dati)
            if (networkType == null) {
                networkType = getNetworkTypeFromCellInfo(tm)
            }
            // Raffina solo se dati attivi (usa rawNetworkType valido)
            if (networkType != null && dataConnected) {
                val refinedType = refineNetworkType(tm, rawNetworkType, networkType)
                if (refinedType != null) networkType = refinedType
            }

            // Cella, segnale, bande: funzionano via modem anche senza dati
            val signalDbm = try { getSignalDbm(tm) } catch (e: Exception) { Log.w(TAG,"signalDbm",e); null }
            val cellId = try { getCellId(tm) } catch (e: Exception) { Log.w(TAG,"cellId",e); null }
            val bands = try { getActiveBands(tm) } catch (e: Exception) { Log.w(TAG,"bands",e); null }

            // IP solo se dati attivi
            val mobileIp = if (dataConnected) getMobileIp() else null

            if (carrierName == null && networkType == null && signalDbm == null) {
                Log.d(TAG, "Nessun dato mobile disponibile (slot $simSlot)")
                return null
            }

            return MobileNetworkInfo(
                simSlot = simSlot,
                carrierName = carrierName,
                networkType = networkType,
                signalDbm = signalDbm,
                signalLevel = null,
                cellId = cellId,
                bands = bands,
                ipAddress = mobileIp,
                isConnected = dataConnected
            )
        } catch (e: Exception) {
            Log.e(TAG, "getNetworkInfo error (slot $simSlot)", e)
            return null
        }
    }

    // ---- IP mobile ----

    /** Ottiene l'indirizzo IP della rete mobile (se disponibile). */
    private fun getMobileIp(): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
            if (Build.VERSION.SDK_INT < 23) return null
            val networks = cm.allNetworks ?: return null
            for (network in networks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) continue
                val lp = cm.getLinkProperties(network) ?: continue
                for (la in lp.linkAddresses) {
                    if (la.address is Inet4Address) {
                        val ip = la.address.hostAddress
                        if (ip != null && !ip.startsWith("0.") && !ip.startsWith("127.")) {
                            return ip
                        }
                    }
                }
            }
            null
        } catch (_: Exception) { null }
    }

    // ---- Network type string ----

    private fun getNetworkTypeString(networkType: Int): String? = when (networkType) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G"
        TelephonyManager.NETWORK_TYPE_HSPAP -> "HSPA+"
        TelephonyManager.NETWORK_TYPE_HSPA -> "HSPA"
        TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
        TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE (2.75G)"
        TelephonyManager.NETWORK_TYPE_GPRS -> "GPRS (2.5G)"
        else -> null
    }

    // ---- Segnale ----

    private fun getSignalDbm(tm: TelephonyManager): Int? {
        return try {
            val ss = tm.signalStrength ?: return null
            if (Build.VERSION.SDK_INT >= 23) {
                ss.getCellSignalStrengths().firstOrNull()?.dbm
            } else {
                @Suppress("DEPRECATION")
                ss.gsmSignalStrength?.let { -113 + 2 * it }
            }
        } catch (_: Exception) { null }
    }

    // ---- Cella ----

    @Suppress("NewApi")
    private fun getCellId(tm: TelephonyManager): String? {
        return try {
            val cellInfos = tm.allCellInfo ?: return null
            val info = cellInfos.firstOrNull() ?: return null
            when (info) {
                is CellInfoLte -> {
                    val cid = info.cellIdentity
                    val mcc = if (cid.mcc in 1..999) cid.mcc.toString() else "?"
                    val mnc = if (cid.mnc in 0..999) cid.mnc.toString() else "?"
                    "LTE: $mcc-$mnc-${cid.tac}-${cid.ci}"
                }
                is CellInfoNr -> {
                    if (Build.VERSION.SDK_INT >= 29) {
                        val cellIdentity = info.cellIdentity
                        if (cellIdentity is android.telephony.CellIdentityNr) {
                            val mcc = cellIdentity.mccString?.takeIf { it.isNotBlank() && it != "0" } ?: "?"
                            val mnc = cellIdentity.mncString?.takeIf { it.isNotBlank() && it != "0" } ?: "?"
                            val tac = when (cellIdentity.tac) {
                                0, Int.MAX_VALUE -> "?"
                                else -> cellIdentity.tac.toString()
                            }
                            val nci = when (cellIdentity.nci) {
                                0L, Long.MAX_VALUE -> "?"
                                else -> cellIdentity.nci.toString()
                            }
                            "5G: $mcc-$mnc-$tac-$nci"
                        } else null
                    } else null
                }
                is CellInfoWcdma -> {
                    val cid = info.cellIdentity
                    val mcc = if (cid.mcc in 1..999) cid.mcc.toString() else "?"
                    val mnc = if (cid.mnc in 0..999) cid.mnc.toString() else "?"
                    "WCDMA: $mcc-$mnc-${cid.lac}-${cid.cid}"
                }
                is CellInfoGsm -> {
                    val cid = info.cellIdentity
                    val mcc = if (cid.mcc in 1..999) cid.mcc.toString() else "?"
                    val mnc = if (cid.mnc in 0..999) cid.mnc.toString() else "?"
                    "GSM: $mcc-$mnc-${cid.lac}-${cid.cid}"
                }
                else -> null
            }
        } catch (_: Exception) { null }
    }

    // ---- Bande ----

    /**
     * Estrae la lista dei numeri di banda LTE/NR attivi.
     * Su API 30+: [CellIdentityLte.bands] per bande LTE.
     */
    private fun getActiveBands(tm: TelephonyManager): List<Int>? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            val cellInfos = tm.allCellInfo ?: return null
            val allBands = mutableListOf<Int>()

            for (ci in cellInfos) {
                when (ci) {
                    is CellInfoLte -> {
                        val bands = ci.cellIdentity.bands
                        if (bands != null) allBands.addAll(bands.toList())
                    }
                    is CellInfoNr -> {
                        // CellIdentityNr non ha bands in tutte le versioni
                        // Prova ad accedere via reflection se disponibile
                    }
                    else -> {}
                }
            }

            allBands.ifEmpty { null }
        } catch (_: Exception) { null }
    }

    companion object {
        /**
         * Mappa numero banda LTE/NR → nome leggibile.
         * Usata in UI per mostrare "Band 20 (800 MHz)".
         */
        fun bandDisplayName(band: Int): String {
            val freq = bandFrequencyMhz(band)
            return if (freq != null) "Band $band ($freq MHz)" else "Band $band"
        }

        /**
         * Frequenza approssimativa per banda LTE (E-UTRA) e NR.
         */
        fun bandFrequencyMhz(band: Int): Int? = when (band) {
            // LTE (E-UTRA)
            1 -> 2100; 2 -> 1900; 3 -> 1800; 4 -> 1700; 5 -> 850; 7 -> 2600
            8 -> 900; 12 -> 700; 13 -> 700; 14 -> 700; 17 -> 700; 18 -> 850
            19 -> 850; 20 -> 800; 25 -> 1900; 26 -> 850; 28 -> 700; 29 -> 700
            30 -> 2300; 32 -> 1500; 34 -> 2000; 38 -> 2600; 39 -> 1900
            40 -> 2300; 41 -> 2500; 42 -> 3500; 43 -> 3700; 46 -> 5200
            48 -> 3500; 66 -> 1700; 71 -> 600; 85 -> 700
            // NR
            257 -> 28000; 258 -> 26000; 260 -> 39000; 261 -> 28000
            // NR FR1
            in 1..255 -> {
                when (band) {
                    n78 -> 3500; n77 -> 3700; n79 -> 4700
                    n41 -> 2500; n28 -> 700; n1 -> 2100
                    n3 -> 1800; n5 -> 850; n7 -> 2600; n8 -> 900
                    n20 -> 800; n38 -> 2600; n40 -> 2300
                    n71 -> 600; n66 -> 1700; n25 -> 1900
                    else -> null
                }
            }
            else -> null
        }

        // NR band costanti (non presenti in tutte le API)
        private const val n1 = 1; private const val n3 = 3; private const val n5 = 5
        private const val n7 = 7; private const val n8 = 8; private const val n20 = 20
        private const val n25 = 25; private const val n28 = 28; private const val n38 = 38
        private const val n40 = 40; private const val n41 = 41; private const val n66 = 66
        private const val n71 = 71; private const val n77 = 77; private const val n78 = 78
        private const val n79 = 79
    }

    // ---- Fallback da CellInfo ----

    private fun getNetworkTypeFromCellInfo(tm: TelephonyManager): String? {
        return try {
            val cellInfos = tm.allCellInfo ?: return null
            val info = cellInfos.firstOrNull() ?: return null
            when (info) {
                is CellInfoLte -> "4G"
                is CellInfoNr -> "5G"
                is CellInfoWcdma -> "3G"
                is CellInfoGsm -> "GSM"
                else -> null
            }
        } catch (_: Exception) { null }
    }

    // ---- Refine network type (4G+, 5G NSA) ----

    private fun refineNetworkType(tm: TelephonyManager, rawType: Int, currentLabel: String?): String? {
        if (rawType == TelephonyManager.NETWORK_TYPE_NR) return null
        if (rawType != TelephonyManager.NETWORK_TYPE_LTE) return null

        return try {
            val cellInfos = tm.allCellInfo ?: return null
            var lteInfo: CellInfoLte? = null
            var hasNrCell = false

            for (ci in cellInfos) {
                when (ci) {
                    is CellInfoLte -> {
                        if (ci.isRegistered) lteInfo = ci
                        if (lteInfo == null) lteInfo = ci
                    }
                    is CellInfoNr -> {
                        if (ci.isRegistered) hasNrCell = true
                    }
                    else -> {}
                }
            }

            val lte = lteInfo ?: return null

            // 5G NSA
            if (hasNrCell) return "5G"

            // 4G+ (carrier aggregation)
            if (Build.VERSION.SDK_INT >= 30) {
                val bandCount = try { lte.cellIdentity.bands?.size ?: 0 } catch (_: Exception) { 0 }
                if (bandCount > 1) return "4G+"
            }

            val ssCount = try { tm.signalStrength?.getCellSignalStrengths()?.size ?: 0 } catch (_: Exception) { 0 }
            if (ssCount > 1) return "4G+"

            null
        } catch (_: Exception) { null }
    }
}
