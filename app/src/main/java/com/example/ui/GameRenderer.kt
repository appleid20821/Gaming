package com.example.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.DragonBossState
import com.example.game.EnemyState
import com.example.game.EnemyType
import com.example.game.GameData
import com.example.game.GameEngine
import com.example.game.GameScreen
import com.example.game.PickupType
import com.example.game.SeasonPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

fun DrawScope.renderGameWorld(engine: GameEngine) {
  val scaleX = size.width / GameData.VIRTUAL_W
  val scaleY = size.height / GameData.VIRTUAL_H

  withTransform({
    scale(scaleX, scaleY, pivot = Offset.Zero)
  }) {
    val season = GameData.SEASONS[engine.seasonIdx]
    val pal = season.palette

    if (engine.screen == GameScreen.TITLE || engine.screen == GameScreen.SELECT) {
      drawAtmosphericSky(engine, pal, 0f)
      drawAmbientMotes(engine, pal)
      return@withTransform
    }

    val shakeX = if (engine.shake > 0f) (kotlin.random.Random.nextFloat() - 0.5f) * engine.shake else 0f
    val shakeY = if (engine.shake > 0f) (kotlin.random.Random.nextFloat() - 0.5f) * engine.shake else 0f
    val cx = engine.cameraX + shakeX
    val cy = engine.cameraY + shakeY

    drawAtmosphericSky(engine, pal, cx)
    drawTiles(engine, pal, cx, cy)
    drawCheckpointAndExit(engine, cx, cy)
    drawPickups(engine, cx, cy)
    drawEnemies(engine, cx, cy)
    engine.boss?.takeIf { !it.defeated }?.let { drawDragonBoss(it, engine.time, cx, cy) }
    drawPlayer(engine, cx, cy)
    drawCompanions(engine, cx, cy)
    drawProjectilesAndParticles(engine, cx, cy)
    drawDynamicLighting(engine, pal, cx, cy)
    drawAmbientMotes(engine, pal)
  }
}

