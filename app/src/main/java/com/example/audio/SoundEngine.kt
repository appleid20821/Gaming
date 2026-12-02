package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class MusicMode {
  MENU,
  SPRING,
  SUMMER,
  AUTUMN,
  WINTER,
  BOSS,
  VICTORY,
}

class SoundEngine {
  companion object {
    private const val SAMPLE_RATE = 22050
    private const val CHUNK_SAMPLES = 512
  }

  private val _musicMuted = MutableStateFlow(false)
  val musicMuted: StateFlow<Boolean> = _musicMuted.asStateFlow()

  private val _sfxMuted = MutableStateFlow(false)
  val sfxMuted: StateFlow<Boolean> = _sfxMuted.asStateFlow()

  @Volatile private var currentMode: MusicMode = MusicMode.MENU
  @Volatile private var appPaused = false
  private val running = AtomicBoolean(true)

  private data class ActiveSfx(
    val samples: FloatArray,
    var pos: Int = 0,
  )

  private val activeSfx = CopyOnWriteArrayList<ActiveSfx>()

  // Pre-synthesized crisp SFX buffers for zero-allocation low-latency playback
  private val sfxJumpBuf = synthToneSlide(210f, 520f, 0.14f, 0.28f, wave = 1)
  private val sfxCastBuf = synthCombo(
    synthToneSlide(620f, 200f, 0.12f, 0.22f, wave = 2),
    synthNoise(0.08f, 0.14f, hp = true),
  )
  private val sfxDashBuf = synthCombo(
    synthNoise(0.15f, 0.22f, hp = true),
    synthToneSlide(310f, 105f, 0.14f, 0.18f, wave = 0),
  )
  private val sfxStompBuf = synthCombo(
    synthToneSlide(185f, 75f, 0.11f, 0.30f, wave = 1),
    synthToneSlide(340f, 520f, 0.09f, 0.18f, wave = 0),
  )
  private val sfxHitBuf = synthCombo(
    synthNoise(0.20f, 0.30f, hp = false),
    synthToneSlide(155f, 48f, 0.22f, 0.28f, wave = 2),
  )
  private val sfxPickupBuf = synthNotes(floatArrayOf(587.3f, 880f), 0.065f, 0.22f, wave = 1)
  private val sfxHealBuf = synthNotes(floatArrayOf(440f, 554.37f, 659.25f, 880f), 0.075f, 0.22f, wave = 0)
  private val sfxCompanionBuf = synthNotes(floatArrayOf(392f, 587.3f, 784f), 0.085f, 0.24f, wave = 2)
  private val sfxDragonRoarBuf = synthDragonRoar()
  private val sfxDragonFireBuf = synthDragonFire()
  private val sfxRedeemBuf = synthNotes(
    floatArrayOf(293.66f, 349.23f, 440f, 587.33f, 698.46f, 880f),
    0.095f,
    0.24f,
    wave = 0,
  )

  private var musicThread: Thread? = null
  private var sfxThread: Thread? = null
  private var musicTrack: AudioTrack? = null
  private var sfxTrack: AudioTrack? = null

  init {
    startThreads()
  }

  fun toggleMusicMute() {
    _musicMuted.value = !_musicMuted.value
  }

  fun toggleSfxMute() {
    _sfxMuted.value = !_sfxMuted.value
  }

  fun setMusicMode(mode: MusicMode) {
    currentMode = mode
  }

  fun onAppPause() {
    appPaused = true
    runCatching {
      musicTrack?.pause()
      sfxTrack?.pause()
    }
  }

  fun onAppResume() {
    appPaused = false
    runCatching {
      musicTrack?.play()
      sfxTrack?.play()
    }
  }

