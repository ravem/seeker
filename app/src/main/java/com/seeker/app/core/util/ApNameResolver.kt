package com.seeker.app.core.util

import android.util.Log
import com.seeker.app.data.meraki.MerakiApiClient
import com.seeker.app.data.meraki.MerakiResult
import com.seeker.app.data.network.HostnameResolver
import com.seeker.app.data.omada.OmadaApiClient
import com.seeker.app.data.omada.OmadaResult
import com.seeker.app.data.settings.SecurePreferences
import com.seeker.app.data.unifi.UniFiApiClient
import com.seeker.app.data.unifi.UniFiRepository
import com.seeker.app.data.unifi.UniFiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SeekerApName"

/**
 * Risolve il nome host dell'access point (AP) a cui siamo connessi.
 *
 * Strategie in ordine di priorità:
 * 1. Controller configurato (Meraki, UniFi, Omada):
 *    a. Match per BSSID/MAC (solo se non randomizzato da Android 14+)
 *    b. Match per client IP — chiede al controller "a quale AP è connesso questo IP?"
 *    c. Match per SSID (Meraki) — cerca AP che broadcastano l'SSID corrente
 * 2. Reverse DNS sul gateway IP (fallback)
 *
 * I risultati sono cachati per evitare chiamate API ridondanti.
 */
