package com.modudock.app.net

import android.content.Context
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

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return

        val tone = runCatching { RingtoneManager.getRingtone(context, uri) }.getOrNull() ?: return
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        manager?.let {
            runCatching {
                previousVolume = it.getStreamVolume(AudioManager.STREAM_RING)
                it.setStreamVolume(
                    AudioManager.STREAM_RING,
                    it.getStreamMaxVolume(AudioManager.STREAM_RING),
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
            runCatching { audio?.setStreamVolume(AudioManager.STREAM_RING, previousVolume, 0) }
        }
        previousVolume = -1
        audio = null
    }
}
