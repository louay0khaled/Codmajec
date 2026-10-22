package com.louay.storepos.util

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The operation-sound taxonomy (v1.10, owner: «أصوات للعمليات بأشهر
 * الأساليب»). Every event has 1–3 bundled VARIANTS the owner can pick
 * per event in Settings («الأصوات والحركات»), or silence («بدون صوت» =
 * variant -1).
 */
enum class SoundEvent(val label: String) {
    CLICK("نقرات التنقّل والأزرار"),
    ADD_TO_CART("إضافة منتج إلى السلة"),
    SALE_COMPLETE("إتمام البيع (صوت الكاشير)"),
    PAYMENT("تسديد دفعة / استلام مبلغ"),
    DELETE("حذف عنصر"),
    ERROR("تنبيه خطأ"),
    SCAN("مسح باركود ناجح"),
    PRINT("إرسال إلى الطباعة"),
    BACKUP_DONE("اكتمال النسخة الاحتياطية"),
    UNLOCK("فتح القفل بنجاح")
}

/** Wave shapes the tiny synth can render. SOFT_SQUARE adds a 3rd harmonic — a buzzy edge. */
enum class SynthWave { SINE, SOFT_SQUARE }

/**
 * One synthesized tone: [freq] Hz starting at [startMs], lasting [durMs].
 * [glideTo] sweeps the frequency linearly (pops, zips, descents). The
 * renderer applies a fast attack + exponential decay, so strikes sound
 * like strikes and held tones fade naturally.
 */
data class SynthTone(
    val freq: Double,
    val startMs: Int,
    val durMs: Int,
    val gain: Float = 0.4f,
    val wave: SynthWave = SynthWave.SINE,
    val glideTo: Double? = null
)

/**
 * The sound "assets" of this app are NOTE TABLES, not audio files: every
 * variant is a short list of [SynthTone]s that [SoundSynth] renders to a
 * WAV on first use. The styles imitate the FAMOUS interaction sounds
 * (cash-register cha-ching, coin arpeggio, scanner beep) with simple
 * synthesis — no brand recording is sampled or shipped, which keeps the
 * commercial app license-clean by construction (and the APK carries zero
 * audio bytes; the rendered cache is a few hundred KB at most).
 */
object SoundCatalog {

    private fun t(
        freq: Double, start: Int, dur: Int, gain: Float = 0.4f,
        wave: SynthWave = SynthWave.SINE, glide: Double? = null
    ) = SynthTone(freq, start, dur, gain, wave, glide)

    val VARIANTS: Map<SoundEvent, List<List<SynthTone>>> = mapOf(
        SoundEvent.CLICK to listOf(
            listOf(t(1800.0, 0, 35, 0.22f)),
            listOf(t(1200.0, 0, 45, 0.18f)),
            listOf(t(2600.0, 0, 25, 0.18f))
        ),
        SoundEvent.ADD_TO_CART to listOf(
            // The "pop": a quick upward pitch sweep.
            listOf(t(480.0, 0, 85, 0.45f, glide = 980.0)),
            listOf(t(480.0, 0, 70, 0.4f, glide = 900.0), t(620.0, 85, 70, 0.4f, glide = 1150.0)),
            listOf(t(700.0, 0, 55, 0.4f), t(1050.0, 55, 90, 0.35f))
        ),
        SoundEvent.SALE_COMPLETE to listOf(
            // Cha-ching approximation: register "chunk" + two bell strikes
            // (fundamental + bright partial), the classic till cadence.
            listOf(
                t(180.0, 0, 60, 0.22f, SynthWave.SOFT_SQUARE),
                t(1318.0, 10, 320, 0.42f), t(1760.0, 10, 240, 0.22f),
                t(1568.0, 120, 480, 0.45f), t(2349.0, 120, 320, 0.2f)
            ),
            // Coin arpeggio up.
            listOf(t(1319.0, 0, 160, 0.4f), t(1568.0, 70, 160, 0.4f), t(2093.0, 140, 380, 0.42f)),
            // Warm success chord.
            listOf(t(1047.0, 0, 520, 0.3f), t(1319.0, 0, 520, 0.3f), t(1568.0, 0, 520, 0.28f))
        ),
        SoundEvent.PAYMENT to listOf(
            // Coin: two-note ding (the "money received" cliché).
            listOf(t(1568.0, 0, 130, 0.42f), t(2093.0, 90, 340, 0.42f)),
            listOf(t(1175.0, 0, 120, 0.38f), t(1568.0, 80, 120, 0.38f), t(2349.0, 160, 320, 0.4f)),
            listOf(t(2093.0, 0, 380, 0.4f))
        ),
        SoundEvent.DELETE to listOf(
            listOf(t(420.0, 0, 150, 0.38f, glide = 175.0)),
            listOf(t(160.0, 0, 120, 0.45f, SynthWave.SOFT_SQUARE)),
            listOf(t(330.0, 0, 90, 0.35f), t(220.0, 90, 140, 0.35f))
        ),
        SoundEvent.ERROR to listOf(
            listOf(
                t(165.0, 0, 110, 0.4f, SynthWave.SOFT_SQUARE),
                t(165.0, 170, 130, 0.4f, SynthWave.SOFT_SQUARE)
            ),
            listOf(t(220.0, 0, 230, 0.38f, SynthWave.SOFT_SQUARE)),
            listOf(
                t(140.0, 0, 80, 0.4f, SynthWave.SOFT_SQUARE),
                t(140.0, 120, 80, 0.4f, SynthWave.SOFT_SQUARE),
                t(140.0, 240, 110, 0.4f, SynthWave.SOFT_SQUARE)
            )
        ),
        SoundEvent.SCAN to listOf(
            listOf(t(2350.0, 0, 70, 0.32f)),
            listOf(t(1900.0, 0, 60, 0.3f)),
            listOf(t(2350.0, 0, 50, 0.3f), t(2350.0, 90, 50, 0.3f))
        ),
        SoundEvent.PRINT to listOf(
            // Paper-feed ticks then a zip.
            listOf(
                t(650.0, 0, 25, 0.22f), t(650.0, 60, 25, 0.22f), t(650.0, 120, 25, 0.22f),
                t(650.0, 180, 25, 0.22f), t(500.0, 250, 130, 0.18f, glide = 1150.0)
            ),
            listOf(t(400.0, 0, 230, 0.25f, glide = 1350.0)),
            listOf(t(700.0, 0, 30, 0.22f), t(700.0, 70, 30, 0.22f), t(700.0, 140, 30, 0.22f))
        ),
        SoundEvent.BACKUP_DONE to listOf(
            listOf(t(1047.0, 0, 150, 0.35f), t(1319.0, 120, 320, 0.35f)),
            listOf(t(784.0, 0, 120, 0.33f), t(1047.0, 90, 120, 0.33f), t(1319.0, 180, 300, 0.35f)),
            listOf(t(880.0, 0, 320, 0.36f))
        ),
        SoundEvent.UNLOCK to listOf(
            listOf(t(880.0, 0, 90, 0.32f), t(1319.0, 80, 240, 0.32f)),
            listOf(t(990.0, 0, 260, 0.34f)),
            listOf(t(659.0, 0, 100, 0.3f), t(880.0, 90, 220, 0.32f))
        )
    )