private fun DrawScope.drawAtmosphericSky(engine: GameEngine, pal: SeasonPalette, cx: Float) {
  val w = GameData.VIRTUAL_W
  val h = GameData.VIRTUAL_H

  // Deep multi-stop gradient sky
  drawRect(
    brush = Brush.verticalGradient(
      0f to pal.skyTop,
      0.55f to pal.skyMid,
      1f to pal.skyBot,
    ),
    size = Size(w, h),
  )

  // Twinkling starlight / ash sky specks
  for (i in 0 until 24) {
    val sx = ((i * 73 + 19 - cx * 0.02f) % w + w) % w
    val sy = (i * 37 + 11) % (h * 0.55f)
    val twinkle = 0.25f + 0.55f * abs(sin(engine.time * 1.8f + i))
    drawCircle(
      color = pal.mote.copy(alpha = twinkle * 0.55f),
      radius = if (i % 4 == 0) 1.4f else 0.9f,
      center = Offset(sx, sy),
    )
  }

  // Seasonal Celestial Moon / Solar Eclipse
  val moonX = w * 0.77f - cx * 0.04f
  val moonY = 50f
  when (engine.levelSeason) {
    1 -> {
      // Blood Moon with volumetric crimson halo
      drawCircle(
        brush = Brush.radialGradient(
          listOf(Color(0x66FF3B7F), Color.Transparent),
          center = Offset(moonX, moonY),
          radius = 60f,
        ),
        radius = 60f,
        center = Offset(moonX, moonY),
      )
      drawCircle(Color(0xFFD93860), 23f, Offset(moonX, moonY))
      drawCircle(Color(0xFF9E1C3F), 5f, Offset(moonX - 7f, moonY - 5f))
      drawCircle(Color(0xFF9E1C3F), 6f, Offset(moonX + 6f, moonY + 5f))
    }
    2 -> {
      // Blazing Solar Eclipse
      drawCircle(
        brush = Brush.radialGradient(
          listOf(Color(0x88FF8822), Color.Transparent),
          center = Offset(moonX, moonY),
          radius = 68f,
        ),
        radius = 68f,
        center = Offset(moonX, moonY),
      )
      drawCircle(Color(0xFFFFA833), 24f, Offset(moonX, moonY))
      drawCircle(Color(0xFF140504), 19.5f, Offset(moonX, moonY))
    }
    3 -> {
      // Haunted Harvest Moon
      drawCircle(
        brush = Brush.radialGradient(
          listOf(Color(0x55FFB84D), Color.Transparent),
          center = Offset(moonX, moonY),
          radius = 60f,
        ),
        radius = 60f,
        center = Offset(moonX, moonY),
      )
      drawCircle(Color(0xFFF5B849), 22f, Offset(moonX, moonY))
      drawCircle(Color(0xFFC4842B), 4.5f, Offset(moonX - 6f, moonY + 4f))
    }
    else -> {
      // Aurora + Frost Moon
      val auroraWave = sin(engine.time * 0.9f) * 8f
      drawRect(
        brush = Brush.verticalGradient(
          listOf(Color.Transparent, Color(0x2E5CE8FF), Color.Transparent),
          startY = 12f + auroraWave,
          endY = 92f + auroraWave,
        ),
        topLeft = Offset(0f, 10f),
        size = Size(w, 90f),
      )
      drawCircle(
        brush = Brush.radialGradient(
          listOf(Color(0x6680E5FF), Color.Transparent),
          center = Offset(moonX, moonY),
          radius = 62f,
        ),
        radius = 62f,
        center = Offset(moonX, moonY),
      )
      drawCircle(Color(0xFFCFF4FF), 22f, Offset(moonX, moonY))
    }
  }

  // Far Parallax Gothic Cathedral Spires & Ridges
  for (i in -1..9) {
    val px = ((i * 78f - cx * 0.16f) % (w + 156f) + (w + 156f)) % (w + 156f) - 78f
    val spireH = 74f + (i % 3) * 26f
    val path = Path().apply {
      moveTo(px - 4f, h)
      lineTo(px, h - spireH)
      lineTo(px + 14f, h - spireH - 28f)
      lineTo(px + 28f, h - spireH)
      lineTo(px + 32f, h)
      close()
    }
    drawPath(path, pal.parallaxFar)
    // Tiny lit gothic window slit
    drawRect(
      color = pal.accent.copy(alpha = 0.35f),
      topLeft = Offset(px + 12f, h - spireH + 14f),
      size = Size(4f, 10f),
    )
  }

  // Mid Parallax Ruined Pillars & Trees
  for (i in -1..13) {
    val px = ((i * 54f - cx * 0.36f) % (w + 108f) + (w + 108f)) % (w + 108f) - 54f
    val colH = 38f + ((i * 19) % 32)
    drawRect(pal.parallaxMid, Offset(px, h - colH), Size(14f, colH))
    drawRect(pal.parallaxMid, Offset(px - 6f, h - colH + 8f), Size(26f, 4f))
  }

  // Atmospheric ground mist
  drawRect(
    brush = Brush.verticalGradient(
      listOf(Color.Transparent, pal.skyBot.copy(alpha = 0.42f)),
      startY = h * 0.68f,
      endY = h,
    ),
    topLeft = Offset(0f, h * 0.68f),
    size = Size(w, h * 0.32f),
  )
}

