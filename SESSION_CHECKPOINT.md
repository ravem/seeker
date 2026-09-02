# Seeker — Checkpoint di Sessione

> **Ultimo aggiornamento:** 29 Luglio 2025
> **Stato:** Build riuscita ✅ — App installata su Pixel 10 Pro

---

## ✅ Sessioni Precedenti (riepilogo)

- Progetto: Gradle KTS, Hilt, Compose, Material 3
- Modelli: ConnectedNetwork, AccessPoint, LanDevice, PortInfo, SnmpInfo, ControllerDevice, HeatmapData
- Utility: WifiUtils, NetworkUtils, OuiDatabase, LatencyMonitor, SpeedTest, ConnectionMonitor, HeatmapEngine
- Data: WifiScanner/WifiRepository, NetworkRepository, PingScanner, PortScanner, MdnsScanner, NetbiosScanner, SnmpScanner, MobileNetworkMonitor
- API: Meraki Dashboard API, UniFi Controller API, Omada Controller API (classic + cloud + Open API OAuth2)
- UI: Rete Attuale, Scanner Wi-Fi, Dispositivi, Controller Dashboard (con polling), Heatmap (WIP), Impostazioni, About, Integrazioni
- OUI: Database IEEE completo (~40K entry), cache JSON, aggiornamento periodico
- Sicurezza: EncryptedSharedPreferences (AES-256 GCM) per credenziali

---

## ✅ Completato (Sessione corrente — 29 Luglio)

### Tecnologia rete mobile leggibile
- `MobileNetworkMonitor.getNetworkTypeString()` ora etichette friendly: **4G, 4G+, 5G, 3G, HSPA+, EDGE (2.75G), GPRS (2.5G)**
- Rilevamento **4G+** (LTE-Advanced / carrier aggregation): bande multiple su `CellIdentityLte.bands` (API 30+) o multicarrier su `SignalStrength.getCellSignalStrengths()`
- Rilevamento **5G NSA**: cella NR registrata su LTE → mostra "5G"
- Fallback via `CellInfo` per dispositivi con `dataNetworkType` non mappato (es. Pixel 10 Pro)

### UI Rete Attuale — Tecnologia mobile visibile
- `MobileNetworkCard.kt`: nuova riga **"Tecnologia"** tra "Operatore" e "Segnale"

### Speed Test su rete mobile
- `CurrentConnectionScreen.kt`: `SpeedTestCard` spostata fuori dal blocco `connectedNetwork != null`
- Ora funziona anche quando si è solo su connessione dati mobile (4G/5G)

### Messaggio notifica WiFi
- Testo cambiato in **"Non sei connesso a nessuna rete WiFi"** (ViewModel + Screen fallback)

---

## 🔜 Da Fare / Backlog

### Prossime implementazioni (pianificate)

#### 1. Dual SIM completo
- Usare `SubscriptionManager` per enumerare subscription attive
- Ottenere `TelephonyManager` per ogni SIM con `createForSubscriptionId(subId)`
- Popolare sia `sim1` che `sim2` in `MobileNetworksState`

#### 2. Banda di frequenza mobile
- Estrarre bande da `CellIdentityLte.bands` (API 30+)
- Mappare numero banda a nome comune / frequenza (es. "Band 20 (800 MHz)", "n78 (3500 MHz)")
- Mostrare nella `MobileNetworkCard`

#### 3. Signal gauge per rete mobile
- Componente grafico con barre segnale (come `SignalGaugeCard` per WiFi)
- Collegato ai dati mobile in `CurrentConnectionViewModel`

#### 4. Cell scanner (celle telefoniche)
- Nuova schermata che elenca celle vicine (LTE/NR)
- Per ogni cella: operatore, banda, segnale, cell ID, tecnologia
- Ispirato a `WifiScannerScreen` ma per reti mobili

#### 5. Salvataggio heatmap Wi-Fi
- Completare serializzazione JSON sessioni heatmap
- Salvataggio/caricamento da file locale