@Singleton
class ApNameResolver @Inject constructor(
    private val securePreferences: SecurePreferences,
    private val hostnameResolver: HostnameResolver
) {
    /** Cache: BSSID reale → AP name */
    private val cache = mutableMapOf<String, String>()
    /** Cache: gateway IP → reverse DNS name */
    private val reverseDnsCache = mutableMapOf<String, String>()
    /** Cache: IP client → AP name (da controller) */
    private val clientCache = mutableMapOf<String, String>()

    /**
     * Verifica se un BSSID è probabilmente randomizzato da Android 14+.
     * I MAC localmente amministrati (bit 1 del primo byte = 1) sono randomizzati.
     */
    private fun isRandomizedBssid(bssid: String): Boolean {
        if (bssid.isBlank() || bssid.length < 8) return false
        return try {
            val firstByte = bssid.substring(0, 2).toInt(16)
            (firstByte and 0x02) != 0  // bit 1 = 1 → localmente amministrato
        } catch (_: NumberFormatException) {
            false
        }
    }

    /**
     * Risolve il nome AP dato BSSID, SSID, gateway IP e IP del client.
     *
     * @param bssid MAC address dell'AP (es. "aa:bb:cc:dd:ee:ff") — può essere randomizzato
     * @param ssid Nome della rete WiFi (es. "OAPd-Mail")
     * @param gatewayIp IP del gateway (es. "192.168.1.1")
     * @param clientIp IP del dispositivo sulla LAN (es. "172.24.240.38")
     * @return nome host dell'AP, o null se non risolvibile
     */
    suspend fun resolve(
        bssid: String,
        ssid: String = "",
        gatewayIp: String = "0.0.0.0",
        clientIp: String = "0.0.0.0"
    ): String? = withContext(Dispatchers.IO) {
        val isBssidValid = bssid.isNotBlank() && bssid != "02:00:00:00:00:00"
        val isRandomized = if (isBssidValid) isRandomizedBssid(bssid) else false

        if (!isBssidValid) {
            Log.d(TAG, "BSSID non valido: '$bssid' — uso solo strategie basate su IP/SSID")
        } else if (isRandomized) {
            Log.d(TAG, "BSSID $bssid è randomizzato — uso strategie alternative")
        }

        // Cache hit per BSSID (solo se valido e non randomizzato)
        if (isBssidValid && !isRandomized) {
            cache[bssid]?.let {
                Log.d(TAG, "Cache hit per BSSID $bssid -> $it")
                return@withContext it
            }
        }

        // Cache hit per client IP (funziona SEMPRE, anche con BSSID non valido)
        if (clientIp.isNotBlank() && clientIp != "0.0.0.0") {
            clientCache[clientIp]?.let {
                Log.d(TAG, "Client cache hit per IP $clientIp -> $it")
                if (isBssidValid && !isRandomized) cache[bssid] = it
                return@withContext it
            }
        }

        // ── 1. Tenta controller ──
        val fromController = resolveFromController(bssid, ssid, clientIp, isRandomized || !isBssidValid)
        if (fromController != null) {
            Log.d(TAG, "Risolto da controller: $fromController")
            if (isBssidValid && !isRandomized) cache[bssid] = fromController
            return@withContext fromController
        }

        // ── 2. Fallback: reverse DNS sul gateway ──
        if (gatewayIp.isNotBlank() && gatewayIp != "0.0.0.0") {
            reverseDnsCache[gatewayIp]?.let {
                Log.d(TAG, "Reverse DNS cache hit per $gatewayIp -> $it")
                if (isBssidValid && !isRandomized) cache[bssid] = it
                return@withContext it
            }

            val reverseResult = hostnameResolver.resolveSingle(gatewayIp)
            if (reverseResult != null) {
                val name = reverseResult.dnsName
                Log.d(TAG, "Risolto da reverse DNS: $gatewayIp -> $name")
                reverseDnsCache[gatewayIp] = name
                if (isBssidValid && !isRandomized) cache[bssid] = name
                return@withContext name
            }
        }

        Log.d(TAG, "Nessuna risoluzione per BSSID $bssid, SSID $ssid, gateway $gatewayIp")
        null
    }

    /**
     * Tenta la risoluzione via controller configurati (Meraki, UniFi, Omada).
     * Strategie:
     * a. Match per MAC (se BSSID non randomizzato)
     * b. Match per client IP (più preciso, funziona sempre)
     * c. Match per SSID (fallback, solo Meraki)
     */
    private suspend fun resolveFromController(
        bssid: String,
        ssid: String,
        clientIp: String,
        isBssidRandomized: Boolean
    ): String? {
        val hasClientIp = clientIp.isNotBlank() && clientIp != "0.0.0.0"

        // Prova Meraki
        try {
            val apiKey = securePreferences.merakiApiKey.first()
            if (apiKey.isNotBlank()) {
                val meraki = MerakiApiClient(apiKey)

                // a. Match per MAC (solo se BSSID non randomizzato)
                if (!isBssidRandomized) {
                    val byMac = resolveFromMerakiByMac(meraki, bssid)
                    if (byMac != null) return byMac
                }

                // b. Match combinato: trova AP per SSID, poi verifica con client IP
                if (ssid.isNotBlank() && hasClientIp) {
                    val byCombined = resolveFromMerakiCombined(meraki, ssid, clientIp)
                    if (byCombined != null) {
                        clientCache[clientIp] = byCombined
                        Log.d(TAG, "Meraki: risolto per SSID+client: $byCombined")
                        return byCombined
                    }
                }

                // c. Match per SSID (fallback)
                if (ssid.isNotBlank()) {
                    val bySsid = resolveFromMerakiBySsid(meraki, ssid)
                    if (bySsid != null) {
                        Log.d(TAG, "Meraki: risolto per SSID '$ssid': $bySsid")
                        return bySsid
                    }
                }

                // d. Match per client IP (ultimo fallback)
                if (hasClientIp) {
                    val byClient = resolveFromMerakiByClient(meraki, clientIp)
                    if (byClient != null) {
                        clientCache[clientIp] = byClient
                        return byClient
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Meraki lookup failed", e)
        }

        // Prova UniFi
        try {
            val url = securePreferences.unifiUrl.first()
            if (url.isNotBlank()) {
                val username = securePreferences.unifiUsername.first()
                val password = securePreferences.unifiPassword.first()

                if (!isBssidRandomized) {
                    val byMac = resolveFromUnifiByMac(url, username, password, bssid)
                    if (byMac != null) return byMac
                }

                if (hasClientIp) {
                    val byClient = resolveFromUnifiByClient(url, username, password, clientIp)
                    if (byClient != null) {
                        clientCache[clientIp] = byClient
                        return byClient
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "UniFi lookup failed", e)
        }

        // Prova Omada
        try {
            val url = securePreferences.omadaUrl.first()
            if (url.isNotBlank()) {
                val username = securePreferences.omadaUsername.first()
                val password = securePreferences.omadaPassword.first()
                val authMode = securePreferences.omadaAuthMode.first()
                val appId = securePreferences.omadaAppId.first()
                val appSecret = securePreferences.omadaAppSecret.first()

                if (!isBssidRandomized) {
                    val byMac = resolveFromOmadaByMac(url, username, password, authMode, appId, appSecret, bssid)
                    if (byMac != null) return byMac
                }

                if (hasClientIp) {
                    val byClient = resolveFromOmadaByClient(url, username, password, authMode, appId, appSecret, clientIp)
                    if (byClient != null) {
                        clientCache[clientIp] = byClient
                        return byClient
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Omada lookup failed", e)
        }

        return null
    }

    // ═══════════════════════════════════════════════
    //  Meraki
    // ═══════════════════════════════════════════════

    private suspend fun resolveFromMerakiByMac(client: MerakiApiClient, bssid: String): String? {
        val normalizedBssid = bssid.uppercase().trim()
        val orgs = client.getOrganizations()
        if (orgs is MerakiResult.Error) return null
        for (org in (orgs as MerakiResult.Success).data) {
            val nets = client.getNetworks(org.id)
            if (nets is MerakiResult.Error) continue
            for (net in (nets as MerakiResult.Success).data) {
                val devs = client.getDevices(net.id)
                if (devs is MerakiResult.Error) continue
                for (device in (devs as MerakiResult.Success).data) {
                    if (device.mac?.uppercase()?.trim() == normalizedBssid) {
                        return device.name.ifBlank { device.model ?: device.serial }
                    }
                }
            }
        }
        return null
    }

    /**
     * Cerca il client IP tra tutti i client connessi agli AP Meraki.
     * Strategia più precisa perché usa l'IP del telefono per trovare l'AP.
     */
    private suspend fun resolveFromMerakiByClient(client: MerakiApiClient, clientIp: String): String? {
        Log.d(TAG, "Meraki: ricerca AP per client IP $clientIp")

        val orgs = client.getOrganizations()
        if (orgs is MerakiResult.Error) {
            Log.d(TAG, "Meraki: errore organizzazioni - ${(orgs as MerakiResult.Error).message}")
            return null
        }
        val orgList = (orgs as MerakiResult.Success).data
        if (orgList.isEmpty()) {
            Log.d(TAG, "Meraki: nessuna organizzazione trovata")
            return null
        }

        // Fase 1: Cerca il client in tutte le reti per ottenere hintSerial
        var hintSerial: String? = null
        var hintName: String? = null
        var hintNetId: String? = null

        for (org in orgList) {
            Log.d(TAG, "Meraki: controllo org '${org.name}'")
            val nets = client.getNetworks(org.id)
            if (nets is MerakiResult.Error) {
                Log.d(TAG, "Meraki: errore reti per org ${org.id}")
                continue
            }
            for (net in (nets as MerakiResult.Success).data) {
                val netClients = client.getNetworkClients(net.id)
                if (netClients is MerakiResult.Error) continue
                val matching = (netClients as MerakiResult.Success).data.firstOrNull { it.ip == clientIp }
                if (matching != null) {
                    hintSerial = matching.recentDeviceSerial
                    hintName = matching.recentDeviceName
                    hintNetId = net.id
                    Log.d(TAG, "Meraki: client $clientIp in rete '${net.name}'! hintSerial=$hintSerial hintName=$hintName")
                    break
                }
            }
            if (hintSerial != null) break
        }

        if (hintSerial == null) {
            Log.d(TAG, "Meraki: client $clientIp non trovato in nessuna rete")
            return null
        }

        // Fase 2: Verifica l'AP suggerito via getDeviceClients (Online, timespan=300)
        val verifyResult = client.getDeviceClients(hintSerial)
        if (verifyResult is MerakiResult.Success) {
            val found = (verifyResult as MerakiResult.Success).data.any { it.ip == clientIp }
            if (found) {
                Log.d(TAG, "Meraki: hintSerial $hintSerial CONFERMATO!")
                // Cerca il nome AP per serial
                for (org in orgList) {
                    val nets = client.getNetworks(org.id)
                    if (nets is MerakiResult.Error) continue
                    for (net in (nets as MerakiResult.Success).data) {
                        val devs = client.getDevices(net.id)
                        if (devs is MerakiResult.Error) continue
                        val ap = (devs as MerakiResult.Success).data.firstOrNull { it.serial == hintSerial }
                        if (ap != null) {
                            val name = ap.name.ifBlank { ap.model ?: ap.serial }
                            Log.d(TAG, "Meraki: AP CONFERMATO: $name")
                            return name
                        }
                    }
                }
                return hintName ?: hintSerial
            }
        }
        Log.d(TAG, "Meraki: hintSerial $hintSerial NON confermato — cerco tra tutti gli AP wireless")

        // Fase 3: Itera tutti gli AP wireless di TUTTE le reti con timespan=30
        for (org in orgList) {
            val nets = client.getNetworks(org.id)
            if (nets is MerakiResult.Error) continue
            for (net in (nets as MerakiResult.Success).data) {
                val devs = client.getDevices(net.id)
                if (devs is MerakiResult.Error) {
                    Log.d(TAG, "Meraki: getDevices fallito per net '${net.name}': ${(devs as MerakiResult.Error).message}")
                    continue
                }
                val allDevices = (devs as MerakiResult.Success).data
                val aps = allDevices.filter { it.model?.startsWith("MR") == true }
                Log.d(TAG, "Meraki: net '${net.name}' — ${allDevices.size} dispositivi totali, ${aps.size} AP wireless")
                if (aps.isEmpty()) continue
                for (device in aps) {
                    val devClients = client.getDeviceClients(device.serial)
                    if (devClients is MerakiResult.Error) {
                        Log.d(TAG, "Meraki: errore per ${device.name}: ${(devClients as MerakiResult.Error).message}")
                        continue
                    }
                    val found = (devClients as MerakiResult.Success).data.any { it.ip == clientIp }
                    if (found) {
                        val name = device.name.ifBlank { device.model ?: device.serial }
                        Log.d(TAG, "Meraki: AP TROVATO: $name (serial ${device.serial})")
                        return name
                    }
                }
            }
        }

        Log.d(TAG, "Meraki: client $clientIp non trovato su nessun AP")
        return null
    }

    /**
     * Cerca AP Meraki che broadcastano l'SSID specificato.
     */
    private suspend fun resolveFromMerakiBySsid(client: MerakiApiClient, ssid: String): String? {
        val normalizedSsid = ssid.trim().lowercase()
        Log.d(TAG, "Meraki: ricerca AP per SSID '$ssid'")

        val orgs = client.getOrganizations()
        if (orgs is MerakiResult.Error) return null
        for (org in (orgs as MerakiResult.Success).data) {
            val nets = client.getNetworks(org.id)
            if (nets is MerakiResult.Error) continue
            for (net in (nets as MerakiResult.Success).data) {
                Log.d(TAG, "Meraki: net '${net.name}' — controllo dispositivi (tipo: '${net.type}')")
                val devs = client.getDevices(net.id)
                if (devs is MerakiResult.Error) continue
                for (device in (devs as MerakiResult.Success).data) {
                    if (device.model?.startsWith("MR") != true) continue
                    val ws = client.getWirelessStatus(device.serial)
                    if (ws is MerakiResult.Error) {
                        Log.d(TAG, "Meraki: wireless status fallito per ${device.name}: ${(ws as MerakiResult.Error).message}")
                        continue
                    }
                    val bssList = (ws as MerakiResult.Success).data.basicServiceSets
                    Log.d(TAG, "Meraki: device ${device.name} SSIDs: ${bssList.map { "'" + it.ssid + "'" }}")

                    // Match flessibile: contiene (non esatto) — ssidName può differire dal broadcast
                    val matches = bssList.any { bss ->
                        val name = bss.ssid.trim().lowercase()
                        name == normalizedSsid || name.contains(normalizedSsid) || normalizedSsid.contains(name)
                    }
                    if (matches) {
                        Log.d(TAG, "Meraki: AP ${device.name} matcha SSID '$ssid'")
                        return device.name.ifBlank { device.model ?: device.serial }
                    }
                }
            }
        }
        Log.d(TAG, "Meraki: nessun AP trovato per SSID '$ssid'")
        return null
    }

    /**
     * Strategia combinata: trova tutti gli AP che broadcastano l'SSID,
     * poi verifica quale ha il client connesso via getDeviceClients.
     */
    private suspend fun resolveFromMerakiCombined(
        client: MerakiApiClient,
        ssid: String,
        clientIp: String
    ): String? {
        val normalizedSsid = ssid.trim().lowercase()
        Log.d(TAG, "Meraki: combined search SSID='$ssid' IP=$clientIp")

        // Fase 1: trova tutti i candidati AP per SSID
        data class Candidate(val serial: String, val name: String, val netId: String)
        val candidates = mutableListOf<Candidate>()

        val orgs = client.getOrganizations()
        if (orgs is MerakiResult.Error) return null
        for (org in (orgs as MerakiResult.Success).data) {
            val nets = client.getNetworks(org.id)
            if (nets is MerakiResult.Error) continue
            for (net in (nets as MerakiResult.Success).data) {
                val devs = client.getDevices(net.id)
                if (devs is MerakiResult.Error) continue
                for (device in (devs as MerakiResult.Success).data) {
                    if (device.model?.startsWith("MR") != true) continue
                    val ws = client.getWirelessStatus(device.serial)
                    if (ws is MerakiResult.Error) continue
                    val matches = (ws as MerakiResult.Success).data.basicServiceSets.any { bss ->
                        val n = bss.ssid.trim().lowercase()
                        n == normalizedSsid || n.contains(normalizedSsid) || normalizedSsid.contains(n)
                    }
                    if (matches) {
                        candidates.add(Candidate(device.serial, device.name.ifBlank { device.model ?: device.serial }, net.id))
                        Log.d(TAG, "Meraki: candidato per SSID '$ssid': ${device.name} (${device.serial})")
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            Log.d(TAG, "Meraki: nessun candidato per SSID '$ssid'")
            return null
        }

        Log.d(TAG, "Meraki: ${candidates.size} candidati per SSID '$ssid' — verifico client IP $clientIp")

        // Fase 2: per ogni candidato, verifica se il client è connesso
        for (candidate in candidates) {
            val devClients = client.getDeviceClients(candidate.serial)
            if (devClients is MerakiResult.Error) continue
            val found = (devClients as MerakiResult.Success).data.any { it.ip == clientIp }
            if (found) {
                Log.d(TAG, "Meraki: CONFERMATO! client su ${candidate.name} (${candidate.serial})")
                return candidate.name
            }
        }

        Log.d(TAG, "Meraki: nessun candidato confermato per client $clientIp")
        return null
    }

    // ═══════════════════════════════════════════════
    //  UniFi
    // ═══════════════════════════════════════════════

    private suspend fun resolveFromUnifiByMac(
        url: String,
        username: String,
        password: String,
        bssid: String
    ): String? {
        val client = UniFiApiClient(url, username, password)
        val repo = UniFiRepository(client)
        val normalizedBssid = bssid.uppercase().trim()

        val devices = repo.getDevices()
        if (devices is UniFiResult.Error) return null
        for (device in (devices as UniFiResult.Success).data) {
            if (device.mac?.uppercase()?.trim() == normalizedBssid) {
                return device.displayName.ifBlank { device.model ?: device.mac }
            }
        }
        return null
    }

    private suspend fun resolveFromUnifiByClient(
        url: String,
        username: String,
        password: String,
        clientIp: String
    ): String? {
        Log.d(TAG, "UniFi: ricerca AP per client IP $clientIp")
        val client = UniFiApiClient(url, username, password)
        val repo = UniFiRepository(client)

        // Ottiene tutti i client in una chiamata e cerca l'IP
        val allClients = repo.getClients()
        if (allClients is UniFiResult.Error) return null
        val matchingClient = (allClients as UniFiResult.Success).data.firstOrNull { it.ip == clientIp }
        if (matchingClient == null) {
            Log.d(TAG, "UniFi: client $clientIp non trovato tra i client connessi")
            return null
        }

        // Dal client trovato, prendiamo l'apMac per identificare l'AP
        val apMac = matchingClient.apMac ?: return null
        Log.d(TAG, "UniFi: client $clientIp connesso ad AP MAC $apMac")

        // Cerca il dispositivo per MAC
        val devices = repo.getDevices()
        if (devices is UniFiResult.Error) return null
        val device = (devices as UniFiResult.Success).data.firstOrNull {
            it.mac?.uppercase()?.trim() == apMac.uppercase().trim()
        }
        if (device != null) {
            Log.d(TAG, "UniFi: AP trovato: ${device.displayName}")
            return device.displayName.ifBlank { device.model ?: device.mac }
        }

        Log.d(TAG, "UniFi: AP con MAC $apMac non trovato tra i dispositivi")
        return null
    }

    // ═══════════════════════════════════════════════
    //  Omada
    // ═══════════════════════════════════════════════

    private suspend fun resolveFromOmadaByMac(
        url: String,
        username: String,
        password: String,
        authMode: String,
        appId: String,
        appSecret: String,
        bssid: String
    ): String? {
        val client = if (authMode == "openapi") {
            OmadaApiClient(url, authMode = "openapi", appId = appId, appSecret = appSecret)
        } else {
            OmadaApiClient(url, username, password)
        }
        val repo = com.seeker.app.data.omada.OmadaRepository(client)
        val normalizedBssid = bssid.uppercase().trim()

        val devices = repo.getDevices()
        if (devices is OmadaResult.Error) return null
        for (device in (devices as OmadaResult.Success).data) {
            if (device.mac?.uppercase()?.trim() == normalizedBssid) {
                return device.name?.ifBlank { device.model ?: device.mac } ?: device.model ?: device.mac
            }
        }
        return null
    }

    private suspend fun resolveFromOmadaByClient(
        url: String,
        username: String,
        password: String,
        authMode: String,
        appId: String,
        appSecret: String,
        clientIp: String
    ): String? {
        Log.d(TAG, "Omada: ricerca AP per client IP $clientIp")
        val client = if (authMode == "openapi") {
            OmadaApiClient(url, authMode = "openapi", appId = appId, appSecret = appSecret)
        } else {
            OmadaApiClient(url, username, password)
        }
        val repo = com.seeker.app.data.omada.OmadaRepository(client)

        // Ottiene tutti i client in una chiamata
        val allClients = repo.getClients()
        if (allClients is OmadaResult.Error) return null
        val matchingClient = (allClients as OmadaResult.Success).data.firstOrNull { it.ip == clientIp }
        if (matchingClient == null) {
            Log.d(TAG, "Omada: client $clientIp non trovato tra i client connessi")
            return null
        }

        // Dal client trovato, prendiamo il deviceId per identificare l'AP
        val deviceSerial = matchingClient.deviceId ?: return null
        Log.d(TAG, "Omada: client $clientIp connesso ad AP serial $deviceSerial")

        // Cerca il dispositivo per serial
        val devices = repo.getDevices()
        if (devices is OmadaResult.Error) return null
        val device = (devices as OmadaResult.Success).data.firstOrNull {
            it.serial?.uppercase()?.trim() == deviceSerial.uppercase().trim() ||
            it.mac?.uppercase()?.trim() == deviceSerial.uppercase().trim()
        }
        if (device != null) {
            Log.d(TAG, "Omada: AP trovato: ${device.name}")
            return device.name?.ifBlank { device.model ?: device.mac } ?: device.model ?: device.mac
        }

        Log.d(TAG, "Omada: AP serial $deviceSerial non trovato tra i dispositivi")
        return null
    }

    /** Svuota la cache. */
    fun clearCache() {
        cache.clear()
        reverseDnsCache.clear()
        clientCache.clear()
    }
}
