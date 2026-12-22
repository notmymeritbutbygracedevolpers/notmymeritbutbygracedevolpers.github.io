package app.printnest.print.transport

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class DirectPeer(val name: String, val address: String, val isPrinter: Boolean)

/** Joins a printer's own Wi-Fi Direct group. After that the printer is reached like any network printer. */
@SuppressLint("MissingPermission")
class WifiDirect(private val context: Context) {
    private val manager: WifiP2pManager? = context.getSystemService(WifiP2pManager::class.java)
    private val channel: WifiP2pManager.Channel? by lazy { manager?.initialize(context, Looper.getMainLooper(), null) }

    val isAvailable: Boolean
        get() = manager != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)

    fun hasPermission(): Boolean = permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** Nearby Wi-Fi Direct devices, printers first. */
    fun peers(): Flow<List<DirectPeer>> = callbackFlow {
        val p2p = manager
        val ch = channel
        if (p2p == null || ch == null || !hasPermission()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (!hasPermission()) return
                p2p.requestPeers(ch) { list ->
                    trySend(list.deviceList.map { DirectPeer(it.deviceName.ifBlank { it.deviceAddress }, it.deviceAddress, isPrinter(it)) }.sortedByDescending { it.isPrinter })
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION), ContextCompat.RECEIVER_EXPORTED)
        p2p.discoverPeers(ch, null)
        awaitClose {
            context.unregisterReceiver(receiver)
            p2p.stopPeerDiscovery(ch, null)
        }
    }

    /** Connects and returns the printer's address. Android may ask the user to confirm on the printer. */
    suspend fun connect(address: String): String {
        val p2p = manager ?: throw PrintException(PrintError.PermissionMissing("Wi-Fi Direct"))
        val ch = channel ?: throw PrintException(PrintError.PermissionMissing("Wi-Fi Direct"))
        if (!hasPermission()) throw PrintException(PrintError.PermissionMissing("nearby Wi-Fi devices"))
        current(p2p, ch)?.let { return it }
        val config = WifiP2pConfig().apply {
            deviceAddress = address
            // The printer should own the group, because its address is only known in that case.
            groupOwnerIntent = 0
        }
        val started = suspendCancellableCoroutine { c ->
            p2p.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() = c.resume(true)
                override fun onFailure(reason: Int) = c.resume(false)
            })
        }
        if (!started) throw PrintException(PrintError.PrinterUnreachable("the Wi-Fi Direct printer"))
        return withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            var host = current(p2p, ch)
            while (host == null) {
                delay(POLL_MS)
                host = current(p2p, ch)
            }
            host
        } ?: run {
            disconnect()
            throw PrintException(PrintError.PrinterUnreachable("the Wi-Fi Direct printer"))
        }
    }

    private suspend fun current(p2p: WifiP2pManager, ch: WifiP2pManager.Channel): String? {
        val info: WifiP2pInfo? = suspendCancellableCoroutine { c -> p2p.requestConnectionInfo(ch) { if (c.isActive) c.resume(it) } }
        return info?.takeIf { it.groupFormed && !it.isGroupOwner }?.groupOwnerAddress?.hostAddress
    }

    fun disconnect() {
        val ch = channel ?: return
        manager?.cancelConnect(ch, null)
        manager?.removeGroup(ch, null)
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 60_000L
        private const val POLL_MS = 700L

        val permissions: List<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.NEARBY_WIFI_DEVICES) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)

        /** Category 3 in the device type is "printers, scanners and copiers". */
        private fun isPrinter(d: WifiP2pDevice): Boolean =
            d.primaryDeviceType?.startsWith("3-") == true || d.deviceName.contains("DIRECT-", ignoreCase = true) && d.deviceName.contains("print", ignoreCase = true)
    }
}
