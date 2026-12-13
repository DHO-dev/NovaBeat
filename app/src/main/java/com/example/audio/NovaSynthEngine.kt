package com.example.audio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

data class RenderedAudioResult(
    val wavFile: File,
    val durationMs: Long,
    val waveformPeaks: List<Float>
)

object NovaSynthEngine {
    private const val SAMPLE_RATE = 44100

    private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    suspend fun renderBlueprintToWav(
        context: Context,
        trackId: String,
        blueprint: MusicBlueprint,
        outputDirName: String = "offline_tracks"
    ): RenderedAudioResult = withContext(Dispatchers.Default) {
        val dir = File(context.filesDir, outputDirName).apply { if (!exists()) mkdirs() }
        val safeId = trackId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(dir, "$safeId.wav")

        val bpm = blueprint.bpm.coerceIn(50, 200)
        val bars = blueprint.bars.coerceIn(4, 16)
        val totalSteps = bars * 4 // 1 bar = 4 16th-steps per cycle pattern, wait: 16 steps = 1 bar of 16th notes!
        // Let's make 16 steps = 1 full 4/4 bar (4 beats * 4 sixteenth notes), so bars/4 cycles -> 1 cycle = 4 beats!
        val sixteenthSec = 60.0 / bpm / 4.0
        val numCycles = (bars / 2).coerceIn(2, 8) // each 16-step pattern = 1 bar (4 beats) -> e.g. 4..8 bars = 8..20s
        val actualBars = bars.coerceIn(4, 12)
        val totalSixteenths = actualBars * 16
        val rawTotalSamples = (totalSixteenths * sixteenthSec * SAMPLE_RATE).toInt().coerceAtLeast(SAMPLE_RATE * 4)

        val mix = FloatArray(rawTotalSamples)
        val fx = blueprint.effects

        // Precompute step start sample positions with swing on odd 16th steps
        val stepStartSample = IntArray(totalSixteenths + 1)
        for (s in 0..totalSixteenths) {
            val swingOffset = if (s % 2 == 1) fx.swing * sixteenthSec else 0.0
            stepStartSample[s] = (((s * sixteenthSec) + swingOffset) * SAMPLE_RATE)
                .toInt()
                .coerceIn(0, rawTotalSamples)
        }

        // 1. Render Chords Pad across each 4-step beat or bar
        val chordRoots = blueprint.chordRoots.ifEmpty { listOf(57, 53, 48, 55) }
        val chordStepSpan = 16 // change chord every bar (16 sixteenth steps)
        if (fx.chordsVolume > 0.01f) {
            var barIdx = 0
            while (barIdx < actualBars) {
                val startSample = stepStartSample[barIdx * chordStepSpan]
                val endSample = stepStartSample[min((barIdx + 1) * chordStepSpan, totalSixteenths)]
                val len = (endSample - startSample).coerceAtLeast(1)
                val root = chordRoots[barIdx % chordRoots.size]
                val third = if (blueprint.musicalKey.contains("m", ignoreCase = true)) root + 3 else root + 4
                val fifth = root + 7
                val f1 = midiToFreq(root)
                val f2 = midiToFreq(third)
                val f3 = midiToFreq(fifth)
                val twoPi = 2.0 * PI
                val attackSamples = (0.08 * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val releaseSamples = (0.14 * SAMPLE_RATE).toInt().coerceAtLeast(1)

                for (i in 0 until len) {
                    val idx = startSample + i
                    if (idx >= rawTotalSamples) break
                    val t = i.toDouble() / SAMPLE_RATE
                    val envAttack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                    val envRelease = if (i > len - releaseSamples) (len - i).toDouble() / releaseSamples else 1.0
                    val env = (envAttack * envRelease).coerceIn(0.0, 1.0)
                    val s1 = sin(twoPi * f1 * t) + 0.35 * sin(twoPi * f1 * 1.003 * t)
                    val s2 = sin(twoPi * f2 * t) * 0.8
                    val s3 = sin(twoPi * f3 * t) * 0.75
                    val sample = ((s1 + s2 + s3) * 0.11 * env * fx.chordsVolume).toFloat()
                    mix[idx] += sample
                }
                barIdx++
            }
        }

        // 2. Render Step-by-Step Drums, Bass, and Lead Melody
        var prng = 1337
        fun nextNoise(): Double {
            prng = (prng * 1664525 + 1013904223)
            return ((prng shr 16) and 0xFFFF) / 32768.0 - 1.0
        }

        for (step in 0 until totalSixteenths) {
            val patIdx = step % 16
            val startSample = stepStartSample[step]
            val nextSample = stepStartSample[step + 1]
            val stepLen = (nextSample - startSample).coerceAtLeast(1)

            // Kick
            if (fx.drumsVolume > 0.01f && blueprint.kickSteps[patIdx] > 0) {
                val kickLen = min((0.26 * SAMPLE_RATE).toInt(), rawTotalSamples - startSample)
                var phase = 0.0
                for (i in 0 until kickLen) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val freq = 44.0 + 135.0 * exp(-t * 28.0)
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = exp(-t * 11.5)
                    val click = if (t < 0.006) (1.0 - t / 0.006) * 0.35 else 0.0
                    val sig = (sin(phase) * env * 0.62 + click) * fx.drumsVolume
                    mix[startSample + i] += sig.toFloat()
                }
            }

            // Snare
            if (fx.drumsVolume > 0.01f && blueprint.snareSteps[patIdx] > 0) {
                val snareLen = min((0.18 * SAMPLE_RATE).toInt(), rawTotalSamples - startSample)
                for (i in 0 until snareLen) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val body = sin(2.0 * PI * 185.0 * t) * exp(-t * 24.0) * 0.35
                    val noise = nextNoise() * exp(-t * 18.0) * 0.38
                    mix[startSample + i] += ((body + noise) * fx.drumsVolume).toFloat()
                }
            }

            // Hi-Hat
            if (fx.drumsVolume > 0.01f && blueprint.hihatSteps[patIdx] > 0) {
                val hatLen = min((0.06 * SAMPLE_RATE).toInt(), rawTotalSamples - startSample)
                var prevN = 0.0
                for (i in 0 until hatLen) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val n = nextNoise()
                    val hp = n - prevN * 0.85
                    prevN = n
                    val env = exp(-t * 65.0)
                    mix[startSample + i] += (hp * env * 0.22 * fx.drumsVolume).toFloat()
                }
            }