private fun DrawScope.drawTiles(engine: GameEngine, pal: SeasonPalette, cx: Float, cy: Float) {
  val tile = GameData.TILE
  val startX = floor(cx / tile).toInt().coerceAtLeast(0)
  val endX = kotlin.math.ceil((cx + GameData.VIRTUAL_W) / tile).toInt().coerceAtMost(engine.levelW - 1)
  val startY = floor(cy / tile).toInt().coerceAtLeast(0)
  val endY = kotlin.math.ceil((cy + GameData.VIRTUAL_H) / tile).toInt().coerceAtMost(engine.levelH - 1)

  val hasThorn = engine.unlockedCompanions["thorn"] == true

  for (y in startY..endY) {
    for (x in startX..endX) {
      val ch = engine.grid[y][x]
      if (ch == '.') continue
      val sx = x * tile - cx
      val sy = y * tile - cy

      when (ch) {
        '#' -> {
          drawRect(pal.stoneDark, Offset(sx, sy), Size(tile + 0.5f, tile + 0.5f))
          drawRect(pal.stoneLight.copy(alpha = 0.45f), Offset(sx + 1f, sy + 4f), Size(tile - 2f, tile - 5f))
          drawRect(pal.groundTop, Offset(sx, sy), Size(tile + 0.5f, 4f))
          drawRect(pal.groundHighlight, Offset(sx + (x % 2) * 3f, sy), Size(6f, 1.8f))
        }
        'S' -> {
          drawRect(pal.stoneDark, Offset(sx, sy), Size(tile + 0.5f, tile + 0.5f))
          drawRect(pal.stoneLight.copy(alpha = 0.6f), Offset(sx + 1f, sy + 1f), Size(tile - 2f, 6f))
          drawRect(pal.stoneLight.copy(alpha = 0.45f), Offset(sx + 1f, sy + 9f), Size(tile - 2f, 6f))
        }
        '=' -> {
          drawRoundRect(
            color = pal.stoneLight,
            topLeft = Offset(sx, sy),
            size = Size(tile + 0.5f, 5f),
            cornerRadius = CornerRadius(2f, 2f),
          )
          drawRect(pal.groundHighlight.copy(alpha = 0.8f), Offset(sx + 1f, sy), Size(tile - 2f, 1.8f))
        }
        '^' -> {
          drawSpikes(sx, sy, tile, pal.stoneLight, pal.groundHighlight)
        }
        'H' -> {
          val alpha = if (hasThorn) 0.95f else 0.25f + 0.12f * sin(engine.time * 5f)
          drawSpikes(sx, sy, tile, Color(0xFFFF6EB0).copy(alpha = alpha), Color.White.copy(alpha = alpha))
          if (hasThorn) {
            drawRect(
              color = Color(0xFFFF6EB0),
              topLeft = Offset(sx + 0.5f, sy + 0.5f),
              size = Size(tile - 1f, tile - 1f),
              style = Stroke(width = 1f),
            )
          }
        }
        '~' -> {
          val wave = sin(engine.time * 4f + x * 0.8f) * 1.4f
          drawRect(pal.liquidDeep, Offset(sx, sy + 2f), Size(tile + 0.5f, tile))
          drawRect(pal.liquidTop, Offset(sx, sy + wave.coerceAtLeast(0f)), Size(tile + 0.5f, 3.2f))
        }
        'I' -> {
          val barColor = if (engine.levelSeason == 2) Color(0xFFFF8B33) else Color(0xFF5EE2FF)
          drawCircle(
            brush = Brush.radialGradient(listOf(barColor.copy(alpha = 0.45f), Color.Transparent)),
            radius = 16f,
            center = Offset(sx + 8f, sy + 8f),
          )
          drawRoundRect(barColor, Offset(sx + 2f, sy), Size(tile - 4f, tile), CornerRadius(3f, 3f))
          drawRect(Color.White.copy(alpha = 0.8f), Offset(sx + 5f, sy + 2f), Size(3f, tile - 4f))
        }
      }
    }
  }
}

private fun DrawScope.drawSpikes(sx: Float, sy: Float, tile: Float, body: Color, tip: Color) {
  for (i in 0 until 2) {
    val bx = sx + i * 8f
    val path = Path().apply {
      moveTo(bx, sy + tile)
      lineTo(bx + 4f, sy + 4f)
      lineTo(bx + 8f, sy + tile)
      close()
    }
    drawPath(path, body)
    drawCircle(tip, 1.1f, Offset(bx + 4f, sy + 4.5f))
  }
}

