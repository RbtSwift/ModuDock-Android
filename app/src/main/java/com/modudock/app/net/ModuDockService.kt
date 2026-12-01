package com.modudock.app.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.modudock.app.MainActivity
import com.modudock.app.ModuDockApp
import com.modudock.app.R
import com.modudock.app.data.ConnectionState
import com.modudock.app.data.ModuDockRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Serviço persistente da Etapa 1: mantém a descoberta UDP e as sessões
 * WebSocket vivas com o app em segundo plano, publica a notificação de status
 * e envia bateria/carregamento ao computador a cada 30 s.
 */
class ModuDockService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var repository: ModuDockRepository? = null
    private var batteryReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()

        val app = application as ModuDockApp
        repository = app.repository

        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.notification_idle)))
        repository?.start()
        registerBattery()

        scope.launch {
            repository?.connections?.collect { updateNotification(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        repository?.start()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        batteryReceiver?.let { runCatching { unregisterReceiver(it) } }
        batteryReceiver = null
        repository?.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_modudock)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(connections: Map<String, ConnectionState>) {
        val connectedCount = connections.values.count { it == ConnectionState.CONNECTED }

        val text = if (connectedCount > 0) {
            val name = connections.entries
                .firstOrNull { it.value == ConnectionState.CONNECTED }
                ?.key
                ?.let { repository?.nameOf(it) }
                ?: "computador"

            if (connectedCount > 1) "$connectedCount computadores conectados" else "Conectado a $name"
        } else {
            getString(R.string.notification_idle)
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun registerBattery() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent == null) return

                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)

                val percent = if (level >= 0 && scale > 0) level * 100 / scale else null
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL ||
                    plugged != 0

                repository?.updateBattery(percent, charging)
            }
        }

        batteryReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    companion object {
        private const val CHANNEL_ID = "modudock_link"
        private const val NOTIFICATION_ID = 53320

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ModuDockService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ModuDockService::class.java))
        }
    }
}
