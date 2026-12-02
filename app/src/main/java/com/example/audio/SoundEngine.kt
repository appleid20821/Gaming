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

  // Pre-synthesized crisp SFX buffers
  private val sfxJumpBuf = synthToneSlide(240f, 580f, 0.13f, 0.28f, wave = 1)
  private val sfxCastBuf = synthCombo(
    synthToneSlide(640f, 210f, 0.12f, 0.22f, wave = 2),
    synthNoise(0.08f, 0.14f, hp = true),
  )
  private val sfxDashBuf = synthCombo(
    synthNoise(0.15f, 0.22f, hp = true),
    synthToneSlide(310f, 105f, 0.14f, 0.18f, wave = 0),
  )
  private val sfxStompBuf = synthCombo(
    synthToneSlide(185f, 75f, 0.11f, 0.30f, wave = 1),
    synthToneSlide(380f, 560f, 0.09f, 0.18f, wave = 0),
  )
  private val sfxHitBuf = synthCombo(
    synthNoise(0.20f, 0.30f, hp = false),
    synthToneSlide(155f, 48f, 0.22f, 0.28f, wave = 2),
  )
  private val sfxPickupBuf = synthNotes(floatArrayOf(987.77f, 1318.51f), 0.065f, 0.22f, wave = 1)
  private val sfxHealBuf = synthNotes(floatArrayOf(523.25f, 659.25f, 783.99f, 1046.50f), 0.075f, 0.22f, wave = 0)
  private val sfxCompanionBuf = synthNotes(floatArrayOf(523.25f, 659.25f, 783.99f), 0.08f, 0.24f, wave = 1)
  private val sfxDragonRoarBuf = synthDragonRoar()
  private val sfxDragonFireBuf = synthDragonFire()
  private val sfxFatalityStrikeBuf = synthFatalityStrike()
  private val sfxRedeemBuf = synthNotes(
    floatArrayOf(392f, 493.88f, 587.33f, 783.99f, 987.77f, 1174.66f),
    0.09f,
    0.24f,
    wave = 1,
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
  fun playFatalityStrike() = triggerSfx(sfxFatalityStrikeBuf)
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
    // 1. Full Complete Super Mario Bros. NES Multi-Section Music Synthesizer
    musicThread = Thread {
      val track = runCatching { createTrack() }.getOrNull() ?: return@Thread
      musicTrack = track
      runCatching { track.play() }

      val pcm = ShortArray(CHUNK_SAMPLES)
      var leadPhase = 0.0
      var harmPhase = 0.0
      var bassPhase = 0.0
      var lastMode = currentMode
      var step = 0
      var samplesInStep = 0

      val songs = buildMarioSongs()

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

        val song = songs[mode]!!
        val stepSamples = (SAMPLE_RATE * song.stepSec).toInt().coerceAtLeast(1000)

        for (i in 0 until CHUNK_SAMPLES) {
          if (_musicMuted.value) {
            pcm[i] = 0
            samplesInStep++
            if (samplesInStep >= stepSamples) {
              samplesInStep = 0
              step++
            }
            continue
          }

          val totalSteps = song.lead.size
          val macroCycle = (step / totalSteps) % 3
          val idx = step % totalSteps

          val leadBase = song.lead[idx]
          val harmBase = song.harmony[idx]
          val bassBase = song.bass[idx]
          val drum = song.drums[idx]

          val leadFreq = if (macroCycle == 2 && leadBase > 0f && idx >= totalSteps - 64) leadBase * 2f else leadBase
          val harmFreq = harmBase

          val tStep = samplesInStep.toFloat() / stepSamples.toFloat()
          var mix = 0f

          // Voice 1: Classic NES Square Pulse Lead
          if (leadFreq > 0f) {
            leadPhase += leadFreq / SAMPLE_RATE.toDouble()
            if (leadPhase >= 1.0) leadPhase -= 1.0
            val env = (tStep / 0.04f).coerceAtMost(1f) * exp((-tStep * song.leadDecay).toDouble()).toFloat()
            val sq = if (leadPhase < song.duty) 1f else -1f
            mix += sq * env * song.leadGain
          }

          // Voice 2: Classic NES Harmony Pulse Channel
          if (harmFreq > 0f) {
            harmPhase += harmFreq / SAMPLE_RATE.toDouble()
            if (harmPhase >= 1.0) harmPhase -= 1.0
            val env = (tStep / 0.04f).coerceAtMost(1f) * exp((-tStep * 3.0).toDouble()).toFloat()
            val sq2 = if (harmPhase < 0.25) 1f else -1f
            mix += sq2 * env * 0.105f
          }

          // Voice 3: Classic NES Triangle Bass Channel
          if (bassBase > 0f) {
            bassPhase += bassBase / SAMPLE_RATE.toDouble()
            if (bassPhase >= 1.0) bassPhase -= 1.0
            val env = (tStep / 0.04f).coerceAtMost(1f) * exp((-tStep * 2.0).toDouble()).toFloat()
            val triBass = (1.0 - 4.0 * abs(bassPhase - 0.5)).toFloat()
            mix += triBass * env * song.bassGain
          }

          // Voice 4: NES Noise Percussion Channel (Kick=1, Snare=2, Hat=3)
          when (drum) {
            1 -> {
              val kFreq = 135f * exp((-tStep * 16.0).toDouble()).toFloat() + 42f
              val kEnv = exp((-tStep * 10.5).toDouble()).toFloat()
              mix += sin(2.0 * PI * kFreq * (samplesInStep.toDouble() / SAMPLE_RATE)).toFloat() * kEnv * 0.26f
            }
            2 -> {
              val sEnv = exp((-tStep * 15.0).toDouble()).toFloat()
              val noise = Random.nextFloat() * 2f - 1f
              mix += noise * sEnv * 0.15f
            }
            3 -> {
              val hEnv = exp((-tStep * 26.0).toDouble()).toFloat()
              val noise = Random.nextFloat() * 2f - 1f
              mix += noise * hEnv * 0.07f
            }
          }

          val clamped = (mix * 0.76f).coerceIn(-0.95f, 0.95f)
          pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()

          samplesInStep++
          if (samplesInStep >= stepSamples) {
            samplesInStep = 0
            step++
          }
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

  private fun n(midi: Int): Float =
    if (midi <= 0) 0f else (440.0 * Math.pow(2.0, (midi - 69) / 12.0)).toFloat()

  private fun seq(vararg midiNotes: Int): FloatArray =
    FloatArray(midiNotes.size) { n(midiNotes[it]) }

  private fun concat(vararg arrays: FloatArray): FloatArray {
    val total = arrays.sumOf { it.size }
    val out = FloatArray(total)
    var pos = 0
    for (a in arrays) {
      System.arraycopy(a, 0, out, pos, a.size)
      pos += a.size
    }
    return out
  }

  private fun concatInt(vararg arrays: IntArray): IntArray {
    val total = arrays.sumOf { it.size }
    val out = IntArray(total)
    var pos = 0
    for (a in arrays) {
      System.arraycopy(a, 0, out, pos, a.size)
      pos += a.size
    }
    return out
  }

  private fun transpose(arr: FloatArray, semitones: Int): FloatArray {
    val factor = Math.pow(2.0, semitones / 12.0).toFloat()
    return FloatArray(arr.size) { if (arr[it] <= 0f) 0f else arr[it] * factor }
  }

  private class MarioSong(
    val stepSec: Float,
    val lead: FloatArray,
    val harmony: FloatArray,
    val bass: FloatArray,
    val drums: IntArray,
    val duty: Double = 0.25,
    val leadDecay: Float = 2.8f,
    val leadGain: Float = 0.16f,
    val bassGain: Float = 0.25f,
  )

  /**
   * Complete Multi-Section Super Mario Bros. (NES) Soundtrack!
   * Includes full Intro, Main Theme A, Bridge B1, Bridge B2, Section C, Underground, Starman & Castle Boss!
   */
  private fun buildMarioSongs(): Map<MusicMode, MarioSong> {
    // --- FULL SUPER MARIO BROS. OVERWORLD LEAD (8th-note / 16th-note grid) ---
    // Intro: E5 E5 - E5 - C5 E5 - G5 - - - G4 - - -
    val smbIntroL = seq(76, 76, 0, 76, 0, 72, 76, 0, 79, 0, 0, 0, 67, 0, 0, 0)
    val smbIntroH = seq(66, 66, 0, 66, 0, 66, 66, 0, 71, 0, 0, 0, 55, 0, 0, 0)
    val smbIntroB = seq(50, 50, 0, 50, 0, 50, 50, 0, 55, 0, 0, 0, 43, 0, 0, 0)

    // Section A1: C5 - - G4 - - E4 - - A4 - B4 - Bb4 A4 -
    val smbA1L = seq(72, 0, 0, 67, 0, 0, 64, 0, 0, 69, 0, 71, 0, 70, 69, 0)
    val smbA1H = seq(64, 0, 0, 60, 0, 0, 55, 0, 0, 60, 0, 62, 0, 61, 60, 0)
    val smbA1B = seq(48, 0, 0, 43, 0, 0, 40, 0, 0, 45, 0, 47, 0, 46, 45, 0)

    // Section A2: G4 E5 G5 A5 - F5 G5 - E5 - C5 D5 B4 - - -
    val smbA2L = seq(67, 76, 79, 81, 0, 77, 79, 0, 76, 0, 72, 74, 71, 0, 0, 0)
    val smbA2H = seq(60, 67, 72, 77, 0, 74, 76, 0, 72, 0, 69, 71, 67, 0, 0, 0)
    val smbA2B = seq(43, 48, 52, 53, 0, 50, 52, 0, 48, 0, 45, 47, 43, 0, 0, 0)

    // Section B1: - - G5 F#5 F5 D#5 - E5 - G#4 A4 C5 - A4 C5 D5
    val smbB1L = seq(0, 0, 79, 78, 77, 75, 0, 76, 0, 68, 69, 72, 0, 69, 72, 74)
    val smbB1H = seq(0, 0, 76, 75, 74, 72, 0, 72, 0, 64, 65, 69, 0, 64, 67, 69)
    val smbB1B = seq(48, 0, 0, 52, 0, 0, 55, 0, 48, 0, 0, 53, 0, 0, 48, 48)

    // Section B2: - - G5 F#5 F5 D#5 - E5 - C6 - C6 C6 - - -
    val smbB2L = seq(0, 0, 79, 78, 77, 75, 0, 76, 0, 84, 0, 84, 84, 0, 0, 0)
    val smbB2H = seq(0, 0, 76, 75, 74, 72, 0, 72, 0, 79, 0, 79, 79, 0, 0, 0)
    val smbB2B = seq(48, 0, 0, 56, 0, 0, 58, 0, 60, 0, 0, 0, 48, 0, 0, 0)

    // Section B3 (ending): - - D#5 - - D5 - - C5 - - - - - - -
    val smbB3L = seq(0, 0, 75, 0, 0, 74, 0, 0, 72, 0, 0, 0, 0, 0, 0, 0)
    val smbB3H = seq(0, 0, 68, 0, 0, 67, 0, 0, 64, 0, 0, 0, 0, 0, 0, 0)
    val smbB3B = seq(48, 0, 56, 0, 0, 55, 0, 0, 48, 0, 0, 43, 48, 0, 0, 0)

    // Section C1: C5 C5 - C5 - C5 D5 - E5 C5 - A4 G4 - - -
    val smbC1L = seq(72, 72, 0, 72, 0, 72, 74, 0, 76, 72, 0, 69, 67, 0, 0, 0)
    val smbC1H = seq(68, 68, 0, 68, 0, 68, 70, 0, 72, 67, 0, 64, 60, 0, 0, 0)
    val smbC1B = seq(44, 0, 51, 0, 56, 0, 43, 0, 48, 0, 43, 0, 48, 0, 0, 0)

    // Section C2: C5 C5 - C5 - C5 D5 E5 - - - - - - - -
    val smbC2L = seq(72, 72, 0, 72, 0, 72, 74, 76, 0, 0, 0, 0, 0, 0, 0, 0)
    val smbC2H = seq(68, 68, 0, 68, 0, 68, 70, 72, 0, 0, 0, 0, 0, 0, 0, 0)
    val smbC2B = seq(44, 0, 51, 0, 56, 0, 43, 0, 48, 0, 0, 43, 48, 0, 0, 0)

    // Section D (End bridge): E5 C5 - G4 - - G#4 - A4 F5 - F5 A4 - - -
    val smbD1L = seq(76, 72, 0, 67, 0, 0, 68, 0, 69, 77, 0, 77, 69, 0, 0, 0)
    val smbD1H = seq(72, 67, 0, 64, 0, 0, 65, 0, 65, 72, 0, 72, 65, 0, 0, 0)
    val smbD1B = seq(48, 0, 43, 0, 40, 0, 41, 0, 45, 0, 53, 0, 45, 0, 41, 0)

    // Section D2: B4 A5 A5 A5 G5 F5 E5 C5 - A4 G4 - - -
    val smbD2L = seq(71, 81, 81, 81, 79, 77, 76, 72, 0, 69, 67, 0, 0, 0, 0, 0)
    val smbD2H = seq(67, 77, 77, 77, 76, 74, 72, 67, 0, 64, 60, 0, 0, 0, 0, 0)
    val smbD2B = seq(43, 55, 0, 55, 55, 53, 52, 48, 0, 43, 48, 0, 43, 48, 0, 0)

    // Underground Theme (Mario 1-2) for spooky sections!
    val ug1L = seq(60, 72, 57, 69, 58, 70, 0, 0, 60, 72, 57, 69, 58, 70, 0, 0)
    val ug2L = seq(53, 65, 50, 62, 51, 63, 0, 0, 53, 65, 50, 62, 51, 63, 0, 0)
    val ug3L = seq(63, 62, 61, 60, 63, 62, 56, 55, 61, 60, 66, 65, 64, 70, 69, 68)
    val ugB  = seq(48, 60, 45, 57, 46, 58, 0, 0, 48, 60, 45, 57, 46, 58, 0, 0)

    // Starman / Bowser Castle Arpeggio Theme
    val starL = seq(72, 72, 72, 0, 72, 0, 72, 72, 71, 71, 71, 0, 71, 0, 71, 71)
    val cas1L = seq(67, 71, 74, 71, 67, 71, 74, 71, 68, 72, 75, 72, 68, 72, 75, 72)
    val cas2L = seq(69, 73, 76, 73, 69, 73, 76, 73, 68, 72, 75, 72, 67, 71, 74, 71)
    val casB  = seq(43, 0, 47, 0, 50, 0, 47, 0, 44, 0, 48, 0, 51, 0, 48, 0)

    val smbDrumA = intArrayOf(1, 0, 3, 2, 1, 0, 3, 2, 1, 0, 3, 2, 1, 3, 2, 3)
    val smbDrumB = intArrayOf(1, 3, 2, 3, 1, 1, 2, 3, 1, 3, 2, 3, 1, 2, 2, 2)

    // COMPLETE FULL SUPER MARIO BROS OVERWORLD ARRANGEMENT (208 steps -> ~30s per pass x3 variations!)
    val fullMarioOverworldLead = concat(
      smbIntroL,
      smbA1L, smbA2L, smbA1L, smbA2L,
      smbB1L, smbB2L, smbB1L, smbB3L,
      smbC1L, smbC2L, smbC1L, smbIntroL,
      smbD1L, smbD2L, smbD1L, smbD2L,
    )
    val fullMarioOverworldHarm = concat(
      smbIntroH,
      smbA1H, smbA2H, smbA1H, smbA2H,
      smbB1H, smbB2H, smbB1H, smbB3H,
      smbC1H, smbC2H, smbC1H, smbIntroH,
      smbD1H, smbD2H, smbD1H, smbD2H,
    )
    val fullMarioOverworldBass = concat(
      smbIntroB,
      smbA1B, smbA2B, smbA1B, smbA2B,
      smbB1B, smbB2B, smbB1B, smbB3B,
      smbC1B, smbC2B, smbC1B, smbIntroB,
      smbD1B, smbD2B, smbD1B, smbD2B,
    )
    val fullMarioDrums = concatInt(
      smbDrumA,
      smbDrumA, smbDrumB, smbDrumA, smbDrumB,
      smbDrumA, smbDrumB, smbDrumA, smbDrumB,
      smbDrumA, smbDrumB, smbDrumA, smbDrumB,
      smbDrumA, smbDrumB, smbDrumA, smbDrumB,
    )

    // Summer: Full Mario Overworld shifted +2 semitones + energetic Castle/Star bridge
    val sumLead = concat(
      transpose(smbIntroL, 2),
      transpose(smbA1L, 2), transpose(smbA2L, 2),
      transpose(smbB1L, 2), transpose(smbB2L, 2),
      transpose(smbC1L, 2), transpose(smbD1L, 2), transpose(smbD2L, 2),
      transpose(starL, 2), transpose(cas1L, 2),
    )
    val sumHarm = concat(
      transpose(smbIntroH, 2),
      transpose(smbA1H, 2), transpose(smbA2H, 2),
      transpose(smbB1H, 2), transpose(smbB2H, 2),
      transpose(smbC1H, 2), transpose(smbD1H, 2), transpose(smbD2H, 2),
      transpose(starL, -3), transpose(cas2L, 2),
    )
    val sumBass = concat(
      transpose(smbIntroB, 2),
      transpose(smbA1B, 2), transpose(smbA2B, 2),
      transpose(smbB1B, 2), transpose(smbB2B, 2),
      transpose(smbC1B, 2), transpose(smbD1B, 2), transpose(smbD2B, 2),
      transpose(ugB, 2), transpose(casB, 2),
    )
    val sumDrums = concatInt(
      smbDrumB, smbDrumB, smbDrumA, smbDrumB, smbDrumB, smbDrumA, smbDrumB, smbDrumB, smbDrumB, smbDrumB,
    )

    // Autumn: Mario Underground + Overworld B/C Spooky Medley
    val autLead = concat(ug1L, ug1L, ug2L, ug3L, smbB1L, smbB2L, smbB1L, smbB3L, smbC1L, smbD2L)
    val autHarm = concat(transpose(ug1L, -12), transpose(ug1L, -12), transpose(ug2L, -12), transpose(ug3L, -12), smbB1H, smbB2H, smbB1H, smbB3H, smbC1H, smbD2H)
    val autBass = concat(ugB, ugB, transpose(ugB, -7), ugB, smbB1B, smbB2B, smbB1B, smbB3B, smbC1B, smbD2B)
    val autDrums = concatInt(smbDrumA, smbDrumB, smbDrumA, smbDrumB, smbDrumA, smbDrumB, smbDrumA, smbDrumB, smbDrumA, smbDrumB)

    // Winter: Mario Overworld +5 semitones crystalline bell timbre
    val winLead = transpose(fullMarioOverworldLead, 5)
    val winHarm = transpose(fullMarioOverworldHarm, 5)
    val winBass = transpose(fullMarioOverworldBass, 5)

    // Boss: Bowser Castle + Starman + Urgent Mario Theme!
    val bosLead = concat(cas1L, cas2L, cas1L, cas2L, transpose(smbB1L, -2), transpose(smbB2L, -2), starL, transpose(smbD2L, -2))
    val bosHarm = concat(transpose(cas1L, -5), transpose(cas2L, -5), transpose(cas1L, -5), transpose(cas2L, -5), transpose(smbB1H, -2), transpose(smbB2H, -2), transpose(starL, -5), transpose(smbD2H, -2))
    val bosBass = concat(casB, casB, casB, casB, transpose(smbB1B, -2), transpose(smbB2B, -2), ugB, transpose(smbD2B, -2))
    val bosDrums = concatInt(smbDrumB, smbDrumB, smbDrumB, smbDrumB, smbDrumB, smbDrumB, smbDrumB, smbDrumB)

    // Victory: Classic Flagpole / Course Clear Medley!
    val vicLead = concat(
      seq(67, 72, 76, 79, 84, 88, 91, 0, 88, 0, 68, 72, 75, 80, 84, 87),
      seq(92, 0, 87, 0, 70, 74, 77, 82, 86, 89, 94, 0, 94, 94, 94, 96),
      smbD1L, smbD2L,
    )
    val vicHarm = concat(
      seq(55, 60, 64, 67, 72, 76, 79, 0, 76, 0, 56, 60, 63, 68, 72, 75),
      seq(80, 0, 75, 0, 58, 62, 65, 70, 74, 77, 82, 0, 82, 82, 82, 84),
      smbD1H, smbD2H,
    )
    val vicBass = concat(smbIntroB, smbA2B, smbD1B, smbD2B)
    val vicDrums = concatInt(smbDrumB, smbDrumB, smbDrumA, smbDrumB)

    return mapOf(
      MusicMode.MENU to MarioSong(0.140f, fullMarioOverworldLead, fullMarioOverworldHarm, fullMarioOverworldBass, fullMarioDrums),
      MusicMode.SPRING to MarioSong(0.132f, fullMarioOverworldLead, fullMarioOverworldHarm, fullMarioOverworldBass, fullMarioDrums),
      MusicMode.SUMMER to MarioSong(0.125f, sumLead, sumHarm, sumBass, sumDrums, duty = 0.20),
      MusicMode.AUTUMN to MarioSong(0.138f, autLead, autHarm, autBass, autDrums, duty = 0.50),
      MusicMode.WINTER to MarioSong(0.135f, winLead, winHarm, winBass, fullMarioDrums, duty = 0.35),
      MusicMode.BOSS to MarioSong(0.112f, bosLead, bosHarm, bosBass, bosDrums, duty = 0.15, leadGain = 0.18f, bassGain = 0.26f),
      MusicMode.VICTORY to MarioSong(0.135f, vicLead, vicHarm, vicBass, vicDrums),
    )
  }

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

  private fun synthFatalityStrike(): FloatArray {
    val dur = 0.85f
    val count = (SAMPLE_RATE * dur).toInt()
    val out = FloatArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toFloat() / count
      val sweep = if (t < 0.25f) 900f - 650f * (t / 0.25f) else 140f - 90f * ((t - 0.25f) / 0.75f)
      phase += sweep / SAMPLE_RATE.toDouble()
      if (phase >= 1.0) phase -= 1.0
      val tone = (2.0 * phase - 1.0).toFloat()
      val boom = (Random.nextFloat() * 2f - 1f) * exp((-t * 4.0).toDouble()).toFloat()
      val env = exp((-t * 2.4).toDouble()).toFloat()
      out[i] = (tone * 0.55f + boom * 0.65f) * env * 0.42f
    }
    return out
  }
}