private fun DrawScope.drawCheckpointAndExit(engine: GameEngine, cx: Float, cy: Float) {
  engine.checkpoint?.let { cp ->
    val lx = cp.x - cx
    val ly = cp.y - cy
    val col = if (cp.active) Color(0xFF80FF95) else Color(0xFF7B5D7A)
    if (cp.active) {
      drawCircle(
        brush = Brush.radialGradient(listOf(col.copy(alpha = 0.45f), Color.Transparent)),
        radius = 22f,
        center = Offset(lx, ly - 8f),
      )
    }
    drawRect(Color(0xFF402C3D), Offset(lx - 2f, ly - 10f), Size(4f, 18f))
    drawRoundRect(col, Offset(lx - 5f, ly - 14f), Size(10f, 7f), CornerRadius(2f, 2f))
  }

  engine.exitPortal?.let { ex ->
    val px = ex.x - cx
    val py = ex.y - cy - 5f
    val pulse = 9f + sin(engine.time * 5f) * 2f
    drawCircle(
      brush = Brush.radialGradient(listOf(Color(0xAAFF4FA8), Color.Transparent)),
      radius = 28f,
      center = Offset(px, py),
    )
    drawRoundRect(Color(0xFF3E1C42), Offset(px - 11f, py - 14f), Size(22f, 28f), CornerRadius(8f, 8f))
    drawCircle(Color(0xFFCF488B), pulse, Offset(px, py))
    drawCircle(Color(0xFFFFD9ED), pulse * 0.45f, Offset(px, py))
  }
}

private fun DrawScope.drawPickups(engine: GameEngine, cx: Float, cy: Float) {
  for (pk in engine.pickups) {
    val px = pk.x - cx
    val py = pk.y - cy + sin(pk.t) * 2.6f
    when (pk.type) {
      PickupType.SOUL -> {
        drawCircle(Color(0x4475B5FF), 8f, Offset(px, py))
        val path = Path().apply {
          moveTo(px, py - 5f); lineTo(px + 4f, py); lineTo(px, py + 5f); lineTo(px - 4f, py); close()
        }
        drawPath(path, Color(0xFF75B5FF))
        drawCircle(Color.White, 1.5f, Offset(px, py - 1f))
      }
      PickupType.ELIXIR -> {
        drawCircle(Color(0x44EB3468), 9f, Offset(px, py))
        drawRoundRect(Color(0xFFEB3468), Offset(px - 3.5f, py - 2f), Size(7f, 7f), CornerRadius(2f, 2f))
        drawRect(Color(0xFFFFD1DF), Offset(px - 1.5f, py - 5f), Size(3f, 3f))
      }
      PickupType.SHROOM -> {
        drawCircle(Color(0x44B54DFF), 10f, Offset(px, py))
        drawArc(Color(0xFFB54DFF), 180f, 180f, true, Offset(px - 5f, py - 5f), Size(10f, 8f))
        drawRect(Color(0xFFF3D9FF), Offset(px - 2f, py - 1f), Size(4f, 5f))
      }
    }
  }
}

private fun DrawScope.drawEnemies(engine: GameEngine, cx: Float, cy: Float) {
  for (e in engine.enemies) {
    val ex = e.x - cx
    val ey = e.y - cy
    val flip = if (e.vx >= 0f) 1f else -1f
    drawSingleEnemy(e, ex, ey, flip, engine.time)
    if (e.freeze > 0f) {
      drawRoundRect(
        color = Color(0x7782F5FF),
        topLeft = Offset(ex - 1f, ey - 1f),
        size = Size(e.w + 2f, e.h + 2f),
        cornerRadius = CornerRadius(3f, 3f),
      )
    }
  }
}