  fun playJump() = triggerSfx(sfxJumpBuf)
  fun playCast() = triggerSfx(sfxCastBuf)
  fun playDash() = triggerSfx(sfxDashBuf)
  fun playStomp() = triggerSfx(sfxStompBuf)
  fun playHit() = triggerSfx(sfxHitBuf)
  fun playPickup() = triggerSfx(sfxPickupBuf)
  fun playHeal() = triggerSfx(sfxHealBuf)
  fun playCompanion() = triggerSfx(sfxCompanionBuf)
  fun playDragonRoar() = triggerSfx(sfxDragonRoarBuf)
  fun playDragonFireBreath() = triggerSfx(sfxDragonFireBuf)
  fun playRedeem() = triggerSfx(sfxRedeemBuf)

  private fun triggerSfx(buf: FloatArray) {
    if (_sfxMuted.value || appPaused) return
    if (activeSfx.size > 12) activeSfx.removeAt(0)
    activeSfx.add(ActiveSfx(buf))
  }

  private fun createTrack(): AudioTrack {
    val minBuf = AudioTrack.getMinBufferSize(
      SAMPLE_RATE,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(CHUNK_SAMPLES * 4)

    return AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_GAME)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build(),
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(SAMPLE_RATE)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build(),
      )
      .setBufferSizeInBytes(minBuf)
      .setTransferMode(AudioTrack.MODE_STREAM)
      .build()
  }

  private fun startThreads() {
    // 1. Dedicated Music Synthesizer Thread (strictly respects _musicMuted)
    musicThread = Thread {
      val track = runCatching { createTrack() }.getOrNull() ?: return@Thread
      musicTrack = track
      runCatching { track.play() }

      val pcm = ShortArray(CHUNK_SAMPLES)
      var sampleIndex = 0L
      var leadPhase = 0.0
      var arpPhase = 0.0
      var bassPhase = 0.0
      var lastMode = currentMode
      var step = 0
      var samplesInStep = 0

      val patterns = buildMusicPatterns()

      while (running.get()) {
        if (appPaused) {
          Thread.sleep(40)
          continue
        }
        val mode = currentMode
        if (mode != lastMode) {
          lastMode = mode
          step = 0
          samplesInStep = 0
        }

        val pat = patterns[mode]!!
        val stepSamples = (SAMPLE_RATE * pat.stepSec).toInt().coerceAtLeast(1000)

        for (i in 0 until CHUNK_SAMPLES) {
          if (_musicMuted.value) {
            pcm[i] = 0
            samplesInStep++
            if (samplesInStep >= stepSamples) {
              samplesInStep = 0
              step++
            }
            sampleIndex++
            continue
          }

          val idx = step % pat.lead.size
          val leadFreq = pat.lead[idx]
          val arpFreq = pat.arp[idx % pat.arp.size]
          val bassFreq = pat.bass[idx % pat.bass.size]
          val drum = pat.drums[idx % pat.drums.size] // 1=kick, 2=snare, 3=hat

          val tStep = samplesInStep.toFloat() / stepSamples.toFloat()
          val vibrato = 1.0 + 0.005 * sin(sampleIndex * 0.0018)

          var mix = 0f

          // Lead voice with warm saw/square blend & envelope
          if (leadFreq > 0f) {
            leadPhase += (leadFreq * vibrato) / SAMPLE_RATE
            if (leadPhase >= 1.0) leadPhase -= 1.0
            val env = (tStep / 0.08f).coerceAtMost(1f) * exp((-tStep * pat.leadDecay).toDouble()).toFloat()
            val saw = (2.0 * leadPhase - 1.0).toFloat()
            val sq = if (leadPhase < pat.duty) 1f else -1f
            mix += (saw * 0.55f + sq * 0.45f) * env * pat.leadGain
          }

          // Arpeggio / Harmony voice
          if (arpFreq > 0f) {
            arpPhase += arpFreq / SAMPLE_RATE.toDouble()
            if (arpPhase >= 1.0) arpPhase -= 1.0
            val env = exp((-tStep * 4.2).toDouble()).toFloat()
            val tri = (1.0 - 4.0 * abs(arpPhase - 0.5)).toFloat()
            mix += tri * env * pat.arpGain
          }

          // Deep sub-bass voice
          if (bassFreq > 0f) {
            bassPhase += bassFreq / SAMPLE_RATE.toDouble()
            if (bassPhase >= 1.0) bassPhase -= 1.0
            val env = exp((-tStep * 2.2).toDouble()).toFloat()
            val sub = sin(2.0 * PI * bassPhase).toFloat()
            val punch = (2.0 * bassPhase - 1.0).toFloat()
            mix += (sub * 0.65f + punch * 0.35f) * env * pat.bassGain
          }

          // Synthesized Percussion (Kick, Snare, Hi-Hat)
          if (drum == 1) {
            val kFreq = 125f * exp((-tStep * 14.0).toDouble()).toFloat() + 38f
            val kEnv = exp((-tStep * 9.5).toDouble()).toFloat()
            mix += sin(2.0 * PI * kFreq * (samplesInStep.toDouble() / SAMPLE_RATE)).toFloat() * kEnv * 0.30f
          } else if (drum == 2) {
            val sEnv = exp((-tStep * 13.0).toDouble()).toFloat()
            val noise = (Random.nextFloat() * 2f - 1f)
            mix += noise * sEnv * 0.16f
          } else if (drum == 3) {
            val hEnv = exp((-tStep * 24.0).toDouble()).toFloat()
            val noise = (Random.nextFloat() * 2f - 1f)
            mix += noise * hEnv * 0.08f
          }

          val clamped = (mix * 0.72f).coerceIn(-0.95f, 0.95f)
          pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()

          samplesInStep++
          if (samplesInStep >= stepSamples) {
            samplesInStep = 0
            step++
          }
          sampleIndex++
        }

        if (running.get()) {
          runCatching { track.write(pcm, 0, CHUNK_SAMPLES) }
        }
      }
      runCatching {
        track.stop()
        track.release()
      }
    }.apply {
      name = "BloodBriar-Music"
      isDaemon = true
      start()
    }

    // 2. Dedicated SFX Mixer Thread (completely independent from music mute!)
    sfxThread = Thread {
      val track = runCatching { createTrack() }.getOrNull() ?: return@Thread
      sfxTrack = track
      runCatching { track.play() }

      val pcm = ShortArray(CHUNK_SAMPLES)
      while (running.get()) {
        if (appPaused) {
          Thread.sleep(40)
          continue
        }
        if (activeSfx.isEmpty() || _sfxMuted.value) {
          if (_sfxMuted.value && activeSfx.isNotEmpty()) activeSfx.clear()
          pcm.fill(0)
          runCatching { track.write(pcm, 0, CHUNK_SAMPLES) }
          continue
        }

        val toRemove = ArrayList<ActiveSfx>()
        for (i in 0 until CHUNK_SAMPLES) {
          var sum = 0f
          for (sfx in activeSfx) {
            if (sfx.pos < sfx.samples.size) {
              sum += sfx.samples[sfx.pos]
              sfx.pos++
            } else {
              toRemove.add(sfx)
            }
          }
          if (toRemove.isNotEmpty()) {
            activeSfx.removeAll(toRemove.toSet())
            toRemove.clear()
          }
          val clamped = sum.coerceIn(-0.95f, 0.95f)
          pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }
        if (running.get()) {
          runCatching { track.write(pcm, 0, CHUNK_SAMPLES) }
        }
      }
      runCatching {
        track.stop()
        track.release()
      }
    }.apply {
      name = "BloodBriar-SFX"
      isDaemon = true
      start()
    }
  }

  fun release() {
    running.set(false)
    musicThread?.interrupt()
    sfxThread?.interrupt()
  }

  private class MusicPattern(
    val stepSec: Float,
    val lead: FloatArray,
    val arp: FloatArray,
    val bass: FloatArray,
    val drums: IntArray,
    val duty: Double = 0.25,
    val leadDecay: Float = 2.4f,
    val leadGain: Float = 0.14f,
    val arpGain: Float = 0.10f,
    val bassGain: Float = 0.20f,
  )

  private fun buildMusicPatterns(): Map<MusicMode, MusicPattern> = mapOf(
    // Gothic Cathedral Title Theme
    MusicMode.MENU to MusicPattern(
      stepSec = 0.22f,
      lead = floatArrayOf(293.66f, 0f, 349.23f, 440f, 415.30f, 0f, 349.23f, 329.63f, 293.66f, 0f, 261.63f, 293.66f, 329.63f, 0f, 220f, 0f),
      arp = floatArrayOf(146.83f, 220f, 293.66f, 349.23f, 130.81f, 196f, 261.63f, 329.63f, 116.54f, 174.61f, 233.08f, 293.66f, 110f, 164.81f, 220f, 277.18f),
      bass = floatArrayOf(73.42f, 73.42f, 0f, 73.42f, 65.41f, 65.41f, 0f, 65.41f, 58.27f, 58.27f, 0f, 58.27f, 55f, 55f, 0f, 55f),
      drums = intArrayOf(1, 0, 3, 0, 2, 0, 3, 0, 1, 0, 3, 0, 2, 0, 3, 3),
      duty = 0.5,
      leadDecay = 1.8f,
      leadGain = 0.13f,
    ),
    // Season 1: Cursed Spring — Melancholic Gothic Castlevania Drive (D Harmonic Minor)
    MusicMode.SPRING to MusicPattern(
      stepSec = 0.155f,
      lead = floatArrayOf(
        293.66f, 349.23f, 440f, 415.30f, 440f, 523.25f, 440f, 349.23f,
        329.63f, 293.66f, 261.63f, 293.66f, 349.23f, 329.63f, 277.18f, 220f,
      ),
      arp = floatArrayOf(
        146.83f, 220f, 293.66f, 220f, 146.83f, 220f, 293.66f, 220f,
        130.81f, 196f, 261.63f, 196f, 110f, 164.81f, 220f, 277.18f,
      ),
      bass = floatArrayOf(73.42f, 146.83f, 73.42f, 146.83f, 65.41f, 130.81f, 55f, 110f),
      drums = intArrayOf(1, 3, 2, 3, 1, 1, 2, 3),
      duty = 0.25,
      leadDecay = 2.6f,
    ),
    // Season 2: Scorched Summer — Blazing Phrygian Dominant Inferno (E Phrygian Dominant)
    MusicMode.SUMMER to MusicPattern(
      stepSec = 0.135f,
      lead = floatArrayOf(
        329.63f, 349.23f, 415.30f, 440f, 493.88f, 440f, 415.30f, 349.23f,
        329.63f, 349.23f, 415.30f, 349.23f, 329.63f, 293.66f, 246.94f, 329.63f,
      ),
      arp = floatArrayOf(
        164.81f, 207.65f, 246.94f, 329.63f, 174.61f, 220f, 261.63f, 349.23f,
        164.81f, 207.65f, 246.94f, 329.63f, 146.83f, 174.61f, 220f, 293.66f,
      ),
      bass = floatArrayOf(82.41f, 82.41f, 164.81f, 82.41f, 87.31f, 87.31f, 174.61f, 73.42f),
      drums = intArrayOf(1, 1, 2, 3, 1, 3, 2, 1),
      duty = 0.18,
      leadDecay = 3.0f,
      leadGain = 0.16f,
      bassGain = 0.24f,
    ),
    // Season 3: Haunted Autumn — Eerie Spectral Lantern Waltz (C Minor / Diminished)
    MusicMode.AUTUMN to MusicPattern(
      stepSec = 0.175f,
      lead = floatArrayOf(
        261.63f, 0f, 311.13f, 392f, 369.99f, 311.13f, 293.66f, 261.63f,
        246.94f, 293.66f, 349.23f, 392f, 466.16f, 392f, 311.13f, 246.94f,
      ),
      arp = floatArrayOf(
        130.81f, 196f, 261.63f, 311.13f, 123.47f, 185f, 246.94f, 293.66f,
        116.54f, 174.61f, 233.08f, 293.66f, 123.47f, 196f, 246.94f, 311.13f,
      ),
      bass = floatArrayOf(65.41f, 130.81f, 65.41f, 98f, 58.27f, 116.54f, 61.74f, 123.47f),
      drums = intArrayOf(1, 3, 0, 2, 3, 1, 2, 3),
      duty = 0.5,
      leadDecay = 2.0f,
      arpGain = 0.13f,
    ),
    // Season 4: Eternal Winter — Crystalline Glacial Cathedral Anthem (F# Minor)
    MusicMode.WINTER to MusicPattern(
      stepSec = 0.165f,
      lead = floatArrayOf(
        369.99f, 440f, 554.37f, 493.88f, 554.37f, 659.25f, 587.33f, 554.37f,
        493.88f, 440f, 369.99f, 440f, 493.88f, 440f, 349.23f, 277.18f,
      ),
      arp = floatArrayOf(
        185f, 277.18f, 369.99f, 440f, 164.81f, 246.94f, 329.63f, 493.88f,
        146.83f, 220f, 293.66f, 440f, 138.59f, 207.65f, 277.18f, 369.99f,
      ),
      bass = floatArrayOf(92.50f, 185f, 92.50f, 185f, 82.41f, 164.81f, 73.42f, 138.59f),
      drums = intArrayOf(1, 3, 3, 2, 1, 3, 2, 3),
      duty = 0.35,
      leadDecay = 1.9f,
      arpGain = 0.14f,
    ),
    // Dragon Boss Fight: Intense Double-Kick Symphonic Boss Battle!
    MusicMode.BOSS to MusicPattern(
      stepSec = 0.115f,
      lead = floatArrayOf(
        293.66f, 293.66f, 440f, 415.30f, 392f, 349.23f, 329.63f, 349.23f,
        293.66f, 0f, 523.25f, 493.88f, 440f, 392f, 349.23f, 587.33f,
      ),
      arp = floatArrayOf(
        146.83f, 220f, 293.66f, 349.23f, 130.81f, 196f, 261.63f, 329.63f,
        116.54f, 174.61f, 233.08f, 293.66f, 110f, 164.81f, 220f, 277.18f,
      ),
      bass = floatArrayOf(73.42f, 73.42f, 146.83f, 73.42f, 65.41f, 65.41f, 130.81f, 82.41f),
      drums = intArrayOf(1, 1, 2, 1, 1, 3, 2, 1),
      duty = 0.15,
      leadDecay = 2.8f,
      leadGain = 0.17f,
      bassGain = 0.25f,
    ),
    // Victory Fanfare
    MusicMode.VICTORY to MusicPattern(
      stepSec = 0.18f,
      lead = floatArrayOf(293.66f, 369.99f, 440f, 587.33f, 554.37f, 587.33f, 659.25f, 880f),
      arp = floatArrayOf(146.83f, 220f, 293.66f, 369.99f, 196f, 293.66f, 392f, 493.88f),
      bass = floatArrayOf(73.42f, 146.83f, 98f, 146.83f, 110f, 164.81f, 73.42f, 146.83f),
      drums = intArrayOf(1, 3, 2, 3, 1, 3, 2, 1),
      duty = 0.4,
      leadDecay = 1.6f,
    ),
  )

  // --- SFX Synthesis Helpers ---
  private fun synthToneSlide(
    fStart: Float,
    fEnd: Float,
    dur: Float,
    vol: Float,
    wave: Int,
  ): FloatArray {
    val count = (SAMPLE_RATE * dur).toInt()
    val out = FloatArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toFloat() / count
      val freq = fStart + (fEnd - fStart) * t
      phase += freq / SAMPLE_RATE.toDouble()
      if (phase >= 1.0) phase -= 1.0
      val s = when (wave) {
        0 -> (1.0 - 4.0 * abs(phase - 0.5)).toFloat()
        1 -> if (phase < 0.5) 1f else -1f
        else -> (2.0 * phase - 1.0).toFloat()
      }
      val env = (1f - t) * (t / 0.06f).coerceAtMost(1f)
      out[i] = s * env * vol
    }
    return out
  }

  private fun synthNoise(dur: Float, vol: Float, hp: Boolean): FloatArray {
    val count = (SAMPLE_RATE * dur).toInt()
    val out = FloatArray(count)
    var prev = 0f
    for (i in 0 until count) {
      val t = i.toFloat() / count
      val n = Random.nextFloat() * 2f - 1f
      val filtered = if (hp) n - prev * 0.7f else (n + prev) * 0.5f
      prev = n
      out[i] = filtered * (1f - t) * vol
    }
    return out
  }

  private fun synthCombo(a: FloatArray, b: FloatArray): FloatArray {
    val len = maxOf(a.size, b.size)
    return FloatArray(len) { i ->
      (if (i < a.size) a[i] else 0f) + (if (i < b.size) b[i] else 0f)
    }
  }

  private fun synthNotes(freqs: FloatArray, noteDur: Float, vol: Float, wave: Int): FloatArray {
    val perNote = (SAMPLE_RATE * noteDur).toInt()
    val out = FloatArray(perNote * freqs.size)
    freqs.forEachIndexed { idx, freq ->
      val seg = synthToneSlide(freq, freq, noteDur, vol, wave)
      System.arraycopy(seg, 0, out, idx * perNote, seg.size)
    }
    return out
  }

  private fun synthDragonRoar(): FloatArray {
    val dur = 0.52f
    val count = (SAMPLE_RATE * dur).toInt()
    val out = FloatArray(count)
    var phase = 0.0
    var subPhase = 0.0
    for (i in 0 until count) {
      val t = i.toFloat() / count
      val growl = sin(2.0 * PI * 38.0 * t).toFloat() * 14f
      val freq = 115f - 58f * t + growl
      phase += freq / SAMPLE_RATE.toDouble()
      subPhase += (freq * 0.5f) / SAMPLE_RATE.toDouble()
      if (phase >= 1.0) phase -= 1.0
      if (subPhase >= 1.0) subPhase -= 1.0
      val saw = (2.0 * phase - 1.0).toFloat()
      val sub = sin(2.0 * PI * subPhase).toFloat()
      val grit = (Random.nextFloat() * 2f - 1f) * 0.35f
      val env = (t / 0.1f).coerceAtMost(1f) * exp((-t * 2.8).toDouble()).toFloat()
      out[i] = (saw * 0.45f + sub * 0.45f + grit) * env * 0.34f
    }
    return out
  }

  private fun synthDragonFire(): FloatArray {
    val dur = 0.48f
    val count = (SAMPLE_RATE * dur).toInt()
    val out = FloatArray(count)
    var prev = 0f
    var prev2 = 0f
    var cracklePhase = 0.0
    for (i in 0 until count) {
      val t = i.toFloat() / count
      val raw = Random.nextFloat() * 2f - 1f
      // Warm roaring low-mid bandpass flame jet
      val flame = (raw * 0.45f + prev * 0.35f + prev2 * 0.20f)
      prev2 = prev
      prev = raw
      cracklePhase += (160f + 120f * sin(t * 25.0)) / SAMPLE_RATE
      if (cracklePhase >= 1.0) cracklePhase -= 1.0
      val whoosh = (2.0 * cracklePhase - 1.0).toFloat() * 0.18f
      val env = (t / 0.08f).coerceAtMost(1f) * (1f - t * 0.85f)
      out[i] = (flame + whoosh) * env * 0.36f
    }
    return out
  }
}
