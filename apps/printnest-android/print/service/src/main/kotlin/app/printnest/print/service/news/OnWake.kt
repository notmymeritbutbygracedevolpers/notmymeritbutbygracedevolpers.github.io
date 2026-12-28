package app.printnest.print.service.news

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Something that has to be set up again whenever the phone was switched on, the app was updated, or it is opened: Android forgets such things. */
fun interface OnWake {
    suspend fun wake()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class OnWakeModule {
    @Multibinds abstract fun all(): Set<OnWake>
}

/** Wakes everybody up, one after the other. When one of them cannot do its work, the others still can. */
@Singleton
class Morning @Inject constructor(private val sleepers: Set<@JvmSuppressWildcards OnWake>) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun call() = scope.launch { wake() }

    suspend fun wake() {
        for (sleeper in sleepers) try {
            sleeper.wake()
        } catch (e: IOException) {
            Log.w("PrintNest", "Something could not be set up", e)
        } catch (e: IllegalStateException) {
            // The storage is still locked, right after the phone was switched on.
            Log.w("PrintNest", "Something could not be set up", e)
        }
    }
}

@AndroidEntryPoint
class WakeUp : BroadcastReceiver() {
    @Inject lateinit var morning: Morning

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val open = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(MOST) { morning.wake() }
            } finally {
                open.finish()
            }
        }
    }

    private companion object {
        /** Android gives a receiver ten seconds. */
        const val MOST = 8_000L
    }
}