private fun DrawScope.drawSingleEnemy(e: EnemyState, x: Float, y: Float, flip: Float, time: Float) {
  val cx = x + e.w / 2f
  val cy = y + e.h / 2f
  withTransform({
    scale(flip, 1f, pivot = Offset(cx, cy))
  }) {
    when (e.type) {
      EnemyType.BLIGHT_CAP -> {
        drawArc(Color(0xFF8F1F5C), 180f, 180f, true, Offset(x, y), Size(14f, 11f))
        drawCircle(Color(0xFFFF6EB0), 1.8f, Offset(x + 4f, y + 3f))
        drawCircle(Color(0xFFFF6EB0), 1.5f, Offset(x + 10f, y + 4f))
        drawRoundRect(Color(0xFFA88F9D), Offset(x + 3f, y + 5f), Size(8f, 9f), CornerRadius(2f, 2f))
        drawCircle(Color(0xFF94FF66), 1.3f, Offset(x + 9f, y + 8f))
      }
      EnemyType.BRIAR_WISP, EnemyType.EMBER_IMP, EnemyType.LANTERN_PHANTOM -> {
        val bodyCol = when (e.type) {
          EnemyType.EMBER_IMP -> Color(0xFFEB581C)
          EnemyType.LANTERN_PHANTOM -> Color(0xFF4CD9C9)
          else -> Color(0xFFE04F87)
        }
        val coreCol = if (e.type == EnemyType.EMBER_IMP) Color(0xFFFFF299) else Color.White
        drawCircle(bodyCol.copy(alpha = 0.3f), 11f, Offset(cx, cy))
        drawCircle(bodyCol, 6f, Offset(cx, cy))
        drawCircle(coreCol, 3f, Offset(cx + 1.5f, cy - 0.5f))
        // Fluttering spectral wings
        val wy = sin(time * 16f + e.x) * 3f
        drawLine(bodyCol, Offset(cx - 4f, cy), Offset(cx - 10f, cy - 4f + wy), strokeWidth = 2f)
        drawLine(bodyCol, Offset(cx + 4f, cy), Offset(cx + 10f, cy - 4f + wy), strokeWidth = 2f)
      }
      EnemyType.GLOOM_KNIGHT, EnemyType.FROST_THRALL -> {
        val armor = if (e.type == EnemyType.FROST_THRALL) Color(0xFF3F76A8) else Color(0xFF5A506B)
        val eye = if (e.type == EnemyType.FROST_THRALL) Color(0xFF6EFFFF) else Color(0xFFFF4D6D)
        drawRoundRect(armor, Offset(x + 2f, y + 4f), Size(10f, 13f), CornerRadius(2f, 2f))
        drawRoundRect(Color(0xFFD6CEE0), Offset(x + 3f, y), Size(8f, 6f), CornerRadius(2f, 2f))
        drawCircle(eye, 1.4f, Offset(x + 8.5f, y + 3f))
        drawLine(Color(0xFFA6A0B5), Offset(x + 11f, y + 8f), Offset(x + 15f, y + 3f), strokeWidth = 1.8f)
      }
      EnemyType.ASH_REVENANT, EnemyType.PUMPKIN_GHOUL -> {
        val headCol = if (e.type == EnemyType.ASH_REVENANT) Color(0xFFD94D1A) else Color(0xFFF07B22)
        val eyeCol = if (e.type == EnemyType.ASH_REVENANT) Color(0xFFFFF799) else Color(0xFFA8FFEB)
        drawRoundRect(Color(0xFF381E2B), Offset(x + 3f, y + 7f), Size(8f, 7f), CornerRadius(2f, 2f))
        drawCircle(headCol, 5.5f, Offset(cx, y + 5f))
        drawCircle(eyeCol, 1.4f, Offset(cx + 2f, y + 4.5f))
      }
    }
  }
}

/**
 * Draws an articulated, animated Dragon Boss that opens its jaws and breathes blazing fire from its mouth!
 */
