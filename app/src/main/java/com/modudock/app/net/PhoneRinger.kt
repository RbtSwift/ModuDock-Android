package com.modudock.app.net

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper

/**
 * Módulo 6, lado do celular: o PC manda `modudock.ring.start` e o aparelho
 * toca no volume máximo, mesmo no silencioso, até o fim do tempo ou o
 * `modudock.ring.stop`.
 */
object PhoneRinger {
    private var ringtone: Ringtone? = null
    private var handler: Handler? = null
    private var stopTask: Runnable? = null
    private var previousVolume = -1
    private var audio: AudioManager? = null

    fun start(context: Context, seconds: Int) {
        stop(context)

        // O toque de alarme é o único que o modo silencioso não abafa — é o
        // que faz o "Localizar Celular" funcionar com o aparelho mudo.
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return

        val tone = runCatching { RingtoneManager.getRingtone(context, uri) }.getOrNull() ?: return

        runCatching {
            tone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }

        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        manager?.let {
            runCatching {
                previousVolume = it.getStreamVolume(AudioManager.STREAM_ALARM)
                it.setStreamVolume(
                    AudioManager.STREAM_ALARM,
                    it.getStreamMaxVolume(AudioManager.STREAM_ALARM),
                    0,
                )
            }
        }

        audio = manager
        ringtone = tone
        runCatching { tone.play() }

        val handler = Handler(Looper.getMainLooper())
        this.handler = handler
        val task = Runnable { stop(context) }
        stopTask = task
        handler.postDelayed(task, seconds.coerceIn(5, 120) * 1_000L)
    }

    fun stop(context: Context) {
        stopTask?.let { handler?.removeCallbacks(it) }
        stopTask = null
        handler = null

        runCatching { ringtone?.stop() }
        ringtone = null

        if (previousVolume >= 0) {
            runCatching { audio?.setStreamVolume(AudioManager.STREAM_ALARM, previousVolume, 0) }
        }
        previousVolume = -1
        audio = null
    }
}
