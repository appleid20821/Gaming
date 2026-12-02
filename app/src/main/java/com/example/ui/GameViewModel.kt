package com.example.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import com.example.audio.SoundEngine
import com.example.game.GameEngine

class GameViewModel(app: Application) : AndroidViewModel(app) {
  private val vibrator: Vibrator? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
      vm?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
  }.getOrNull()

  val soundEngine = SoundEngine()
  val engine = GameEngine(
    sound = soundEngine,
    onHaptic = { ms -> vibrate(ms) },
  )

  private fun vibrate(ms: Int) {
    val v = vibrator ?: return
    if (!v.hasVibrator()) return
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        v.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
      } else {
        @Suppress("DEPRECATION")
        v.vibrate(ms.toLong())
      }
    }
  }

  fun onAppPause() {
    soundEngine.onAppPause()
  }

  fun onAppResume() {
    soundEngine.onAppResume()
  }

  override fun onCleared() {
    super.onCleared()
    soundEngine.release()
  }
}