private fun DrawScope.drawDragonBoss(b: DragonBossState, time: Float, cx: Float, cy: Float) {
  val sx = b.x - cx
  val sy = b.y - cy
  val centerX = sx + b.w / 2f
  val centerY = sy + b.h / 2f
  val t = b.type

  // 1. Render blazing fire-breath particles streaming from the dragon's mouth
  for (f in b.breathFlames) {
    val fx = f.x - cx
    val fy = f.y - cy
    val frac = (f.life / f.maxLife).coerceIn(0f, 1f)
    drawCircle(
      brush = Brush.radialGradient(
        listOf(
          f.coreColor.copy(alpha = frac * 0.95f),
          f.outerColor.copy(alpha = frac * 0.72f),
          Color.Transparent,
        ),
        center = Offset(fx, fy),
        radius = f.radius * 1.5f,
      ),
      radius = f.radius * 1.5f,
      center = Offset(fx, fy),
    )
  }

  // 2. Render Elemental Floor Pillars
  for (v in b.hazards) {
    val vx = v.x - cx
    val vy = v.y - cy
    if (v.timer > 0f) {
      drawRect(v.color.copy(alpha = 0.75f), Offset(vx - 7f, vy - 4f), Size(14f, 4f))
    } else {
      drawRect(Color(0xFF2B1022), Offset(vx - 6f, vy - 36f), Size(12f, 36f))
      drawRect(v.color, Offset(vx - 3f, vy - 36f), Size(6f, 36f))
      drawRect(Color.White.copy(alpha = 0.75f), Offset(vx - 1f, vy - 34f), Size(2f, 32f))
    }
  }

  // 3. Draw the Articulated Dragon Body (flipped by b.facing; base design faces RIGHT, so flip for -1)
  val flashAlpha = if (b.flash > 0f) 0.75f else 0f
  val scaleX = b.facing.toFloat()

  withTransform({
    scale(scaleX, 1f, pivot = Offset(centerX, centerY))
  }) {
    val flap = sin(b.wingPhase) * 14f
    val breatheBob = sin(time * 3.5f) * 2f

    // Boss Aura Glow
    drawCircle(
      brush = Brush.radialGradient(listOf(t.flameOuter.copy(alpha = 0.30f), Color.Transparent)),
      radius = 48f,
      center = Offset(centerX, centerY),
    )

    // Back Wing
    val backWing = Path().apply {
      moveTo(centerX - 4f, centerY - 6f + breatheBob)
      lineTo(centerX - 24f, centerY - 30f - flap * 0.7f)
      lineTo(centerX - 36f, centerY - 10f - flap * 0.4f)
      lineTo(centerX - 18f, centerY + 6f)
      close()
    }
    drawPath(backWing, t.wingMembrane.copy(alpha = 0.85f))

    // Undulating Serpentine Dragon Tail with Spade Tip
    val tailWag = sin(time * 5.2f) * 6f
    val tailPath = Path().apply {
      moveTo(centerX - 8f, centerY + 12f)
      quadraticTo(centerX - 28f, centerY + 22f + tailWag, centerX - 38f, centerY + 6f - tailWag)
    }
    drawPath(tailPath, t.primaryColor, style = Stroke(width = 6f, cap = StrokeCap.Round))
    drawCircle(t.secondaryColor, 3.5f, Offset(centerX - 39f, centerY + 6f - tailWag))

    // Scaled Dragon Torso & Armored Chest
    drawOval(t.primaryColor, Offset(centerX - 15f, centerY - 8f + breatheBob), Size(28f, 30f))
    drawOval(t.secondaryColor.copy(alpha = 0.8f), Offset(centerX - 5f, centerY - 4f + breatheBob), Size(16f, 22f))
    // Glowing Elemental Heart Core
    drawCircle(t.flameOuter.copy(alpha = 0.75f), 5.5f, Offset(centerX + 4f, centerY + 4f + breatheBob))
    drawCircle(t.flameCore, 2.5f, Offset(centerX + 4f, centerY + 4f + breatheBob))

    // Front Wing with Bone Spars
    val frontWing = Path().apply {
      moveTo(centerX - 6f, centerY - 4f + breatheBob)
      lineTo(centerX - 28f, centerY - 34f - flap)
      lineTo(centerX - 42f, centerY - 12f - flap * 0.5f)
      lineTo(centerX - 28f, centerY + 4f - flap * 0.2f)
      lineTo(centerX - 16f, centerY + 8f)
      close()
    }
    drawPath(frontWing, t.wingMembrane)
    drawPath(frontWing, t.secondaryColor, style = Stroke(width = 1.6f))

    // Dragon Neck + Articulated Head & Jaw
    val headX = centerX + 12f
    val headY = centerY - 14f + breatheBob
    drawLine(t.primaryColor, Offset(centerX + 2f, centerY - 2f), Offset(headX, headY + 4f), strokeWidth = 10f, cap = StrokeCap.Round)

    // Horns sweeping back
    val hornPath = Path().apply {
      moveTo(headX - 3f, headY - 4f)
      lineTo(headX - 16f, headY - 16f)
      lineTo(headX - 7f, headY - 2f)
      close()
    }
    drawPath(hornPath, t.secondaryColor)

    // Upper Jaw & Snout
    val upperJaw = Path().apply {
      moveTo(headX - 6f, headY - 6f)
      lineTo(headX + 18f, headY - 3f)
      lineTo(headX + 16f, headY + 3f)
      lineTo(headX - 4f, headY + 3f)
      close()
    }
    drawPath(upperJaw, t.primaryColor)

    // Lower Jaw — pivots open dramatically when roaring / breathing fire!
    val jawDrop = b.mouthOpen * 10f
    val lowerJaw = Path().apply {
      moveTo(headX - 4f, headY + 3f)
      lineTo(headX + 15f, headY + 4f + jawDrop)
      lineTo(headX + 12f, headY + 8f + jawDrop)
      lineTo(headX - 5f, headY + 6f)
      close()
    }
    drawPath(lowerJaw, t.primaryColor)

    // Sharp White Dragon Fangs
    drawLine(Color.White, Offset(headX + 13f, headY + 2.5f), Offset(headX + 12f, headY + 5f), strokeWidth = 1.4f)
    drawLine(Color.White, Offset(headX + 8f, headY + 2.5f), Offset(headX + 7f, headY + 5f), strokeWidth = 1.4f)

    // Fierce Glowing Dragon Eye
    drawCircle(t.flameCore, 2.2f, Offset(headX + 4f, headY - 2.5f))
    drawCircle(t.flameOuter, 3.8f, Offset(headX + 4f, headY - 2.5f), style = Stroke(width = 1f))

    // Blazing Throat Glow inside Open Mouth when charging or breathing fire!
    if (b.mouthOpen > 0.15f) {
      val mouthCenter = Offset(headX + 14f, headY + 3f + jawDrop * 0.45f)
      val glowR = 8f + b.mouthOpen * 10f
      drawCircle(
        brush = Brush.radialGradient(
          listOf(t.flameCore, t.flameOuter, Color.Transparent),
          center = mouthCenter,
          radius = glowR,
        ),
        radius = glowR,
        center = mouthCenter,
      )
    }

    if (flashAlpha > 0f) {
      drawCircle(Color.White.copy(alpha = flashAlpha), 26f, Offset(centerX, centerY))
    }
  }
}

