package top.felipeschwartz.smartwifi.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.SystemClock

/** Retrato da conexão Wi-Fi atual. */
data class Connection(
    val ssid: String?,
    val bssid: String?,
    val band: Band,
    val frequencyMhz: Int,
    val rssiDbm: Int,
    val linkSpeedMbps: Int,
    val txSpeedMbps: Int,
    val rxSpeedMbps: Int,
    /** Estado da associação (COMPLETED = conectado de fato; ASSOCIATING/FOUR_WAY_HANDSHAKE = a meio caminho). */
    val state: String,
)

/** Uma rede vista na varredura. */
data class ScanEntry(
    val ssid: String,
    val bssid: String,
    val band: Band,
    val rssiDbm: Int,
    /** Há quantos ms o sistema viu esta rede pela última vez. */
    val ageMs: Long,
)

/** Por onde a internet está saindo e se o Android considera o Wi-Fi com internet funcionando. */
data class InternetState(
    /** "Wi-Fi", "dados móveis", "outra" ou "nenhuma". */
    val via: String,
    /** null = sem Wi-Fi conectado; true/false = o Android validou (ou não) a internet do Wi-Fi. */
    val wifiValidated: Boolean?,
)

class WifiMonitor(context: Context) {
    private val cm = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifi = context.applicationContext
        .getSystemService(Context.WIFI_SERVICE) as WifiManager

    /** Conexão atual, ou null se o Wi-Fi estiver desligado ou desconectado. */
    @Suppress("DEPRECATION")
    fun current(): Connection? {
        val info = try {
            wifi.connectionInfo
        } catch (e: SecurityException) {
            return null
        } ?: return null
        // networkId -1 = sem conexão
        if (info.networkId == -1 && info.rssi <= -127) return null
        val ssid = info.ssid
            ?.removeSurrounding("\"")
            ?.takeIf { it != WifiManager.UNKNOWN_SSID && it.isNotBlank() }
        return Connection(
            ssid = ssid,
            bssid = info.bssid?.takeIf { it != "02:00:00:00:00:00" },
            band = Band.fromFrequency(info.frequency),
            frequencyMhz = info.frequency,
            rssiDbm = info.rssi,
            linkSpeedMbps = info.linkSpeed,
            txSpeedMbps = info.txLinkSpeedMbps,
            rxSpeedMbps = info.rxLinkSpeedMbps,
            state = info.supplicantState?.name ?: "?",
        )
    }

    /** Rede padrão do aparelho (Wi-Fi ou dados móveis) e a validação do Wi-Fi pelo Android. */
    @Suppress("DEPRECATION")
    fun internet(): InternetState {
        val activeCaps = try {
            cm.getNetworkCapabilities(cm.activeNetwork)
        } catch (e: SecurityException) {
            null
        }
        val via = when {
            activeCaps == null -> "nenhuma"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "dados móveis"
            else -> "outra"
        }
        val wifiCaps = try {
            cm.allNetworks
                .mapNotNull { cm.getNetworkCapabilities(it) }
                .firstOrNull { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }
        } catch (e: SecurityException) {
            null
        }
        return InternetState(
            via = via,
            wifiValidated = wifiCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        )
    }

    /** Pede uma varredura. O Android limita a frequência; devolve false se foi negada. */
    @Suppress("DEPRECATION")
    fun requestScan(): Boolean = try {
        wifi.startScan()
    } catch (e: SecurityException) {
        false
    }

    /**
     * Últimos resultados de varredura (do sistema ou de outros apps), filtrados pelos nomes
     * informados. Numa mesh, o mesmo nome aparece uma vez por nó.
     */
    @Suppress("DEPRECATION")
    fun scanFor(ssids: Set<String>): List<ScanEntry> {
        if (ssids.isEmpty()) return emptyList()
        val results: List<ScanResult> = try {
            wifi.scanResults
        } catch (e: SecurityException) {
            return emptyList()
        }
        return results
            .filter { it.SSID in ssids }
            .map {
                ScanEntry(
                    ssid = it.SSID,
                    bssid = it.BSSID,
                    band = Band.fromFrequency(it.frequency),
                    rssiDbm = it.level,
                    // ScanResult.timestamp é em microssegundos desde o boot
                    ageMs = (SystemClock.elapsedRealtimeNanos() / 1000 - it.timestamp) / 1000,
                )
            }
            .sortedByDescending { it.rssiDbm }
    }
}
