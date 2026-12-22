package app.printnest.print.service

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock

/**
 * Keeps the phone working while a job is on its way. A phone falls asleep soon after its screen has gone dark, and the
 * printer would then stop in the middle of a page. When nothing moves for ten minutes, for example because the paper
 * tray is empty and nobody is there, Android may let the phone sleep again.
 */
internal class Awake(context: Context) : AutoCloseable {
    private val processor = context.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, NAME)?.apply { setReferenceCounted(false) }

    /** From Android 14 on this lock only works while the screen is on, so it would not help there. */
    @Suppress("DEPRECATION")
    private val wifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) null else {
        context.applicationContext.getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, NAME)?.apply { setReferenceCounted(false) }
    }

    @Volatile private var renewed = 0L

    /** To be called again and again while the job moves on. */
    fun renew() {
        val now = SystemClock.elapsedRealtime()
        if (renewed != 0L && now - renewed < RENEW_MS) return
        renewed = now
        processor?.acquire(PATIENCE_MS)
        wifi?.acquire()
    }

    override fun close() {
        if (processor?.isHeld == true) processor.release()
        if (wifi?.isHeld == true) wifi.release()
    }

    private companion object {
        const val NAME = "PrintNest:printing"
        const val PATIENCE_MS = 10 * 60_000L
        const val RENEW_MS = 30_000L
    }
}
