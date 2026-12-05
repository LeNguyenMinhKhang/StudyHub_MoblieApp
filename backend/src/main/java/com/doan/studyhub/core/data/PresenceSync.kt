package com.doan.studyhub.core.data

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.doan.studyhub.core.data.remote.ChatRemoteDataSource
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the signed-in user's online presence updated while the app is foregrounded,
 * and marks offline when the app goes to background.
 */
object PresenceSync {
    private const val HEARTBEAT_INTERVAL_MS = 45_000L

    private val attached = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val remoteDataSource by lazy { ChatRemoteDataSource() }
    private var heartbeatJob: Job? = null

    fun attach() {
        if (!attached.compareAndSet(false, true)) return
        val observer = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                startHeartbeat()
            }

            override fun onStop(owner: LifecycleOwner) {
                heartbeatJob?.cancel()
                heartbeatJob = null
                sendPresenceOnce(false)
            }
        }
        Handler(Looper.getMainLooper()).post {
            ProcessLifecycleOwner.get().lifecycle.addObserver(observer)
        }
    }

    fun pingOnline() {
        sendPresenceOnce(true)
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                if (SupabaseClient.client.auth.currentUserOrNull() != null) {
                    try {
                        remoteDataSource.updateMyPresence(true)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Ignore transient offline errors or pending migration.
                    }
                }
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun sendPresenceOnce(isOnline: Boolean) {
        scope.launch {
            if (SupabaseClient.client.auth.currentUserOrNull() == null) return@launch
            try {
                remoteDataSource.updateMyPresence(isOnline)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort presence update.
            }
        }
    }
}