    fun variantCount(event: SoundEvent): Int = VARIANTS[event]?.size ?: 0
}

/**
 * Renders a tone list to a 16-bit PCM WAV (mono, 22050 Hz). Pure Kotlin
 * (no Android APIs) so the catalog can be measured/verified off-device.
 */
object SoundSynth {
    const val SAMPLE_RATE = 22050
    private const val TAIL_MS = 40

    fun renderWav(tones: List<SynthTone>): ByteArray {
        val totalMs = (tones.maxOfOrNull { it.startMs + it.durMs } ?: 0) + TAIL_MS
        val frames = totalMs * SAMPLE_RATE / 1000
        val pcm = ShortArray(frames)
        for (i in 0 until frames) {
            val timeMs = i * 1000.0 / SAMPLE_RATE
            var sample = 0.0
            for (tone in tones) {
                val localMs = timeMs - tone.startMs
                if (localMs < 0 || localMs > tone.durMs + TAIL_MS) continue
                val progress = (localMs / tone.durMs).coerceIn(0.0, 1.0)
                val freq = if (tone.glideTo != null) {
                    tone.freq + (tone.glideTo - tone.freq) * progress
                } else tone.freq
                val phase = 2 * PI * freq * (localMs / 1000.0)
                val wave = when (tone.wave) {
                    SynthWave.SINE -> sin(phase)
                    SynthWave.SOFT_SQUARE -> sin(phase) + 0.35 * sin(3 * phase)
                }
                val attack = (localMs / 4.0).coerceIn(0.0, 1.0)
                val decay = exp(-3.2 * progress)
                sample += wave * tone.gain * attack * decay
            }
            pcm[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return wavBytes(pcm)
    }

    private fun wavBytes(pcm: ShortArray): ByteArray {
        val dataSize = pcm.size * 2
        val out = ByteArray(44 + dataSize)
        fun putAscii(at: Int, s: String) = s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
        fun putInt(at: Int, v: Int) {
            out[at] = (v and 0xFF).toByte(); out[at + 1] = (v shr 8 and 0xFF).toByte()
            out[at + 2] = (v shr 16 and 0xFF).toByte(); out[at + 3] = (v shr 24 and 0xFF).toByte()
        }
        fun putShort(at: Int, v: Int) {
            out[at] = (v and 0xFF).toByte(); out[at + 1] = (v shr 8 and 0xFF).toByte()
        }
        putAscii(0, "RIFF"); putInt(4, 36 + dataSize); putAscii(8, "WAVE")
        putAscii(12, "fmt "); putInt(16, 16); putShort(20, 1); putShort(22, 1)
        putInt(24, SAMPLE_RATE); putInt(28, SAMPLE_RATE * 2); putShort(32, 2); putShort(34, 16)
        putAscii(36, "data"); putInt(40, dataSize)
        pcm.forEachIndexed { i, s -> putShort(44 + i * 2, s.toInt()) }
        return out
    }
}
