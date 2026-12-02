package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameData
import com.example.game.HudSnapshot
import com.example.ui.theme.EmberSecondary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.ManaViolet
import com.example.ui.theme.SpectralTertiary

@Composable
fun TopHudAndAudioBar(
  hud: HudSnapshot,
  musicMuted: Boolean,
  sfxMuted: Boolean,
  onToggleMusicMute: () -> Unit,
  onToggleSfxMute: () -> Unit,
  onToggleDayNight: () -> Unit,
  onSwitchWeapon: () -> Unit,
  onPause: () -> Unit,
  onSwitchCompanion: () -> Unit,
  onToggleAllCompanions: () -> Unit,
  showGameplayHud: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 10.dp, vertical = 6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      // Left: Player HP, Mana, Weapon & Score when playing
      if (showGameplayHud) {
        Surface(
          color = Color(0xCC120618),
          shape = RoundedCornerShape(10.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6B2D5C)),
        ) {
          Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              repeat(hud.maxHp) { i ->
                Box(
                  modifier = Modifier
                    .padding(end = 3.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (i < hud.hp) Color(0xFFE6396E) else Color(0xFF331B2B)),
                )
              }
              if (hud.shieldActive) {
                Spacer(Modifier.width(4.dp))
                Box(
                  modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(GoldAccent),
                )
              }
              Spacer(Modifier.width(6.dp))
              Text(
                text = "S${hud.currentStage} ${hud.score}p",
                style = MaterialTheme.typography.labelMedium,
                fontSize = 10.sp,
                color = Color(0xFFF6D6E8),
              )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              LinearProgressIndicator(
                progress = { (hud.mana / hud.maxMana).coerceIn(0f, 1f) },
                modifier = Modifier
                  .width(96.dp)
                  .height(6.dp)
                  .clip(RoundedCornerShape(3.dp)),
                color = ManaViolet,
                trackColor = Color(0xFF231330),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = hud.currentWeapon.shortTag,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = hud.currentWeapon.color,
              )
            }
          }
        }
      } else {
        Spacer(Modifier.width(1.dp))
      }

      // Right: Day/Night + Dedicated Music Mute + SFX Mute + Game Controls
      Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Day / Night Toggle Button
        SmallControlPill(
          label = if (hud.isDayMode) "DAY" else "NIGHT",
          highlighted = hud.isDayMode,
          icon = if (hud.isDayMode) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
          onClick = onToggleDayNight,
          testTag = "day_night_button",
        )

        // Dedicated MUSIC ONLY Mute Button
        AudioTogglePill(
          label = if (musicMuted) "Music OFF" else "Music",
          isMuted = musicMuted,
          icon = if (musicMuted) Icons.Filled.MusicOff else Icons.Filled.MusicNote,
          activeColor = Color(0xFFE84A84),
          onClick = onToggleMusicMute,
          testTag = "music_mute_button",
        )

        // Separate SFX Mute Button
        AudioTogglePill(
          label = if (sfxMuted) "SFX OFF" else "SFX",
          isMuted = sfxMuted,
          icon = if (sfxMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
          activeColor = SpectralTertiary,
          onClick = onToggleSfxMute,
          testTag = "sfx_mute_button",
        )

        if (showGameplayHud) {
          if (hud.unlockedWeaponCount > 1) {
            SmallControlPill(
              label = "WPN",
              highlighted = false,
              icon = Icons.Filled.SwapHoriz,
              onClick = onSwitchWeapon,
              testTag = "switch_weapon_button",
            )
          }
          SmallControlPill(
            label = "ALL",
            highlighted = hud.debugAllCompanions,
            icon = Icons.Filled.AutoAwesome,
            onClick = onToggleAllCompanions,
            testTag = "unlock_companions_button",
          )
          if (hud.activeCompanions.isNotEmpty()) {
            SmallControlPill(
              label = "KITTY",
              highlighted = false,
              icon = Icons.Filled.SwapHoriz,
              onClick = onSwitchCompanion,
              testTag = "switch_companion_button",
            )
          }
          SmallControlPill(
            label = "PAUSE",
            highlighted = false,
            icon = Icons.Filled.Pause,
            onClick = onPause,
            testTag = "pause_button",
          )
        }
      }
    }

    // Dragon Boss Health Bar
    if (showGameplayHud && hud.bossName != null) {
      Spacer(Modifier.height(6.dp))
      Surface(
        color = Color(0xCC160614),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, hud.bossColor),
        modifier = Modifier
          .fillMaxWidth(0.76f)
          .align(Alignment.CenterHorizontally),
      ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = hud.bossName,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = Color(0xFFFFDCEB),
            )
            Text(
              text = if (hud.bossPhase == 2) "ENRAGED" else "${hud.bossHp}/${hud.bossMaxHp}",
              style = MaterialTheme.typography.labelMedium,
              color = hud.bossColor,
            )
          }
          Spacer(Modifier.height(3.dp))
          LinearProgressIndicator(
            progress = { (hud.bossHp.toFloat() / hud.bossMaxHp.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(3.dp)),
            color = hud.bossColor,
            trackColor = Color(0xFF2D0C1B),
          )
        }
      }
    }
  }
}

