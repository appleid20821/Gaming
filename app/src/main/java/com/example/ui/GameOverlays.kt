package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameData
import com.example.game.GameScreen
import com.example.game.HudSnapshot
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.GoldAccent

@Composable
fun GameOverlays(
  hud: HudSnapshot,
  musicMuted: Boolean,
  sfxMuted: Boolean,
  onStartGame: () -> Unit,
  onOpenStageSelect: () -> Unit,
  onSelectStage: (Int, Int) -> Unit,
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onReturnTitle: () -> Unit,
  onToggleAllCompanions: () -> Unit,
  onToggleMusicMute: () -> Unit,
  onToggleSfxMute: () -> Unit,
  onToggleDayNight: () -> Unit,
  onSkipFatality: () -> Unit,
  onContinueRedeem: () -> Unit,
) {
  when (hud.screen) {
    GameScreen.TITLE -> TitleOverlay(
      onStartGame = onStartGame,
      onOpenStageSelect = onOpenStageSelect,
      onToggleAllCompanions = onToggleAllCompanions,
      debugUnlocked = hud.debugAllCompanions,
    )
    GameScreen.SELECT -> StageSelectOverlay(
      onSelectStage = onSelectStage,
      onBack = onReturnTitle,
    )
    GameScreen.PAUSED -> PauseOverlay(
      hud = hud,
      musicMuted = musicMuted,
      sfxMuted = sfxMuted,
      onResume = onResume,
      onRestart = onRestart,
      onStageSelect = onOpenStageSelect,
      onToggleAllCompanions = onToggleAllCompanions,
      onToggleMusicMute = onToggleMusicMute,
      onToggleSfxMute = onToggleSfxMute,
      onToggleDayNight = onToggleDayNight,
    )
    GameScreen.GAMEOVER -> CenterDialogCard(
      title = "CONSUMED BY THE CURSE",
      borderColor = CrimsonPrimary,
      lines = listOf(
        "Score: ${hud.score}   •   Souls: ${hud.souls}",
        "Rise again, witch — the dragons still reign.",
      ),
      primaryLabel = "RETRY STAGE",
      onPrimary = onRestart,
      secondaryLabel = "TITLE SCREEN",
      onSecondary = onReturnTitle,
    )
    GameScreen.FATALITY -> FatalityCutsceneOverlay(
      hud = hud,
      onSkip = onSkipFatality,
    )
    GameScreen.REDEEM -> CenterDialogCard(
      title = "DRAGON CURSE BROKEN!",
      borderColor = hud.redeemBoss.flameOuter,
      lines = listOf(
        hud.redeemBoss.dragonName,
        hud.redeemBoss.redeemLine1,
        hud.redeemBoss.redeemLine2,
      ),
      primaryLabel = "NEXT SEASON",
      onPrimary = onContinueRedeem,
      secondaryLabel = null,
      onSecondary = {},
    )
    GameScreen.VICTORY -> CenterDialogCard(
      title = "ETERNAL WINTER CONQUERED!",
      borderColor = GoldAccent,
      lines = listOf(
        "All 4 Dragon Bosses vanquished & 4 Seasons freed!",
        "Final Score: ${hud.score}   •   Souls: ${hud.souls}",
      ),
      primaryLabel = "STAGE SELECT",
      onPrimary = onOpenStageSelect,
      secondaryLabel = "TITLE SCREEN",
      onSecondary = onReturnTitle,
    )
    GameScreen.PLAYING -> {
      if (hud.bannerVisible) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(top = 86.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          Surface(
            color = Color(0xDD140519),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.2.dp, Color(0xFFB34278)),
          ) {
            Text(
              text = hud.bannerText,
              style = MaterialTheme.typography.titleMedium,
              color = Color(0xFFFFE0F0),
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FatalityCutsceneOverlay(
  hud: HudSnapshot,
  onSkip: () -> Unit,
) {
  val t = hud.fatalityTimer
  val boss = hud.redeemBoss

  Box(
    modifier = Modifier
      .fillMaxSize()
      .clickable(enabled = t > 1.8f) { onSkip() }
      .padding(horizontal = 24.dp, vertical = 32.dp),
  ) {
    if (t < 1.15f) {
      Text(
        text = "FINISH THE DRAGON!",
        style = MaterialTheme.typography.displayLarge,
        fontSize = 26.sp,
        color = GoldAccent,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 36.dp),
      )
    } else {
      Column(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "FATALITY!",
          style = MaterialTheme.typography.displayLarge,
          fontSize = 36.sp,
          color = boss.flameOuter,
          textAlign = TextAlign.Center,
        )
        Text(
          text = boss.fatalityTitle,
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          textAlign = TextAlign.Center,
        )
      }
    }

    if (t > 1.8f) {
      Text(
        text = "TAP TO CONTINUE",
        style = MaterialTheme.typography.labelMedium,
        color = Color(0xFFFFE0F0),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 14.dp),
      )
    }
  }
}

@Composable
private fun TitleOverlay(
  onStartGame: () -> Unit,
  onOpenStageSelect: () -> Unit,
  onToggleAllCompanions: () -> Unit,
  debugUnlocked: Boolean,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(Color(0x660B0410), Color(0xAA0B0410)),
        ),
      )
      .navigationBarsPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = Color(0xD9160820),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(2.dp, Color(0xFF9C2C66)),
      modifier = Modifier
        .padding(horizontal = 24.dp)
        .widthIn(max = 460.dp),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "BLOOD & BRIAR",
          style = MaterialTheme.typography.displayLarge,
          fontSize = 30.sp,
          color = Color(0xFFFF4F88),
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "4 SEASONS  •  16 STAGES  •  DRAGON FATALITIES",
          style = MaterialTheme.typography.labelMedium,
          color = Color(0xFFF3CFE3),
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Button(
          onClick = onStartGame,
          colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("start_game_button"),
        ) {
          Text("PLAY CAMPAIGN (1-1)", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
          onClick = onOpenStageSelect,
          border = BorderStroke(1.2.dp, Color(0xFFD95B96)),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("stage_select_button"),
        ) {
          Text("STAGE SELECT (ALL 16 STAGES)", color = Color(0xFFFFE3F2))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = onToggleAllCompanions,
          border = BorderStroke(1.dp, if (debugUnlocked) GoldAccent else Color(0xFF6B4269)),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("title_unlock_companions_button"),
        ) {
          Text(
            text = if (debugUnlocked) "KITTIES & WEAPONS: UNLOCKED" else "UNLOCK ALL KITTIES & WEAPONS",
            color = if (debugUnlocked) GoldAccent else Color(0xFFD7B8D9),
            fontSize = 11.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun StageSelectOverlay(
  onSelectStage: (Int, Int) -> Unit,
  onBack: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xEB0D0612))
      .navigationBarsPadding()
      .padding(top = 64.dp, start = 16.dp, end = 16.dp, bottom = 14.dp),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 680.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = "SELECT STAGE — ALL 4 SEASONS",
        style = MaterialTheme.typography.headlineMedium,
        fontSize = 20.sp,
        color = Color(0xFFFFCEE5),
      )
      Spacer(Modifier.height(10.dp))

      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 10.dp),
      ) {
        itemsIndexed(GameData.SEASONS) { sIdx, season ->
          Surface(
            color = Color(0xFF1A0D24),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.2.dp, season.palette.accent.copy(alpha = 0.7f)),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text = "Season ${season.id}: ${season.name}  —  ${season.subtitle}",
                style = MaterialTheme.typography.titleMedium,
                color = season.palette.accent,
              )
              Spacer(Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                season.stages.forEachIndexed { stIdx, stage ->
                  Surface(
                    color = if (stage.isBoss) Color(0xFF4F1634) else Color(0xFF281533),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                      1.dp,
                      if (stage.isBoss) season.palette.accent else Color(0xFF5D3566),
                    ),
                    modifier = Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .clickable { onSelectStage(sIdx, stIdx) }
                      .testTag("stage_${stage.code}"),
                  ) {
                    Column(
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                      horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                      Text(
                        text = stage.code,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                      )
                      Text(
                        text = if (stage.isBoss) "DRAGON" else stage.title.substringBefore(" "),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 9.sp,
                        color = if (stage.isBoss) GoldAccent else Color(0xFFD5BCD9),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(8.dp))
      OutlinedButton(
        onClick = onBack,
        border = BorderStroke(1.dp, Color(0xFFA85485)),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("stage_select_back_button"),
      ) {
        Text("BACK TO TITLE", color = Color(0xFFFFD8EC))
      }
    }
  }
}

@Composable
private fun PauseOverlay(
  hud: HudSnapshot,
  musicMuted: Boolean,
  sfxMuted: Boolean,
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onStageSelect: () -> Unit,
  onToggleAllCompanions: () -> Unit,
  onToggleMusicMute: () -> Unit,
  onToggleSfxMute: () -> Unit,
  onToggleDayNight: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xC808020C)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = Color(0xFF17091C),
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(2.dp, Color(0xFFB83B72)),
      modifier = Modifier
        .padding(horizontal = 24.dp)
        .widthIn(max = 380.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "GRIMOIRE PAUSED",
          style = MaterialTheme.typography.headlineMedium,
          color = Color(0xFFFFD1E6),
        )
        Text(
          text = "${hud.seasonName} • ${hud.stageTitle}",
          style = MaterialTheme.typography.labelMedium,
          color = Color(0xFFD1B8D9),
        )
        Spacer(Modifier.height(4.dp))
        Button(
          onClick = onResume,
          colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) { Text("RESUME GAME") }
        OutlinedButton(
          onClick = onRestart,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) { Text("RESTART STAGE", color = Color(0xFFFFE3F2)) }
        OutlinedButton(
          onClick = onStageSelect,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) { Text("STAGE SELECT", color = Color(0xFFFFE3F2)) }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = onToggleMusicMute,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) { Text(if (musicMuted) "Music: OFF" else "Music: ON", color = Color(0xFFFFB5D6), fontSize = 10.sp) }
          OutlinedButton(
            onClick = onToggleSfxMute,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) { Text(if (sfxMuted) "SFX: OFF" else "SFX: ON", color = Color(0xFFA8FFF0), fontSize = 10.sp) }
          OutlinedButton(
            onClick = onToggleDayNight,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) { Text(if (hud.isDayMode) "DAY" else "NIGHT", color = GoldAccent, fontSize = 10.sp) }
        }
        OutlinedButton(
          onClick = onToggleAllCompanions,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) {
          Text(
            text = "KITTIES (${hud.activeCompanions.size}/3) & WEAPONS (${hud.unlockedWeaponCount}/4)",
            color = GoldAccent,
            fontSize = 11.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun CenterDialogCard(
  title: String,
  borderColor: Color,
  lines: List<String>,
  primaryLabel: String,
  onPrimary: () -> Unit,
  secondaryLabel: String?,
  onSecondary: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xCC08020C)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = Color(0xFF17091C),
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(2.dp, borderColor),
      modifier = Modifier
        .padding(horizontal = 24.dp)
        .widthIn(max = 420.dp),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.headlineMedium,
          color = Color(0xFFFFD8EA),
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        lines.forEach { ln ->
          Text(
            text = ln,
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFFE0C8E6),
            textAlign = TextAlign.Center,
          )
          Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(14.dp))
        Button(
          onClick = onPrimary,
          colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) { Text(primaryLabel) }
        if (secondaryLabel != null) {
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = onSecondary,
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
          ) { Text(secondaryLabel, color = Color(0xFFFFE3F2)) }
        }
      }
    }
  }
}