            // Bass Note
            val bassMidi = blueprint.bassNotes[patIdx]
            if (fx.bassVolume > 0.01f && bassMidi > 0) {
                val bassLen = min((stepLen * 1.45).toInt(), rawTotalSamples - startSample)
                val freq = midiToFreq(bassMidi)
                val bassBoostMult = 1.0 + fx.bassBoost * 0.75
                for (i in 0 until bassLen) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val p = (t * freq) % 1.0
                    val saw = (2.0 * p - 1.0) * 0.35
                    val sub = sin(2.0 * PI * freq * t) * 0.75
                    val env = min(1.0, i / (0.008 * SAMPLE_RATE)) * exp(-t * 5.2)
                    val sig = (sub + saw) * env * 0.34 * fx.bassVolume * bassBoostMult
                    mix[startSample + i] += sig.toFloat()
                }
            }

            // Lead Melody Note
            val melMidi = blueprint.melodyNotes[patIdx]
            if (fx.leadVolume > 0.01f && melMidi > 0) {
                val melLen = min((stepLen * 1.8).toInt(), rawTotalSamples - startSample)
                val freq = midiToFreq(melMidi)
                for (i in 0 until melLen) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val attack = min(1.0, i / (0.012 * SAMPLE_RATE))
                    val decay = when (blueprint.synthPreset) {
                        SynthPreset.AURORA_PAD -> exp(-t * 2.5)
                        SynthPreset.AFRO_PLUCK -> exp(-t * 10.5)
                        SynthPreset.WARM_LOFI -> exp(-t * 5.5)
                        else -> exp(-t * 4.5)
                    }
                    val p1 = (t * freq) % 1.0
                    val p2 = (t * freq * 1.005) % 1.0
                    val wave = when (blueprint.synthPreset) {
                        SynthPreset.NEON_SYNTH -> (2.0 * p1 - 1.0) * 0.45 + (2.0 * p2 - 1.0) * 0.45 + sin(2.0 * PI * freq * t) * 0.35
                        SynthPreset.WARM_LOFI -> sin(2.0 * PI * freq * t) * 0.8 + sin(2.0 * PI * freq * 2.0 * t) * 0.22
                        SynthPreset.DEEP_BASS -> (if (p1 < 0.5) 0.6 else -0.6) * 0.55 + sin(2.0 * PI * freq * t) * 0.5
                        SynthPreset.AURORA_PAD -> sin(2.0 * PI * freq * t) * 0.65 + sin(2.0 * PI * freq * 1.5 * t) * 0.25 + sin(2.0 * PI * freq * 2.0 * t) * 0.15
                        SynthPreset.AFRO_PLUCK -> sin(2.0 * PI * freq * t) * 0.75 + sin(2.0 * PI * freq * 3.0 * t) * exp(-t * 24.0) * 0.4
                    }
                    val sig = wave * attack * decay * 0.28 * fx.leadVolume
                    mix[startSample + i] += sig.toFloat()
                }
            }
        }

        // 3. Apply Trim Start / Trim End
        val trimStartIdx = (fx.trimStartRatio * rawTotalSamples).toInt().coerceIn(0, rawTotalSamples - SAMPLE_RATE)
        val trimEndIdx = (fx.trimEndRatio * rawTotalSamples).toInt().coerceIn(trimStartIdx + SAMPLE_RATE, rawTotalSamples)
        val trimmedLen = trimEndIdx - trimStartIdx
        val processed = FloatArray(trimmedLen)

        // 4. Echo / Delay + Reverb + Low-Pass Brightness Filter + Master Soft Limiter
        val delaySamples = ((60.0 / bpm * 0.75) * SAMPLE_RATE).toInt().coerceIn(2000, 32000)
        val comb1 = (0.0297 * SAMPLE_RATE).toInt()
        val comb2 = (0.0371 * SAMPLE_RATE).toInt()
        val alpha = (0.08f + fx.brightness * 0.88f).coerceIn(0.08f, 0.96f)
        var lpState = 0f

        for (i in 0 until trimmedLen) {
            var s = mix[trimStartIdx + i]
            if (fx.echoMix > 0.01f && i >= delaySamples) {
                s += processed[i - delaySamples] * (fx.echoMix * 0.42f)
            }
            if (fx.reverbMix > 0.01f) {
                val r1 = if (i >= comb1) processed[i - comb1] else 0f
                val r2 = if (i >= comb2) processed[i - comb2] else 0f
                s += (r1 + r2) * (fx.reverbMix * 0.24f)
            }
            // One-pole low-pass filter for Brightness control
            lpState += alpha * (s - lpState)
            var out = lpState

            // Optional fade-in (15ms) and fade-out (350ms)
            val fadeInSamples = (0.015 * SAMPLE_RATE).toInt()
            if (i < fadeInSamples) {
                out *= (i.toFloat() / fadeInSamples)
            }
            if (fx.fadeOutEnabled) {
                val fadeOutSamples = min((0.5 * SAMPLE_RATE).toInt(), trimmedLen / 4)
                val remaining = trimmedLen - 1 - i
                if (remaining < fadeOutSamples) {
                    out *= (remaining.toFloat() / fadeOutSamples).coerceIn(0f, 1f)
                }
            }

            // Soft-clip tanh limiter to avoid clipping distortion
            processed[i] = tanh(out.toDouble() * 1.15).toFloat()
        }

        // 5. Compute 48-bar Waveform Peaks for visual display & editor
        val barCount = 48
        val chunkSize = max(1, trimmedLen / barCount)
        val peaks = List(barCount) { b ->
            val start = b * chunkSize
            val end = min(trimmedLen, start + chunkSize)
            var maxAmp = 0f
            var j = start
            while (j < end) {
                val a = abs(processed[j])
                if (a > maxAmp) maxAmp = a
                j += 8
            }
            maxAmp.coerceIn(0.08f, 1f)
        }

        // 6. Write standard 16-bit PCM WAV file
        writeWavFile(outFile, processed)

        val durationMs = (trimmedLen.toLong() * 1000L) / SAMPLE_RATE
        RenderedAudioResult(
            wavFile = outFile,
            durationMs = durationMs,
            waveformPeaks = peaks
        )
    }

    private fun writeWavFile(file: File, samples: FloatArray) {
        val byteRate = SAMPLE_RATE * 2
        val dataSize = samples.size * 2
        val totalDataLen = dataSize + 36

        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun writeString(s: String) {
                out.write(s.toByteArray(Charsets.US_ASCII))
            }
            fun writeIntLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
                out.write((v shr 16) and 0xFF)
                out.write((v shr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
            }

            writeString("RIFF")
            writeIntLE(totalDataLen)
            writeString("WAVE")
            writeString("fmt ")
            writeIntLE(16) // PCM chunk size
            writeShortLE(1) // AudioFormat = PCM
            writeShortLE(1) // Mono
            writeIntLE(SAMPLE_RATE)
            writeIntLE(byteRate)
            writeShortLE(2) // BlockAlign
            writeShortLE(16) // BitsPerSample
            writeString("data")
            writeIntLE(dataSize)

            val buffer = ByteArray(4096)
            var bufIdx = 0
            for (sample in samples) {
                val clamped = (sample.coerceIn(-1f, 1f) * 32767f).toInt()
                buffer[bufIdx++] = (clamped and 0xFF).toByte()
                buffer[bufIdx++] = ((clamped shr 8) and 0xFF).toByte()
                if (bufIdx >= buffer.size) {
                    out.write(buffer, 0, bufIdx)
                    bufIdx = 0
                }
            }
            if (bufIdx > 0) {
                out.write(buffer, 0, bufIdx)
            }
        }
    }
}