@Composable
private fun AudioTogglePill(
  label: String,
  isMuted: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  activeColor: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = if (isMuted) Color(0xCC2B1220) else Color(0xCC190B24),
    border = androidx.compose.foundation.BorderStroke(
      1.dp,
      if (isMuted) Color(0xFF7D3B56) else activeColor.copy(alpha = 0.85f),
    ),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (isMuted) Color(0xFFB58DA1) else activeColor,
        modifier = Modifier.size(15.dp),
      )
      Spacer(Modifier.width(3.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 9.sp,
        color = if (isMuted) Color(0xFFB58DA1) else Color(0xFFFCE6F2),
      )
    }
  }
}

@Composable
private fun SmallControlPill(
  label: String,
  highlighted: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = if (highlighted) Color(0xCC5E1A48) else Color(0xCC190B24),
    border = androidx.compose.foundation.BorderStroke(
      1.dp,
      if (highlighted) GoldAccent else Color(0xFF7D3B68),
    ),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (highlighted) GoldAccent else Color(0xFFF5CBE2),
        modifier = Modifier.size(14.dp),
      )
      Spacer(Modifier.width(3.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 9.sp,
        color = Color(0xFFFCE6F2),
      )
    }
  }
}

@Composable
fun VirtualGamepadOverlay(
  hud: HudSnapshot,
  onMoveLeft: (Boolean) -> Unit,
  onMoveRight: (Boolean) -> Unit,
  onMoveDown: (Boolean) -> Unit,
  onJumpDown: () -> Unit,
  onJumpUp: () -> Unit,
  onBolt: () -> Unit,
  onDash: () -> Unit,
  onAssist: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .navigationBarsPadding()
      .padding(horizontal = 16.dp, vertical = 14.dp),
  ) {
    TouchDPad(
      onLeft = onMoveLeft,
      onRight = onMoveRight,
      onDown = onMoveDown,
      modifier = Modifier
        .align(Alignment.BottomStart)
        .size(136.dp),
    )

    val activeComp = hud.activeCompanions.getOrNull(
      if (hud.activeCompanions.isEmpty()) 0 else hud.selectedCompIdx % hud.activeCompanions.size,
    )
    val assistReady = activeComp != null && activeComp.cd <= 0f
    val assistSub = when {
      activeComp == null -> "NONE"
      activeComp.cd > 0f -> "${kotlin.math.ceil(activeComp.cd).toInt()}s"
      else -> GameData.COMPANION_DEFS.first { it.id == activeComp.id }.id.uppercase()
    }

    Box(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .size(width = 164.dp, height = 148.dp),
    ) {
      HoldActionCircle(
        label = "JUMP",
        sub = "W",
        size = 66.dp,
        borderColor = Color(0xFFFF80B5),
        onPress = onJumpDown,
        onRelease = onJumpUp,
        testTag = "btn_jump",
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .offset(x = (-4).dp, y = (-4).dp),
      )
      HoldActionCircle(
        label = hud.currentWeapon.shortTag,
        sub = "Z",
        size = 56.dp,
        borderColor = hud.currentWeapon.color,
        onPress = onBolt,
        onRelease = {},
        testTag = "btn_bolt",
        modifier = Modifier
          .align(Alignment.BottomStart)
          .offset(x = 12.dp, y = (-12).dp),
      )
      HoldActionCircle(
        label = "DASH",
        sub = "X",
        size = 52.dp,
        borderColor = EmberSecondary,
        onPress = onDash,
        onRelease = {},
        testTag = "btn_dash",
        modifier = Modifier
          .align(Alignment.TopStart)
          .offset(x = 16.dp, y = 10.dp),
      )
      HoldActionCircle(
        label = "SKILL",
        sub = assistSub,
        size = 54.dp,
        borderColor = if (assistReady) SpectralTertiary else Color(0xFF6B5975),
        onPress = onAssist,
        onRelease = {},
        testTag = "btn_assist",
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = (-8).dp, y = 4.dp),
      )
    }
  }
}