private fun DrawScope.drawPlayer(engine: GameEngine, cx: Float, cy: Float) {
  val p = engine.player

  // Dash Afterimages
  for (a in p.afterimages) {
    drawWitchBody(a.x - cx, a.y - cy, a.facing, a.life * 2.2f, 0f)
  }

  val blinkHide = p.invuln > 0f && ((engine.time * 20f).toInt() % 2 == 1)
  if (!blinkHide) {
    val px = p.x - cx
    val py = p.y - cy
    drawWitchBody(px, py, p.facing, 1f, p.runFrame)

    if (p.shieldActive) {
      drawCircle(
        color = Color(0xCCFFC346),
        radius = 14f + sin(engine.time * 6f) * 1.2f,
        center = Offset(px + 6f, py + 10f),
        style = Stroke(width = 1.8f),
      )
    }
  }
}

private fun DrawScope.drawWitchBody(x: Float, y: Float, facing: Int, alpha: Float, runFrame: Float) {
  val centerX = x + 6f
  val stride = sin(runFrame * 1.4f) * 2.5f
  withTransform({
    scale(facing.toFloat(), 1f, pivot = Offset(centerX, y + 10f))
  }) {
    // Flowing Crimson Witch Cloak
    val cloak = Path().apply {
      moveTo(x + 3f, y + 8f)
      lineTo(x - 3f - abs(stride) * 0.5f, y + 18f)
      lineTo(x + 9f, y + 18f)
      close()
    }
    drawPath(cloak, Color(0xFFA31C42).copy(alpha = alpha))

    // Tunic & Boots
    drawRoundRect(Color(0xFF261A33).copy(alpha = alpha), Offset(x + 2f, y + 9f), Size(8f, 7f), CornerRadius(2f, 2f))
    drawRect(Color(0xFF1F1421).copy(alpha = alpha), Offset(x + 2.5f + stride, y + 16f), Size(3f, 4f))
    drawRect(Color(0xFF1F1421).copy(alpha = alpha), Offset(x + 6.5f - stride, y + 16f), Size(3f, 4f))

    // Face & Glowing Eyes
    drawRoundRect(Color(0xFFD4B29F).copy(alpha = alpha), Offset(x + 3f, y + 4f), Size(6f, 5f), CornerRadius(2f, 2f))
    drawCircle(Color(0xFFFFE066).copy(alpha = alpha), 1.1f, Offset(x + 7.5f, y + 6.5f))

    // Pointed Crimson Witch Hat
    val hat = Path().apply {
      moveTo(x - 1f, y + 4.5f)
      lineTo(x + 5.5f, y - 4f)
      lineTo(x + 13f, y + 4.5f)
      close()
    }
    drawPath(hat, Color(0xFFD93860).copy(alpha = alpha))
    drawRect(Color(0xFFFFD166).copy(alpha = alpha), Offset(x + 2f, y + 3f), Size(8f, 1.5f))
  }
}

