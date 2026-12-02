package com.example

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameScreen
import com.example.ui.GameOverlays
import com.example.ui.GameViewModel
import com.example.ui.TopHudAndAudioBar
import com.example.ui.VirtualGamepadOverlay
import com.example.ui.renderGameWorld
import com.example.ui.theme.BloodAndBriarTheme

class MainActivity : ComponentActivity() {
  private val viewModel: GameViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      BloodAndBriarTheme {
        BloodAndBriarApp(viewModel = viewModel)
      }
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val engine = viewModel.engine
    val sound = viewModel.soundEngine
    val down = event.action == KeyEvent.ACTION_DOWN
    val up = event.action == KeyEvent.ACTION_UP

    if (engine.screen == GameScreen.PLAYING ||
      engine.screen == GameScreen.PAUSED ||
      engine.screen == GameScreen.FATALITY
    ) {
      val handled = when (event.keyCode) {
        KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> {
          if (down) engine.keyLeft = true else if (up) engine.keyLeft = false
          true
        }
        KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> {
          if (down) engine.keyRight = true else if (up) engine.keyRight = false
          true
        }
        KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> {
          if (down) engine.keyDown = true else if (up) engine.keyDown = false
          true
        }
        KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_SPACE -> {
          if (down && event.repeatCount == 0) {
            if (engine.screen == GameScreen.FATALITY) engine.skipOrContinueFatality()
            else engine.pressJump()
          } else if (up) {
            engine.releaseJump()
          }
          true
        }
        KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_J -> {
          if (down && event.repeatCount == 0) engine.pressBolt()
          true
        }
        KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_K -> {
          if (down && event.repeatCount == 0) engine.pressDash()
          true
        }
        KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_L -> {
          if (down && event.repeatCount == 0) engine.pressAssist()
          true
        }
        KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_SHIFT_LEFT -> {
          if (down && event.repeatCount == 0) engine.switchCompanion()
          true
        }
        KeyEvent.KEYCODE_Q -> {
          if (down && event.repeatCount == 0) engine.switchWeapon()
          true
        }
        KeyEvent.KEYCODE_N -> {
          if (down && event.repeatCount == 0) engine.toggleDayNight()
          true
        }
        KeyEvent.KEYCODE_B -> {
          if (down && event.repeatCount == 0) engine.toggleAllCompanions()
          true
        }
        KeyEvent.KEYCODE_M -> {
          if (down && event.repeatCount == 0) sound.toggleMusicMute()
          true
        }
        KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_P -> {
          if (down && event.repeatCount == 0) engine.togglePause()
          true
        }
        else -> false
      }
      if (handled) return true
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onPause() {
    super.onPause()
    viewModel.onAppPause()
  }

  override fun onResume() {
    super.onResume()
    viewModel.onAppResume()
  }
}

@Composable
private fun BloodAndBriarApp(viewModel: GameViewModel) {
  val engine = viewModel.engine
  val sound = viewModel.soundEngine
  val hud by engine.hud.collectAsStateWithLifecycle()
  val musicMuted by sound.musicMuted.collectAsStateWithLifecycle()
  val sfxMuted by sound.sfxMuted.collectAsStateWithLifecycle()

  var frameTick by remember { mutableIntStateOf(0) }

  LaunchedEffect(Unit) {
    var lastNanos = 0L
    while (true) {
      withFrameNanos { now ->
        if (lastNanos != 0L) {
          val dt = (now - lastNanos) / 1_000_000_000f
          engine.tick(dt)
        }
        lastNanos = now
        frameTick++
      }
    }
  }

  BackHandler(enabled = hud.screen != GameScreen.TITLE) {
    when (hud.screen) {
      GameScreen.PLAYING -> engine.togglePause()
      GameScreen.PAUSED -> engine.togglePause()
      GameScreen.SELECT, GameScreen.GAMEOVER, GameScreen.VICTORY -> engine.returnToTitle()
      GameScreen.FATALITY -> engine.skipOrContinueFatality()
      GameScreen.REDEEM -> engine.continueAfterRedeem()
      GameScreen.TITLE -> Unit
    }
  }

  val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF06020A)),
  ) {
    if (isLandscape) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .align(Alignment.Center),
      ) {
        frameTick.let { renderGameWorld(engine) }
      }

      if (hud.screen == GameScreen.PLAYING) {
        VirtualGamepadOverlay(
          hud = hud,
          onMoveLeft = { engine.touchLeft = it },
          onMoveRight = { engine.touchRight = it },
          onMoveDown = { engine.touchDown = it },
          onJumpDown = { engine.pressJump() },
          onJumpUp = { engine.releaseJump() },
          onBolt = { engine.pressBolt() },
          onDash = { engine.pressDash() },
          onAssist = { engine.pressAssist() },
        )
      }
    } else {
      Column(modifier = Modifier.fillMaxSize()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(top = 64.dp),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(16f / 9f)
              .border(2.dp, Color(0xFF4F1E46)),
          ) {
            frameTick.let { renderGameWorld(engine) }
          }
        }

        if (hud.screen == GameScreen.PLAYING) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(0.72f),
          ) {
            VirtualGamepadOverlay(
              hud = hud,
              onMoveLeft = { engine.touchLeft = it },
              onMoveRight = { engine.touchRight = it },
              onMoveDown = { engine.touchDown = it },
              onJumpDown = { engine.pressJump() },
              onJumpUp = { engine.releaseJump() },
              onBolt = { engine.pressBolt() },
              onDash = { engine.pressDash() },
              onAssist = { engine.pressAssist() },
            )
          }
        }
      }
    }

    GameOverlays(
      hud = hud,
      musicMuted = musicMuted,
      sfxMuted = sfxMuted,
      onStartGame = { engine.startNewGame() },
      onOpenStageSelect = { engine.openStageSelect() },
      onSelectStage = { s, st -> engine.selectStage(s, st) },
      onResume = { engine.togglePause() },
      onRestart = { engine.restartStage() },
      onReturnTitle = { engine.returnToTitle() },
      onToggleAllCompanions = { engine.toggleAllCompanions() },
      onToggleMusicMute = { sound.toggleMusicMute() },
      onToggleSfxMute = { sound.toggleSfxMute() },
      onToggleDayNight = { engine.toggleDayNight() },
      onSkipFatality = { engine.skipOrContinueFatality() },
      onContinueRedeem = { engine.continueAfterRedeem() },
    )

    if (hud.screen != GameScreen.FATALITY) {
      TopHudAndAudioBar(
        hud = hud,
        musicMuted = musicMuted,
        sfxMuted = sfxMuted,
        onToggleMusicMute = { sound.toggleMusicMute() },
        onToggleSfxMute = { sound.toggleSfxMute() },
        onToggleDayNight = { engine.toggleDayNight() },
        onSwitchWeapon = { engine.switchWeapon() },
        onPause = { engine.togglePause() },
        onSwitchCompanion = { engine.switchCompanion() },
        onToggleAllCompanions = { engine.toggleAllCompanions() },
        showGameplayHud = hud.screen == GameScreen.PLAYING || hud.screen == GameScreen.PAUSED,
        modifier = Modifier.align(Alignment.TopCenter),
      )
    }
  }
}