### Backlog storico
- [ ] API polling: implementare chiamate effettive a Meraki/UniFi/Omada per stato dispositivi
- [ ] NetBIOS — test su rete con dispositivi Windows
- [ ] Tests (unitari e UI)
- [ ] Notifiche con stato scansione
- [ ] Export report rete (JSON/CSV)
- [ ] Salvataggio cronologia dispositivi
- [ ] Scansione porte personalizzabile (range configurabile dall'utente)

---

## 📐 Decisioni Architetturali

| Decisione | Scelta |
|-----------|--------|
| Min / Target SDK | 29 / 35 |
| Architettura | MVVM + Repository Pattern |
| DI | Hilt + KSP |
| UI | Jetpack Compose + Material 3 |
| Tema | DataStore + Dynamic Colors + System/Light/Dark |
| Grafici storici | Canvas Compose personalizzato |
| MAC discovery | `ip neigh` command (best-effort su Android 14+) |
| OUI | IEEE CSV ufficiale (~40K entry) + cache JSON + aggiornamento periodico |
| Port scanning | TCP Connect (1-1024) + UDP probe (11 porte) |
| SNMP | SNMP4J, v2c, community "public", 1.5s timeout |
| API Controller | Meraki / UniFi / Omada (classic + Open API OAuth2) |
| Lingua | Solo italiano |
| Sicurezza credenziali | EncryptedSharedPreferences AES-256 GCM + MasterKey KeyStore |
| Resilienza crittografia | Ricreazione automatica su `AEADBadTagException` |
| Rilevamento 4G+/5G | Bande multiple / cella NR su `allCellInfo` |
| Speed Test su mobile | Sempre visibile, indipendente da `connectedNetwork` |

---

## 📝 Per Riprendere

```bash
# Apri progetto in Android Studio
open /Users/paolostefani/Documents/AndroidStudioProjects/Seeker/

# Compila e installa
cd /Users/paolostefani/Documents/AndroidStudioProjects/Seeker/
export ANDROID_HOME=$HOME/Library/Android/sdk
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Files chiave modificati in questa sessione (29 Luglio)
- `data/telephony/MobileNetworkMonitor.kt` — Etichette friendly 4G/4G+/5G, carrier aggregation, fallback CellInfo, refineNetworkType
- `ui/currentconnection/components/MobileNetworkCard.kt` — Nuova riga "Tecnologia"
- `ui/currentconnection/CurrentConnectionScreen.kt` — SpeedTestCard fuori dal blocco WiFi
- `ui/currentconnection/CurrentConnectionViewModel.kt` — Messaggio errore aggiornato

## ✅ Completato (29 Luglio — seconda parte)

### Dual SIM + Banda + Signal Gauge
- Dual SIM completo via `SubscriptionManager` (API 30+)
- Banda frequenza LTE (es. "Band 20 (800 MHz)") da `CellIdentityLte.bands`
- Barre segnale mobile (SignalBars) nella MobileNetworkCard
- SIM senza dati mostra "Dati: Non attivi", senza IP/cella errati

### Cell Scanner
- Nuova schermata `CellScannerScreen` con lista celle vicine
- Per ogni cella: tecnologia, operatore, banda, segnale dBm, cell ID, TAC, PCI, MCC-MNC
- Accessibile da "Rete Attuale" con pulsante dedicato

### Heatmap — Salvataggio sessioni
- Serializzazione JSON con kotlinx.serialization
- Salvataggio in SharedPreferences
- Caricamento, eliminazione con conferma
- Dialog per personalizzare il nome prima del salvataggio
- Preselezione automatica della rete WiFi connessa

### Analizzatore Canali WiFi
- Nuova schermata `ChannelAnalyzerScreen`
- Barre proporzionali per ogni canale (2.4 / 5 / 6 GHz)
- Evidenzia canale corrente e migliore (meno congestionato)
- Accessibile da "Scanner Wi-Fi" con icona NetworkCheck