@Composable
private fun TouchDPad(
  onLeft: (Boolean) -> Unit,
  onRight: (Boolean) -> Unit,
  onDown: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var leftActive by remember { mutableStateOf(false) }
  var rightActive by remember { mutableStateOf(false) }
  var downActive by remember { mutableStateOf(false) }

  val latestOnLeft by rememberUpdatedState(onLeft)
  val latestOnRight by rememberUpdatedState(onRight)
  val latestOnDown by rememberUpdatedState(onDown)

  DisposableEffect(Unit) {
    onDispose {
      latestOnLeft(false)
      latestOnRight(false)
      latestOnDown(false)
    }
  }

  fun updateFromOffset(x: Float, y: Float, w: Float, h: Float) {
    val dx = x - w / 2f
    val dy = y - h / 2f
    val r = w / 2f
    val l = dx < -r * 0.16f
    val ri = dx > r * 0.16f
    val d = dy > r * 0.32f
    if (l != leftActive) {
      leftActive = l; latestOnLeft(l)
    }
    if (ri != rightActive) {
      rightActive = ri; latestOnRight(ri)
    }
    if (d != downActive) {
      downActive = d; latestOnDown(d)
    }
  }

  Box(
    modifier = modifier
      .clip(CircleShape)
      .background(Color(0x66190922))
      .border(2.dp, Color(0x88BA4680), CircleShape)
      .testTag("dpad_pad")
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          updateFromOffset(down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat())
          do {
            val event = awaitPointerEvent()
            val pointer = event.changes.firstOrNull { it.id == down.id }
            if (pointer == null || !pointer.pressed) {
              break
            }
            updateFromOffset(pointer.position.x, pointer.position.y, size.width.toFloat(), size.height.toFloat())
          } while (true)
          if (leftActive) { leftActive = false; latestOnLeft(false) }
          if (rightActive) { rightActive = false; latestOnRight(false) }
          if (downActive) { downActive = false; latestOnDown(false) }
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "◀",
      color = if (leftActive) Color.White else Color(0xFFF2C4DC),
      fontSize = 18.sp,
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 16.dp),
    )
    Text(
      text = "▶",
      color = if (rightActive) Color.White else Color(0xFFF2C4DC),
      fontSize = 18.sp,
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(end = 16.dp),
    )
    Text(
      text = "▼",
      color = if (downActive) Color.White else Color(0xBBF2C4DC),
      fontSize = 15.sp,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 12.dp),
    )
    Box(
      modifier = Modifier
        .size(22.dp)
        .clip(CircleShape)
        .border(1.5.dp, Color(0x66BA4680), CircleShape),
    )
  }
}

@Composable
private fun HoldActionCircle(
  label: String,
  sub: String,
  size: Dp,
  borderColor: Color,
  onPress: () -> Unit,
  onRelease: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  var pressed by remember { mutableStateOf(false) }
  val latestOnPress by rememberUpdatedState(onPress)
  val latestOnRelease by rememberUpdatedState(onRelease)

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(
        brush = Brush.radialGradient(
          if (pressed) listOf(Color(0xE6D93870), Color(0xE678173C))
          else listOf(Color(0xCC4A1742), Color(0xCC18081C)),
        ),
      )
      .border(2.dp, if (pressed) Color.White else borderColor, CircleShape)
      .testTag(testTag)
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          pressed = true
          latestOnPress()
          do {
            val event = awaitPointerEvent()
            val pointer = event.changes.firstOrNull { it.id == down.id }
            if (pointer == null || !pointer.pressed) break
          } while (true)
          pressed = false
          latestOnRelease()
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFFFE3F2),
      )
      Text(
        text = sub,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 8.sp,
        color = Color(0xCCFFE3F2),
      )
    }
  }
}