private fun DrawScope.drawCompanions(engine: GameEngine, cx: Float, cy: Float) {
  for (c in engine.getActiveCompanions()) {
    val def = GameData.COMPANION_DEFS.first { it.id == c.id }
    val x = c.x - cx
    val y = c.y - cy
    drawCircle(
      brush = Brush.radialGradient(listOf(def.glow.copy(alpha = 0.45f), Color.Transparent)),
      radius = 15f,
      center = Offset(x, y),
    )
    drawCircle(def.color, 6f, Offset(x, y))
    drawCircle(def.glow, 3f, Offset(x, y - 1f))
    drawCircle(Color.White, 1.3f, Offset(x + 2f, y - 1.5f))
  }
}

private fun DrawScope.drawProjectilesAndParticles(engine: GameEngine, cx: Float, cy: Float) {
  for (p in engine.projectiles) {
    val px = p.x - cx
    val py = p.y - cy
    drawCircle(
      brush = Brush.radialGradient(listOf(p.color.copy(alpha = 0.7f), Color.Transparent)),
      radius = p.radius * 2.4f,
      center = Offset(px, py),
    )
    drawCircle(p.color, p.radius, Offset(px, py))
    drawCircle(p.coreColor, p.radius * 0.5f, Offset(px, py))
  }

  for (pt in engine.particles) {
    val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
    drawCircle(
      color = pt.color.copy(alpha = alpha),
      radius = pt.size * 0.75f,
      center = Offset(pt.x - cx, pt.y - cy),
    )
  }
}

private fun DrawScope.drawDynamicLighting(engine: GameEngine, pal: SeasonPalette, cx: Float, cy: Float) {
  val hasHollow = engine.getActiveCompanions().any { it.id == "hollow" }
  val dark = (engine.levelDarkness - if (hasHollow) 0.16f else 0f).coerceAtLeast(0.08f)

  // Subtle gothic vignette around player lantern radius
  val px = engine.player.x + 6f - cx
  val py = engine.player.y + 10f - cy
  val lightR = if (hasHollow) 190f else 115f
  drawRect(
    brush = Brush.radialGradient(
      colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.55f to pal.skyTop.copy(alpha = dark * 0.35f),
        1.0f to pal.skyTop.copy(alpha = dark * 0.92f),
      ),
      center = Offset(px, py),
      radius = lightR * 2.2f,
    ),
    size = Size(GameData.VIRTUAL_W, GameData.VIRTUAL_H),
  )
}

private fun DrawScope.drawAmbientMotes(engine: GameEngine, pal: SeasonPalette) {
  for (m in engine.ambientMotes) {
    drawCircle(
      color = pal.mote.copy(alpha = 0.75f),
      radius = m.size,
      center = Offset(m.x, m.y),
    )
  }
}
