package com.louay.storepos.util

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.louay.storepos.data.session.SettingsRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Operation sounds (v1.10). A SoundPool preloaded with WAVs that the app
 * SYNTHESIZES ITSELF from the [SoundCatalog] note tables on first run
 * (cache dir `sounds_v1/`) — no audio assets ship in the APK and no brand
 * recording is used, so the sounds are license-clean by construction.
 *
 * Playback contract: [play] is fire-and-forget — it never suspends, never
 * blocks the caller's action, and silently no-ops when the master switch
 * is off, the event is set to «بدون صوت» (-1), or the pool is still
 * warming up. Sounds ride the MEDIA stream: the OS mute/volume behavior
 * is respected, never fought.
 */
class SoundManager(
    context: Context,
    private val settingsRepository: SettingsRepository,
    scope: CoroutineScope
) {
    private val appContext = context.applicationContext

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    /** "EVENT#variant" → SoundPool id. */
    private val soundIds = ConcurrentHashMap<String, Int>()

    @Volatile
    private var masterOn = true

    private val chosenVariants = ConcurrentHashMap<SoundEvent, Int>()

    init {
        scope.launch { settingsRepository.soundEnabled.collect { masterOn = it } }
        SoundEvent.entries.forEach { event ->
            scope.launch {
                settingsRepository.soundVariant(event.name).collect { chosenVariants[event] = it }
            }
        }
        scope.launch(Dispatchers.IO) { preload() }
    }

    /** Renders every variant to the cache (once) and loads it into the pool. */
    private fun preload() {
        val dir = File(appContext.cacheDir, "sounds_v1").apply { mkdirs() }
        SoundEvent.entries.forEach { event ->
            SoundCatalog.VARIANTS[event].orEmpty().forEachIndexed { variant, tones ->
                runCatching {
                    val file = File(dir, "${event.name}_$variant.wav")
                    if (!file.exists() || file.length() == 0L) {
                        file.writeBytes(SoundSynth.renderWav(tones))
                    }
                    soundIds[key(event, variant)] = pool.load(file.absolutePath, 1)
                }
            }
        }
    }

    private fun key(event: SoundEvent, variant: Int) = "${event.name}#$variant"

    /** Plays the owner's chosen variant for [event]. Non-blocking; safe from any thread. */
    fun play(event: SoundEvent) {
        if (!masterOn) return
        val variant = chosenVariants[event] ?: 0
        if (variant < 0) return
        val id = soundIds[key(event, variant)] ?: return
        runCatching { pool.play(id, 0.9f, 0.9f, 1, 0, 1f) }
    }

    /** Settings preview: plays a specific variant even when the event is set to silent. */
    fun preview(event: SoundEvent, variant: Int) {
        if (variant < 0) return
        val id = soundIds[key(event, variant)] ?: return
        runCatching { pool.play(id, 1f, 1f, 1, 0, 1f) }
    }
}
