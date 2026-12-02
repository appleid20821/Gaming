package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.audio.MusicMode
import com.example.audio.SoundEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class GameEngine(
  private val sound: SoundEngine,
  private val onHaptic: (Int) -> Unit,
) {
  // Input State (Virtual Gamepad + Keyboard kept separate so neither clobbers the other)
  var touchLeft = false
  var touchRight = false
  var touchDown = false
  var keyLeft = false
  var keyRight = false
  var keyDown = false

  val moveLeft: Boolean get() = touchLeft || keyLeft
  val moveRight: Boolean get() = touchRight || keyRight
  val moveDown: Boolean get() = touchDown || keyDown
  var jumpHeld = false

  private var jumpJustPressed = false
  private var boltJustPressed = false
  private var dashJustPressed = false
  private var assistJustPressed = false

  // Core Game State
  var screen = GameScreen.TITLE
    private set
  var currentStage = "1-1"
    private set
  var seasonIdx = 0
    private set
  var isDayMode = false
    private set
  var score = 0
    private set
  var souls = 0
    private set
  var cameraX = 0f
    private set
  var cameraY = 0f
    private set
  var shake = 0f
    private set
  var time = 0f
    private set

  // Fatality Cutscene & Redeem State
  var fatalityTimer = 0f
    private set
  var fatalityStrikeTriggered = false
    private set
  var redeemTimer = 0f
    private set
  var redeemPhase = 0
    private set
  var redeemBossType = DragonBossType.THORN_WYRM
    private set

  var selectSeasonIdx = 0
  var selectStageIdx = 0

  var bannerText = ""
    private set
  var bannerTimer = 0f
    private set

  val unlockedCompanions = mutableMapOf(
    "thorn" to false,
    "cinder" to false,
    "hollow" to false,
  )
  val unlockedWeapons = mutableSetOf(WitchWeapon.WITCH_BOLT)
  var currentWeapon = WitchWeapon.WITCH_BOLT
    private set

  var debugAllCompanions = false
    private set
  var selectedCompIdx = 0
    private set

  // Level State
  var levelW = 0
    private set
  var levelH = 0
    private set
  lateinit var grid: Array<CharArray>
    private set
  var levelSeason = 1
    private set
  var levelDarkness = 0.28f
    private set
  var bossStage = false
    private set

  var spawnX = 40f
  var spawnY = 160f
  var checkpoint: Checkpoint? = null
  var exitPortal: ExitPortal? = null

  val player = PlayerState()
  val companions = listOf(
    CompanionState("thorn", 30f, 140f),
    CompanionState("cinder", 20f, 130f),
    CompanionState("hollow", 10f, 140f),
  )

  val trees = mutableListOf<TreeDecor>()
  val enemies = mutableListOf<EnemyState>()
  val pickups = mutableListOf<Pickup>()
  val projectiles = mutableListOf<Projectile>()
  val particles = mutableListOf<Particle>()
  val floatingTexts = mutableListOf<FloatingText>()
  val ambientMotes = mutableListOf<AmbientMote>()
  var boss: DragonBossState? = null
    private set

  private val _hud = MutableStateFlow(HudSnapshot())
  val hud: StateFlow<HudSnapshot> = _hud.asStateFlow()

  private var hudSyncAccum = 0f

  init {
    sound.setMusicMode(MusicMode.MENU)
    initMenuMotes()
    emitHud()
  }

  private fun initMenuMotes() {
    ambientMotes.clear()
    repeat(42) {
      ambientMotes.add(
        AmbientMote(
          x = Random.nextFloat() * GameData.VIRTUAL_W,
          y = Random.nextFloat() * GameData.VIRTUAL_H,
          vx = -12f - Random.nextFloat() * 18f,
          vy = 8f + Random.nextFloat() * 16f,
          size = if (Random.nextFloat() < 0.35f) 2.2f else 1.3f,
          t = Random.nextFloat() * 10f,
        ),
      )
    }
  }

  // --- Action Triggers ---
  fun pressJump() {
    jumpJustPressed = true
    jumpHeld = true
  }

  fun releaseJump() {
    jumpHeld = false
  }

  fun pressBolt() {
    boltJustPressed = true
  }

  fun pressDash() {
    dashJustPressed = true
  }

  fun pressAssist() {
    assistJustPressed = true
  }

  fun toggleDayNight() {
    isDayMode = !isDayMode
    sound.playPickup()
    onHaptic(10)
    showBanner(if (isDayMode) "DAYLIGHT MODE" else "MOONLIGHT NIGHT MODE", 1.6f)
    emitHud()
  }

  fun switchWeapon() {
    if (unlockedWeapons.size <= 1) return
    val sorted = unlockedWeapons.sortedBy { it.tier }
    val idx = sorted.indexOf(currentWeapon)
    currentWeapon = sorted[(idx + 1) % sorted.size]
    addFloatText(player.x, player.y - 16f, currentWeapon.weaponName, currentWeapon.color)
    sound.playPickup()
    onHaptic(10)
    emitHud()
  }

  fun openStageSelect() {
    screen = GameScreen.SELECT
    emitHud()
  }

  fun returnToTitle() {
    screen = GameScreen.TITLE
    sound.setMusicMode(MusicMode.MENU)
    emitHud()
  }

  fun togglePause() {
    if (screen == GameScreen.PLAYING) {
      screen = GameScreen.PAUSED
      emitHud()
    } else if (screen == GameScreen.PAUSED) {
      screen = GameScreen.PLAYING
      emitHud()
    }
  }

  fun switchCompanion() {
    val active = getActiveCompanions()
    if (active.isNotEmpty()) {
      selectedCompIdx = (selectedCompIdx + 1) % active.size
      val def = GameData.COMPANION_DEFS.first { it.id == active[selectedCompIdx].id }
      addFloatText(player.x, player.y - 14f, def.name, def.glow)
      sound.playPickup()
      emitHud()
    }
  }

  fun toggleAllCompanions() {
    debugAllCompanions = !debugAllCompanions
    unlockedCompanions["thorn"] = debugAllCompanions
    unlockedCompanions["cinder"] = debugAllCompanions
    unlockedCompanions["hollow"] = debugAllCompanions
    player.shieldActive = debugAllCompanions
    if (debugAllCompanions) {
      unlockedWeapons.addAll(WitchWeapon.entries)
      currentWeapon = WitchWeapon.CELESTIAL_SCYTHE
      sound.playRedeem()
      showBanner("ALL 3 KITTIES & 4 WEAPONS UNLOCKED!", 2.5f)
    } else {
      unlockedWeapons.clear()
      unlockedWeapons.add(WitchWeapon.WITCH_BOLT)
      currentWeapon = WitchWeapon.WITCH_BOLT
      showBanner("KITTIES & WEAPONS RESET", 2.0f)
    }
    onHaptic(16)
    emitHud()
  }

  fun startNewGame() {
    score = 0
    souls = 0
    loadStage("1-1", keepStats = false)
  }

  fun restartStage() {
    loadStage(currentStage, keepStats = false)
  }

  fun selectStage(sIdx: Int, stIdx: Int) {
    selectSeasonIdx = sIdx.coerceIn(0, 3)
    selectStageIdx = stIdx.coerceIn(0, 3)
    val code = GameData.SEASONS[selectSeasonIdx].stages[selectStageIdx].code
    loadStage(code, keepStats = false)
  }

  fun skipOrContinueFatality() {
    if (screen == GameScreen.FATALITY && fatalityTimer > 1.8f) {
      finishFatality()
    }
  }

  fun continueAfterRedeem() {
    if (screen == GameScreen.REDEEM && redeemTimer > 1.0f) {
      advanceAfterStage()
    }
  }

  fun getActiveCompanions(): List<CompanionState> =
    companions.filter { unlockedCompanions[it.id] == true }

  private fun showBanner(text: String, dur: Float = 2.6f) {
    bannerText = text
    bannerTimer = dur
  }

  private fun addFloatText(x: Float, y: Float, text: String, color: Color) {
    floatingTexts.add(FloatingText(x, y, text, color))
  }

  private fun spawnParticle(
    x: Float,
    y: Float,
    vx: Float,
    vy: Float,
    color: Color,
    life: Float = 0.5f,
    size: Float = 2f,
    gravity: Float = 120f,
  ) {
    if (particles.size > 460) particles.removeAt(0)
    particles.add(Particle(x, y, vx, vy, color, life, life, size, gravity))
  }

  private fun spawnBurst(x: Float, y: Float, color: Color, count: Int = 10, speed: Float = 80f) {
    repeat(count) {
      val a = Random.nextFloat() * 2f * PI.toFloat()
      val sp = (0.3f + Random.nextFloat() * 0.7f) * speed
      spawnParticle(
        x = x,
        y = y,
        vx = cos(a) * sp,
        vy = sin(a) * sp - 20f,
        color = color,
        life = 0.35f + Random.nextFloat() * 0.35f,
        size = if (Random.nextFloat() < 0.4f) 3f else 2f,
      )
    }
  }

  fun loadStage(code: String, keepStats: Boolean = false) {
    val data = GameData.LEVELS[code] ?: return
    currentStage = code
    seasonIdx = data.season - 1
    levelSeason = data.season
    levelDarkness = data.darkness
    bossStage = data.bossType != null
    levelH = data.rows.size
    levelW = data.rows[0].length
    grid = Array(levelH) { y -> data.rows[y].toCharArray() }

    trees.clear()
    enemies.clear()
    pickups.clear()
    projectiles.clear()
    particles.clear()
    floatingTexts.clear()
    boss = null
    checkpoint = null
    exitPortal = null

    val tile = GameData.TILE
    for (y in 0 until levelH) {
      for (x in 0 until levelW) {
        val ch = grid[y][x]
        val wx = x * tile
        val wy = y * tile
        when (ch) {
          'P' -> {
            spawnX = wx
            spawnY = wy - 4f
            grid[y][x] = '.'
          }
          'D' -> {
            exitPortal = ExitPortal(wx + 8f, wy + 8f)
            grid[y][x] = '.'
          }
          'C' -> {
            checkpoint = Checkpoint(wx + 8f, wy + 8f, active = false)
            grid[y][x] = '.'
          }
          'm' -> {
            enemies.add(EnemyState(EnemyType.BLIGHT_CAP, wx, wy, wy, 14f, 15f, -28f, 0f, 2, 2))
            grid[y][x] = '.'
          }
          'w' -> {
            enemies.add(EnemyState(EnemyType.BRIAR_WISP, wx, wy, wy, 14f, 14f, -22f, 0f, 2, 2, t = Random.nextFloat() * 6f))
            grid[y][x] = '.'
          }
          'k' -> {
            enemies.add(EnemyState(EnemyType.GLOOM_KNIGHT, wx, wy - 2f, wy - 2f, 14f, 18f, -34f, 0f, 4, 4))
            grid[y][x] = '.'
          }
          'a' -> {
            enemies.add(EnemyState(EnemyType.ASH_REVENANT, wx, wy + 2f, wy + 2f, 14f, 14f, -38f, 0f, 3, 3))
            grid[y][x] = '.'
          }
          'i' -> {
            enemies.add(EnemyState(EnemyType.EMBER_IMP, wx, wy, wy, 14f, 12f, -28f, 0f, 2, 2, t = Random.nextFloat() * 6f))
            grid[y][x] = '.'
          }
          'p' -> {
            enemies.add(EnemyState(EnemyType.PUMPKIN_GHOUL, wx, wy + 2f, wy + 2f, 14f, 14f, -42f, 0f, 3, 3))
            grid[y][x] = '.'
          }
          'l' -> {
            enemies.add(EnemyState(EnemyType.LANTERN_PHANTOM, wx, wy, wy, 14f, 12f, -26f, 0f, 3, 3, t = Random.nextFloat() * 6f))
            grid[y][x] = '.'
          }
          'f' -> {
            enemies.add(EnemyState(EnemyType.FROST_THRALL, wx, wy - 2f, wy - 2f, 14f, 16f, -36f, 0f, 4, 4))
            grid[y][x] = '.'
          }
          'o' -> {
            pickups.add(Pickup(PickupType.SOUL, wx + 8f, wy + 8f, Random.nextFloat() * 6f))
            grid[y][x] = '.'
          }
          'h' -> {
            pickups.add(Pickup(PickupType.ELIXIR, wx + 8f, wy + 8f, Random.nextFloat() * 6f))
            grid[y][x] = '.'
          }
          'M' -> {
            pickups.add(Pickup(PickupType.SHROOM, wx + 8f, wy + 8f, Random.nextFloat() * 6f))
            grid[y][x] = '.'
          }
          'B' -> {
            val bType = data.bossType ?: DragonBossType.THORN_WYRM
            boss = DragonBossState(bType, wx - 36f, wy - 56f)
            grid[y][x] = '.'
          }
        }
      }
    }

    // Place scenic seasonal trees on solid flat ground stretches
    var lastTreeX = -10
    for (x in 5 until levelW - 5) {
      if (x - lastTreeX < 9) continue
      // Find surface ground tile '#' with open sky above it
      for (y in 4 until levelH - 1) {
        if (grid[y][x] == '#' &&
          grid[y - 1][x] == '.' &&
          grid[y - 2][x] == '.' &&
          grid[y - 3][x] == '.'
        ) {
          val wx = x * tile + 8f
          val nearPortal = exitPortal?.let { abs(it.x - wx) < 32f } == true
          val nearSpawn = abs(spawnX - wx) < 28f
          if (!nearPortal && !nearSpawn) {
            trees.add(
              TreeDecor(
                x = wx,
                y = y * tile,
                height = 44f + ((x * 13) % 24),
                variant = x % 3,
              ),
            )
            lastTreeX = x
          }
          break
        }
      }
    }

    ambientMotes.clear()
    repeat(46) {
      ambientMotes.add(
        AmbientMote(
          x = Random.nextFloat() * GameData.VIRTUAL_W,
          y = Random.nextFloat() * GameData.VIRTUAL_H,
          vx = (if (levelSeason == 4) -32f else -14f) - Random.nextFloat() * 20f,
          vy = if (levelSeason == 2) -10f - Random.nextFloat() * 16f else 10f + Random.nextFloat() * 18f,
          size = if (Random.nextFloat() < 0.35f) 2.2f else 1.2f,
          t = Random.nextFloat() * 10f,
        ),
      )
    }

    player.x = spawnX
    player.y = spawnY
    player.vx = 0f
    player.vy = 0f
    player.facing = 1
    player.invuln = 0.6f
    player.dashTimer = 0f
    player.afterimages.clear()
    if (!keepStats) {
      player.hp = player.maxHp
      player.mana = player.maxMana
    }
    companions.forEachIndexed { idx, c ->
      c.x = player.x - (idx + 1) * 16f
      c.y = player.y - 8f
      c.cd = 0f
    }

    cameraX = (player.x - GameData.VIRTUAL_W * 0.35f).coerceIn(0f, maxOf(0f, levelW * tile - GameData.VIRTUAL_W))
    cameraY = (player.y - GameData.VIRTUAL_H * 0.55f).coerceIn(0f, maxOf(0f, levelH * tile - GameData.VIRTUAL_H))

    screen = GameScreen.PLAYING
    showBanner(data.name, 2.8f)
    sound.setMusicMode(data.music)
    if (bossStage) sound.playDragonRoar()
    emitHud()
  }

  private fun advanceAfterStage() {
    val idx = GameData.STAGE_ORDER.indexOf(currentStage)
    if (idx in 0 until GameData.STAGE_ORDER.lastIndex) {
      loadStage(GameData.STAGE_ORDER[idx + 1], keepStats = true)
    } else {
      screen = GameScreen.VICTORY
      sound.setMusicMode(MusicMode.VICTORY)
      emitHud()
    }
  }

  // --- Physics & World Collision ---
  fun getTile(tx: Int, ty: Int): Char {
    if (tx < 0 || tx >= levelW) return 'S'
    if (ty < 0) return '.'
    if (ty >= levelH) return '~'
    return grid[ty][tx]
  }

  private fun isSolid(ch: Char): Boolean = ch == '#' || ch == 'S' || ch == 'I'

  private fun rectOverlap(
    ax: Float, ay: Float, aw: Float, ah: Float,
    bx: Float, by: Float, bw: Float, bh: Float,
  ): Boolean = ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by

  private fun hurtPlayer(dmg: Int = 1, knockX: Float = 0f) {
    if (player.invuln > 0f || player.dashTimer > 0f) return
    if (player.shieldActive) {
      player.shieldActive = false
      player.invuln = 1.0f
      shake = 5f
      sound.playCast()
      onHaptic(22)
      spawnBurst(player.x + 6f, player.y + 10f, Color(0xFFFFAA33), 16, 110f)
      addFloatText(player.x, player.y - 8f, "SHIELDED!", Color(0xFFFFD266))
      return
    }
    player.hp -= dmg
    player.invuln = 1.25f
    player.vy = -170f
    player.vx = if (knockX != 0f) knockX else -player.facing * 95f
    shake = 7f
    sound.playHit()
    onHaptic(36)
    spawnBurst(player.x + 6f, player.y + 10f, Color(0xFFE62E5C), 14, 100f)
    if (player.hp <= 0) {
      player.hp = 0
      screen = GameScreen.GAMEOVER
      emitHud()
    }
  }

  private fun meltNearbyBarriers(radius: Float) {
    val px = player.x + 6f
    val py = player.y + 10f
    val tile = GameData.TILE
    for (y in 0 until levelH) {
      for (x in 0 until levelW) {
        if (grid[y][x] == 'I') {
          val bx = x * tile + 8f
          val by = y * tile + 8f
          if (hypot(bx - px, by - py) < radius) {
            grid[y][x] = '.'
            spawnBurst(bx, by, Color(0xFFFF9436), 10, 75f)
            addFloatText(bx - 12f, by - 8f, "MELTED!", Color(0xFFFFD266))
          }
        }
      }
    }
  }

  private fun triggerCompanionAssist() {
    val active = getActiveCompanions()
    if (active.isEmpty()) {
      addFloatText(player.x, player.y - 10f, "No Kitty!", Color.LightGray)
      return
    }
    val comp = active[selectedCompIdx % active.size]
    val def = GameData.COMPANION_DEFS.first { it.id == comp.id }
    if (comp.cd > 0f) {
      addFloatText(comp.x, comp.y - 8f, "${kotlin.math.ceil(comp.cd).toInt()}s", Color.LightGray)
      return
    }
    comp.cd = def.cooldown
    sound.playCompanion()
    onHaptic(20)
    shake = 3f

    when (comp.id) {
      "thorn" -> {
        addFloatText(comp.x, comp.y - 10f, "THORN VOLLEY!", def.glow)
        for (i in -2..2) {
          projectiles.add(
            Projectile(
              fromPlayer = true, kind = "thorn", x = comp.x, y = comp.y,
              vx = player.facing * 200f, vy = i * 45f, dmg = 2, life = 1.6f,
              color = Color(0xFFFF70A6), homing = true,
            ),
          )
        }
        spawnBurst(comp.x, comp.y, Color(0xFFFF70A6), 14, 90f)
      }
      "cinder" -> {
        addFloatText(comp.x, comp.y - 10f, "SOLAR NOVA!", def.glow)
        player.shieldActive = true
        spawnBurst(player.x + 6f, player.y + 10f, Color(0xFFFF8822), 24, 150f)
        enemies.forEach { e ->
          if (hypot(e.x - player.x, e.y - player.y) < 115f) damageEnemy(e, 4, Color(0xFFFFAA33))
        }
        boss?.let { b ->
          if (!b.defeated && hypot(b.x + 24f - player.x, b.y + 24f - player.y) < 145f) damageBoss(4)
        }
        meltNearbyBarriers(96f)
      }
      "hollow" -> {
        addFloatText(comp.x, comp.y - 10f, "SPECTRAL FREEZE!", def.glow)
        spawnBurst(comp.x, comp.y, Color(0xFF6EF7E8), 22, 140f)
        enemies.forEach { e ->
          if (abs(e.x - player.x) < 260f) {
            e.freeze = 3.5f
            damageEnemy(e, 1, Color(0xFF99FFF5))
          }
        }
        boss?.let { if (!it.defeated) damageBoss(2) }
      }
    }
  }

  private fun damageEnemy(e: EnemyState, dmg: Int, burstColor: Color) {
    e.hp -= dmg
    spawnBurst(e.x + e.w / 2f, e.y + e.h / 2f, burstColor, 8, 75f)
    if (e.hp <= 0) {
      e.dead = true
      score += 100
      sound.playStomp()
      onHaptic(14)
      spawnBurst(e.x + e.w / 2f, e.y + e.h / 2f, burstColor, 14, 100f)
      pickups.add(Pickup(PickupType.SOUL, e.x + e.w / 2f, e.y + e.h / 2f, 0f))
    }
  }

  private fun damageBoss(dmg: Int) {
    val b = boss ?: return
    if (b.defeated) return
    b.hp = (b.hp - dmg).coerceAtLeast(0)
    b.flash = 0.14f
    shake = 4.5f
    spawnBurst(b.x + b.w / 2f, b.y + b.h / 2f, b.type.flameOuter, 10, 95f)
    if (b.hp <= b.maxHp * 0.5f && b.phase == 1) {
      b.phase = 2
      sound.playDragonRoar()
      onHaptic(32)
      addFloatText(b.x, b.y - 12f, "DRAGON ENRAGED!", b.type.flameOuter)
      shake = 9f
    }
    if (b.hp <= 0) {
      // Trigger dramatic FATALITY Cutscene on the final blow!
      b.defeated = true
      projectiles.clear()
      b.hazards.clear()
      b.breathFlames.clear()
      b.mouthOpen = 1f
      score += 2500
      redeemBossType = b.type
      fatalityTimer = 0f
      fatalityStrikeTriggered = false
      screen = GameScreen.FATALITY
      sound.playDragonRoar()
      onHaptic(40)
      emitHud()
    }
  }

  private fun finishFatality() {
    val type = redeemBossType
    type.rewardWeapon?.let { w ->
      unlockedWeapons.add(w)
      currentWeapon = w
    }
    if (type == DragonBossType.FROST_ELDER_DRAGON) {
      screen = GameScreen.VICTORY
      sound.setMusicMode(MusicMode.VICTORY)
    } else {
      screen = GameScreen.REDEEM
      redeemTimer = 0f
      redeemPhase = 0
      sound.playRedeem()
    }
    emitHud()
  }

  // --- Main Simulation Tick ---
  fun tick(dtRaw: Float) {
    val dt = dtRaw.coerceAtMost(0.033f)
    time += dt
    if (bannerTimer > 0f) bannerTimer = (bannerTimer - dt).coerceAtLeast(0f)
    if (shake > 0f) shake = (shake - dt * 22f).coerceAtLeast(0f)

    if (screen == GameScreen.TITLE || screen == GameScreen.SELECT) {
      updateAmbientMotes(dt)
      clearJustPressed()
      return
    }

    if (screen == GameScreen.FATALITY) {
      fatalityTimer += dt
      val b = boss
      if (b != null) {
        // Dramatic slow-motion lock onto the Dragon Boss
        val targetCamX = ((b.x + b.w / 2f + player.x) * 0.5f - GameData.VIRTUAL_W * 0.5f)
          .coerceIn(0f, maxOf(0f, levelW * GameData.TILE - GameData.VIRTUAL_W))
        cameraX += (targetCamX - cameraX) * min(1f, dt * 4f)
        b.flash = if (fatalityTimer in 1.15f..1.55f) 0.1f else 0f
      }
      if (fatalityTimer >= 1.15f && !fatalityStrikeTriggered) {
        fatalityStrikeTriggered = true
        sound.playFatalityStrike()
        onHaptic(55)
        shake = 15f
        val bx = (b?.x ?: player.x) + (b?.w ?: 20f) / 2f
        val by = (b?.y ?: player.y) + (b?.h ?: 20f) / 2f
        spawnBurst(bx, by, redeemBossType.flameOuter, 55, 190f)
        spawnBurst(bx, by, Color.White, 32, 130f)
      }
      val pIt = particles.iterator()
      while (pIt.hasNext()) {
        val pt = pIt.next()
        pt.life -= dt
        if (pt.life <= 0f) pIt.remove()
        else {
          pt.vy += pt.gravity * dt
          pt.x += pt.vx * dt
          pt.y += pt.vy * dt
        }
      }
      if (fatalityTimer >= 3.4f) {
        finishFatality()
      } else {
        hudSyncAccum += dt
        if (hudSyncAccum >= 0.05f) {
          hudSyncAccum = 0f
          emitHud()
        }
      }
      clearJustPressed()
      return
    }

    if (screen == GameScreen.REDEEM) {
      redeemTimer += dt
      if (redeemTimer > 0.85f && redeemPhase == 0) {
        redeemPhase = 1
        when (redeemBossType) {
          DragonBossType.THORN_WYRM -> unlockedCompanions["thorn"] = true
          DragonBossType.IGNIS_DRAKE -> {
            unlockedCompanions["cinder"] = true
            player.shieldActive = true
          }
          DragonBossType.HOLLOW_WYVERN -> unlockedCompanions["hollow"] = true
          DragonBossType.FROST_ELDER_DRAGON -> Unit
        }
        spawnBurst(player.x + 6f, player.y, Color(0xFFFFD4E5), 26, 95f)
        emitHud()
      }
      if (redeemTimer > 3.8f || (redeemTimer > 1.2f && jumpJustPressed)) {
        advanceAfterStage()
      }
      clearJustPressed()
      return
    }

    if (screen != GameScreen.PLAYING) {
      clearJustPressed()
      return
    }

    updatePlayer(dt)
    updateCompanions(dt)
    updateEnemies(dt)
    updateDragonBoss(dt)
    updateProjectilesAndPickups(dt)

    val pIt = particles.iterator()
    while (pIt.hasNext()) {
      val pt = pIt.next()
      pt.life -= dt
      if (pt.life <= 0f) pIt.remove()
      else {
        pt.vy += pt.gravity * dt
        pt.x += pt.vx * dt
        pt.y += pt.vy * dt
      }
    }

    val ftIt = floatingTexts.iterator()
    while (ftIt.hasNext()) {
      val ft = ftIt.next()
      ft.life -= dt
      if (ft.life <= 0f) ftIt.remove() else ft.y -= 18f * dt
    }

    updateAmbientMotes(dt)

    val tile = GameData.TILE
    val targetCamX = (player.x + player.facing * 24f - GameData.VIRTUAL_W * 0.45f)
      .coerceIn(0f, maxOf(0f, levelW * tile - GameData.VIRTUAL_W))
    val targetCamY = (player.y - GameData.VIRTUAL_H * 0.55f)
      .coerceIn(0f, maxOf(0f, levelH * tile - GameData.VIRTUAL_H))
    cameraX += (targetCamX - cameraX) * min(1f, dt * 7f)
    cameraY += (targetCamY - cameraY) * min(1f, dt * 7f)

    clearJustPressed()
    hudSyncAccum += dt
    if (hudSyncAccum >= 0.08f) {
      hudSyncAccum = 0f
      emitHud()
    }
  }

  private fun clearJustPressed() {
    jumpJustPressed = false
    boltJustPressed = false
    dashJustPressed = false
    assistJustPressed = false
  }

  private fun updateAmbientMotes(dt: Float) {
    ambientMotes.forEach { m ->
      m.t += dt
      m.x += (m.vx + sin(m.t * 2f) * 8f) * dt
      m.y += m.vy * dt
      if (m.x < 0f) m.x += GameData.VIRTUAL_W
      if (m.y > GameData.VIRTUAL_H) m.y -= GameData.VIRTUAL_H
      if (m.y < 0f) m.y += GameData.VIRTUAL_H
    }
  }

  private fun fireCurrentWeapon() {
    val sx = player.x + (if (player.facing > 0) 14f else -2f)
    val sy = player.y + 8f
    when (currentWeapon) {
      WitchWeapon.WITCH_BOLT -> {
        projectiles.add(
          Projectile(
            fromPlayer = true, kind = "bolt", x = sx, y = sy,
            vx = player.facing * 245f, vy = 0f, dmg = 2, life = 1.1f,
            color = currentWeapon.color, coreColor = currentWeapon.coreColor,
          ),
        )
      }
      WitchWeapon.THORN_TWIN_FANG -> {
        for (vy in listOf(-32f, 32f)) {
          projectiles.add(
            Projectile(
              fromPlayer = true, kind = "twin", x = sx, y = sy,
              vx = player.facing * 265f, vy = vy, dmg = 2, life = 1.15f,
              color = currentWeapon.color, coreColor = currentWeapon.coreColor,
              radius = 3.8f,
            ),
          )
        }
      }
      WitchWeapon.INFERNO_CANNON -> {
        projectiles.add(
          Projectile(
            fromPlayer = true, kind = "inferno", x = sx, y = sy,
            vx = player.facing * 225f, vy = 0f, dmg = 4, life = 1.3f,
            color = currentWeapon.color, coreColor = currentWeapon.coreColor,
            explosive = true, radius = 5.5f,
          ),
        )
        shake = maxOf(shake, 2.5f)
      }
      WitchWeapon.CELESTIAL_SCYTHE -> {
        for (vy in listOf(-55f, 0f, 55f)) {
          projectiles.add(
            Projectile(
              fromPlayer = true, kind = "scythe", x = sx, y = sy,
              vx = player.facing * 235f, vy = vy, dmg = 3, life = 1.45f,
              color = currentWeapon.color, coreColor = currentWeapon.coreColor,
              homing = true, radius = 4.6f,
            ),
          )
        }
      }
    }
    spawnBurst(player.x + 6f + player.facing * 8f, sy, currentWeapon.color, 6, 55f)
  }

  private fun updatePlayer(dt: Float) {
    val tile = GameData.TILE
    if (player.invuln > 0f) player.invuln -= dt
    if (player.dashCooldown > 0f) player.dashCooldown -= dt
    if (player.castCooldown > 0f) player.castCooldown -= dt
    player.mana = (player.mana + 3.2f * dt).coerceAtMost(player.maxMana)

    if (assistJustPressed) triggerCompanionAssist()

    if (dashJustPressed && player.dashCooldown <= 0f && player.dashTimer <= 0f) {
      player.dashTimer = 0.17f
      player.dashCooldown = 0.65f
      player.vx = player.facing * 275f
      player.vy = 0f
      sound.playDash()
      onHaptic(12)
      spawnBurst(player.x + 6f, player.y + 10f, Color(0xFF802863), 10, 70f)
    }

    if (boltJustPressed && player.castCooldown <= 0f && player.mana >= currentWeapon.manaCost) {
      player.mana -= currentWeapon.manaCost
      player.castCooldown = currentWeapon.cooldown
      sound.playCast()
      onHaptic(8)
      fireCurrentWeapon()
    }

    val moveDir = (if (moveRight) 1 else 0) - (if (moveLeft) 1 else 0)
    if (player.dashTimer > 0f) {
      player.dashTimer -= dt
      player.afterimages.add(Afterimage(player.x, player.y, player.facing, 0.2f))
    } else {
      if (moveDir != 0) {
        player.facing = moveDir
        player.vx += moveDir * 980f * dt
        if (abs(player.vx) > 130f) player.vx = moveDir * 130f
      } else {
        val drop = 1050f * dt
        if (abs(player.vx) <= drop) player.vx = 0f else player.vx -= sign(player.vx) * drop
      }
      player.vy = (player.vy + 760f * dt).coerceAtMost(320f)
      if (!jumpHeld && player.vy < -95f) player.vy += 1200f * dt
    }

    if (player.onGround) player.coyoteTimer = 0.09f else player.coyoteTimer -= dt
    if (jumpJustPressed) player.jumpBuffer = 0.1f else player.jumpBuffer -= dt

    if (player.jumpBuffer > 0f && player.coyoteTimer > 0f) {
      player.vy = -286f
      player.onGround = false
      player.coyoteTimer = 0f
      player.jumpBuffer = 0f
      sound.playJump()
      onHaptic(10)
      spawnBurst(player.x + 6f, player.y + player.h, Color(0xFF946186), 5, 40f)
    }

    // Horizontal Movement & Collision (0.15f skin prevents floor-seam snagging when landing)
    player.x += player.vx * dt
    var left = kotlin.math.floor(player.x / tile).toInt()
    var right = kotlin.math.floor((player.x + player.w - 0.05f) / tile).toInt()
    var top = kotlin.math.floor((player.y + 0.1f) / tile).toInt()
    var bottom = kotlin.math.floor((player.y + player.h - 0.15f) / tile).toInt()
    for (ty in top..bottom) {
      for (tx in left..right) {
        if (isSolid(getTile(tx, ty))) {
          if (player.vx > 0f) player.x = tx * tile - player.w
          else if (player.vx < 0f) player.x = (tx + 1) * tile
          player.vx = 0f
        }
      }
    }

    // Vertical Movement & Collision
    val prevBottom = player.y + player.h
    player.y += player.vy * dt
    player.onGround = false
    left = kotlin.math.floor((player.x + 0.05f) / tile).toInt()
    right = kotlin.math.floor((player.x + player.w - 0.05f) / tile).toInt()
    top = kotlin.math.floor(player.y / tile).toInt()
    bottom = kotlin.math.floor((player.y + player.h - 0.01f) / tile).toInt()
    for (ty in top..bottom) {
      for (tx in left..right) {
        val ch = getTile(tx, ty)
        if (isSolid(ch)) {
          if (player.vy > 0f) {
            player.y = ty * tile - player.h
            player.vy = 0f
            player.onGround = true
          } else if (player.vy < 0f) {
            player.y = (ty + 1) * tile
            player.vy = 0f
          }
        } else if (ch == '=' && player.vy >= 0f && prevBottom <= ty * tile + 4f) {
          player.y = ty * tile - player.h
          player.vy = 0f
          player.onGround = true
        }
      }
    }

    val cx = kotlin.math.floor((player.x + player.w / 2f) / tile).toInt()
    val cy = kotlin.math.floor((player.y + player.h - 2f) / tile).toInt()
    val feetTile = getTile(cx, cy)
    if (feetTile == '^' || feetTile == 'H') {
      hurtPlayer(1)
    } else if (feetTile == '~') {
      hurtPlayer(1)
      if (player.hp > 0) {
        val safe = checkpoint?.takeIf { it.active }
        player.x = safe?.x ?: spawnX
        player.y = (safe?.y ?: spawnY) - 8f
        player.vx = 0f
        player.vy = 0f
      }
    }

    checkpoint?.let { cp ->
      if (!cp.active && hypot(player.x + 6f - cp.x, player.y + 10f - cp.y) < 22f) {
        cp.active = true
        sound.playHeal()
        onHaptic(16)
        addFloatText(cp.x - 16f, cp.y - 14f, "CHECKPOINT!", Color(0xFF9EFFA8))
        spawnBurst(cp.x, cp.y, Color(0xFF9EFFA8), 16, 80f)
      }
    }

    exitPortal?.let { ex ->
      if (hypot(player.x + 6f - ex.x, player.y + 10f - ex.y) < 18f) {
        sound.playRedeem()
        onHaptic(20)
        advanceAfterStage()
      }
    }

    val aIt = player.afterimages.iterator()
    while (aIt.hasNext()) {
      val a = aIt.next()
      a.life -= dt
      if (a.life <= 0f) aIt.remove()
    }
    player.runFrame = if (abs(player.vx) > 10f && player.onGround) player.runFrame + dt * 10f else 0f
  }

  private fun updateCompanions(dt: Float) {
    val active = getActiveCompanions()
    active.forEachIndexed { idx, c ->
      if (c.cd > 0f) c.cd = (c.cd - dt).coerceAtLeast(0f)
      val targetX = player.x + 6f - player.facing * (18f + idx * 16f)
      val targetY = player.y - 6f - sin(time * 3f + idx * 2f) * 5f - idx * 4f
      c.x += (targetX - c.x) * min(1f, dt * 6.5f)
      c.y += (targetY - c.y) * min(1f, dt * 6.5f)

      c.autoTimer += dt
      when (c.id) {
        "thorn" -> if (c.autoTimer >= 2.2f) {
          var bestD = 185f
          var tx = 0f
          var ty = 0f
          var found = false
          enemies.forEach { e ->
            val d = hypot(e.x - c.x, e.y - c.y)
            if (d < bestD) {
              bestD = d; tx = e.x + e.w / 2f; ty = e.y + e.h / 2f; found = true
            }
          }
          if (!found) {
            boss?.takeIf { !it.defeated }?.let { b ->
              tx = b.x + b.w / 2f; ty = b.y + b.h / 2f; found = true
            }
          }
          if (found) {
            c.autoTimer = 0f
            val dx = tx - c.x
            val dy = ty - c.y
            val len = maxOf(1f, hypot(dx, dy))
            projectiles.add(
              Projectile(
                fromPlayer = true, kind = "thorn", x = c.x, y = c.y,
                vx = (dx / len) * 195f, vy = (dy / len) * 195f,
                dmg = 1, life = 1.4f, color = Color(0xFFFF85B3), homing = true,
              ),
            )
          }
        }
        "cinder" -> {
          if (!player.shieldActive) {
            player.shieldTimer -= dt
            if (player.shieldTimer <= 0f) {
              player.shieldActive = true
              player.shieldTimer = 15f
              addFloatText(player.x, player.y - 12f, "EMBER SHIELD", Color(0xFFFFD266))
              spawnBurst(player.x + 6f, player.y + 10f, Color(0xFFFF9933), 10, 60f)
            }
          }
          if (c.autoTimer >= 0.4f) {
            c.autoTimer = 0f
            meltNearbyBarriers(44f)
          }
        }
        "hollow" -> if (c.autoTimer >= 6.0f) {
          c.autoTimer = 0f
          enemies.firstOrNull { hypot(it.x - c.x, it.y - c.y) < 125f }?.let { near ->
            near.freeze = 2.0f
            spawnBurst(near.x + 7f, near.y + 7f, Color(0xFF80FFF0), 8, 50f)
          }
        }
      }
    }
  }

  private fun updateEnemies(dt: Float) {
    val tile = GameData.TILE
    for (e in enemies) {
      if (e.freeze > 0f) {
        e.freeze -= dt
        continue
      }
      val isFlyer = e.type == EnemyType.BRIAR_WISP || e.type == EnemyType.EMBER_IMP || e.type == EnemyType.LANTERN_PHANTOM
      if (isFlyer) {
        e.t += dt * 2.5f
        e.x += e.vx * dt
        e.y = e.baseY + sin(e.t) * 10f
        val tx = kotlin.math.floor((e.x + (if (e.vx > 0f) e.w else 0f)) / tile).toInt()
        val ty = kotlin.math.floor((e.y + 7f) / tile).toInt()
        if (isSolid(getTile(tx, ty))) e.vx *= -1f
        e.shootCd -= dt
        if (e.shootCd <= 0f && hypot(player.x - e.x, player.y - e.y) < 200f) {
          e.shootCd = 2.3f
          val dx = player.x + 6f - (e.x + 7f)
          val dy = player.y + 10f - (e.y + 7f)
          val d = maxOf(1f, hypot(dx, dy))
          val col = when (e.type) {
            EnemyType.EMBER_IMP -> Color(0xFFFF9933)
            EnemyType.LANTERN_PHANTOM -> Color(0xFF6EF7E8)
            else -> Color(0xFFFF427B)
          }
          projectiles.add(
            Projectile(
              fromPlayer = false, kind = "spore",
              x = e.x + 7f, y = e.y + 7f,
              vx = (dx / d) * 112f, vy = (dy / d) * 112f,
              dmg = 1, life = 2.2f, color = col,
            ),
          )
        }
      } else {
        e.vy += 650f * dt
        e.x += e.vx * dt
        val frontX = kotlin.math.floor((e.x + (if (e.vx > 0f) e.w + 1f else -1f)) / tile).toInt()
        val midY = kotlin.math.floor((e.y + e.h / 2f) / tile).toInt()
        val floorY = kotlin.math.floor((e.y + e.h + 2f) / tile).toInt()
        if (isSolid(getTile(frontX, midY)) || !isSolid(getTile(frontX, floorY))) e.vx *= -1f
        e.y += e.vy * dt
        val botY = kotlin.math.floor((e.y + e.h) / tile).toInt()
        val cx = kotlin.math.floor((e.x + e.w / 2f) / tile).toInt()
        if (isSolid(getTile(cx, botY))) {
          e.y = botY * tile - e.h
          e.vy = 0f
        }
      }

      if (rectOverlap(player.x, player.y, player.w, player.h, e.x, e.y, e.w, e.h)) {
        val falling = player.vy > 20f
        val above = (player.y + player.h) - player.vy * dt <= e.y + 8f
        if (e.stomp && falling && above) {
          player.vy = -240f
          damageEnemy(e, 2, Color(0xFFF774A6))
          addFloatText(e.x, e.y - 6f, "STOMP!", Color(0xFFFFD6E7))
        } else {
          hurtPlayer(1, if (player.x < e.x) -110f else 110f)
        }
      }
    }
    enemies.removeAll { it.dead }
  }

  private fun updateDragonBoss(dt: Float) {
    val b = boss ?: return
    if (b.defeated) return
    if (b.flash > 0f) b.flash -= dt
    b.wingPhase += dt * (if (b.phase == 2) 11f else 7.5f)
    b.facing = if (player.x + 6f < b.x + b.w / 2f) -1 else 1

    b.x += (b.targetX - b.x) * min(1f, dt * 2.5f)
    b.y += (b.targetY + sin(time * 2.6f) * 11f - b.y) * min(1f, dt * 3.0f)

    val rage = if (b.phase == 2) 0.68f else 1.0f

    if (b.telegraphTimer > 0f) {
      b.telegraphTimer -= dt
      b.mouthOpen = (b.mouthOpen + dt * 4.5f).coerceAtMost(1f)
      if (Random.nextFloat() < 0.65f) {
        val mx = b.mouthWorldX()
        val my = b.mouthWorldY()
        val ang = Random.nextFloat() * 2f * PI.toFloat()
        spawnParticle(
          x = mx + cos(ang) * 12f,
          y = my + sin(ang) * 12f,
          vx = -cos(ang) * 45f,
          vy = -sin(ang) * 45f,
          color = b.type.flameOuter,
          life = 0.25f,
          size = 2.5f,
          gravity = 0f,
        )
      }
      if (b.telegraphTimer <= 0f) {
        b.breathTimer = if (b.phase == 2) 1.35f else 1.05f
        b.breathTargetAngle = atan2(
          (player.y + 10f) - b.mouthWorldY(),
          (player.x + 6f) - b.mouthWorldX(),
        )
        sound.playDragonFireBreath()
        onHaptic(26)
        shake = 5f
      }
    } else if (b.breathTimer > 0f) {
      b.breathTimer -= dt
      b.mouthOpen = 1f
      val mx = b.mouthWorldX()
      val my = b.mouthWorldY()
      val desiredAngle = atan2((player.y + 10f) - my, (player.x + 6f) - mx)
      val diff = atan2(sin(desiredAngle - b.breathTargetAngle), cos(desiredAngle - b.breathTargetAngle))
      b.breathTargetAngle += diff * min(1f, dt * 1.4f)

      b.fireEmitAccum += dt
      while (b.fireEmitAccum >= 0.022f) {
        b.fireEmitAccum -= 0.022f
        val spread = (Random.nextFloat() - 0.5f) * 0.26f
        val ang = b.breathTargetAngle + spread
        val spd = 175f + Random.nextFloat() * 85f
        b.breathFlames.add(
          DragonBreathFlame(
            x = mx,
            y = my,
            vx = cos(ang) * spd,
            vy = sin(ang) * spd,
            radius = 5f + Random.nextFloat() * 4f,
            life = 0.68f,
            maxLife = 0.68f,
            coreColor = b.type.flameCore,
            outerColor = b.type.flameOuter,
          ),
        )
      }
    } else {
      b.mouthOpen = (b.mouthOpen - dt * 3.5f).coerceAtLeast(0f)
      b.timer -= dt
      if (b.timer <= 0f) {
        val roll = Random.nextFloat()
        if (roll < 0.45f) {
          b.telegraphTimer = 0.48f * rage
          sound.playDragonRoar()
          addFloatText(b.x, b.y - 12f, "DRAGON BREATH!", b.type.flameOuter)
          b.timer = 2.4f * rage
        } else if (roll < 0.72f) {
          b.mouthOpen = 0.85f
          sound.playDragonFireBreath()
          val count = if (b.phase == 2) 5 else 3
          val mx = b.mouthWorldX()
          val my = b.mouthWorldY()
          for (i in 0 until count) {
            val dx = (player.x + 6f) - mx
            val dy = (player.y + 10f) - my + (i - count / 2) * 30f
            val len = maxOf(1f, hypot(dx, dy))
            val spd = if (b.phase == 2) 170f else 138f
            projectiles.add(
              Projectile(
                fromPlayer = false,
                kind = "dragonFireball",
                x = mx,
                y = my,
                vx = (dx / len) * spd,
                vy = (dy / len) * spd,
                dmg = 1,
                life = 3.0f,
                color = b.type.flameOuter,
                coreColor = b.type.flameCore,
                radius = 5f,
              ),
            )
          }
          b.timer = 1.6f * rage
        } else if (roll < 0.88f) {
          val label = when (b.type) {
            DragonBossType.THORN_WYRM -> "THORN ERUPTION!"
            DragonBossType.IGNIS_DRAKE -> "MAGMA GEYSER!"
            DragonBossType.HOLLOW_WYVERN -> "SOUL FLAMES!"
            DragonBossType.FROST_ELDER_DRAGON -> "GLACIAL SPIKES!"
          }
          for (k in -1..1) {
            val vx = (player.x + k * 48f).coerceIn(24f, levelW * GameData.TILE - 32f)
            b.hazards.add(HazardPillar(vx, (levelH - 2) * GameData.TILE, 0.75f, 0.55f, b.type.flameOuter))
          }
          addFloatText(b.x - 8f, b.y - 10f, label, b.type.flameOuter)
          b.timer = 1.85f * rage
        } else {
          b.targetX = if (b.x > (levelW * GameData.TILE) / 2f) 42f else (levelW * GameData.TILE) - 106f
          b.targetY = 64f + Random.nextFloat() * 52f
          val rainCount = if (b.phase == 2) 6 else 4
          repeat(rainCount) {
            projectiles.add(
              Projectile(
                fromPlayer = false,
                kind = "dragonFireball",
                x = 40f + Random.nextFloat() * (levelW * GameData.TILE - 80f),
                y = 20f,
                vx = (Random.nextFloat() - 0.5f) * 45f,
                vy = 92f + Random.nextFloat() * 45f,
                dmg = 1,
                life = 3.2f,
                color = b.type.flameOuter,
                coreColor = b.type.flameCore,
                radius = 4.5f,
              ),
            )
          }
          b.timer = 1.75f * rage
        }
      }
    }

    val fIt = b.breathFlames.iterator()
    while (fIt.hasNext()) {
      val f = fIt.next()
      f.life -= dt
      if (f.life <= 0f) {
        fIt.remove()
      } else {
        f.x += f.vx * dt
        f.y += f.vy * dt
        f.radius += dt * 13f
        val d = hypot(f.x - (player.x + 6f), f.y - (player.y + 10f))
        if (d < f.radius + 5f) {
          hurtPlayer(1, if (player.x < b.x + b.w / 2f) -115f else 115f)
        }
      }
    }

    val hIt = b.hazards.iterator()
    while (hIt.hasNext()) {
      val v = hIt.next()
      if (v.timer > 0f) {
        v.timer -= dt
      } else {
        v.active -= dt
        if (v.active <= 0f) {
          hIt.remove()
        } else if (rectOverlap(player.x, player.y, player.w, player.h, v.x - 6f, v.y - 34f, 12f, 34f)) {
          hurtPlayer(1)
        }
      }
    }

    if (rectOverlap(player.x, player.y, player.w, player.h, b.x + 6f, b.y + 6f, b.w - 12f, b.h - 10f)) {
      hurtPlayer(1, if (player.x < b.x + b.w / 2f) -125f else 125f)
    }
  }

  private fun triggerExplosiveSplash(x: Float, y: Float, color: Color) {
    spawnBurst(x, y, color, 18, 125f)
    enemies.forEach { e ->
      if (!e.dead && hypot(e.x + e.w / 2f - x, e.y + e.h / 2f - y) < 38f) {
        damageEnemy(e, 2, color)
      }
    }
    boss?.takeIf { !it.defeated }?.let { b ->
      if (hypot(b.x + b.w / 2f - x, b.y + b.h / 2f - y) < 46f) {
        damageBoss(2)
      }
    }
  }

  private fun updateProjectilesAndPickups(dt: Float) {
    val tile = GameData.TILE
    val pIt = projectiles.iterator()
    while (pIt.hasNext()) {
      val p = pIt.next()
      p.life -= dt
      if (p.life <= 0f) {
        pIt.remove()
        continue
      }

      if (p.homing && p.fromPlayer) {
        var best = 195f
        var tx = 0f
        var ty = 0f
        var found = false
        enemies.forEach { e ->
          val d = hypot(e.x - p.x, e.y - p.y)
          if (d < best) {
            best = d; tx = e.x + e.w / 2f; ty = e.y + e.h / 2f; found = true
          }
        }
        if (!found) {
          boss?.takeIf { !it.defeated }?.let { b ->
            tx = b.x + b.w / 2f; ty = b.y + b.h / 2f; found = true
          }
        }
        if (found) {
          val dx = tx - p.x
          val dy = ty - p.y
          val len = maxOf(1f, hypot(dx, dy))
          p.vx += (dx / len) * 520f * dt
          p.vy += (dy / len) * 520f * dt
          val sp = hypot(p.vx, p.vy)
          if (sp > 220f) {
            p.vx = (p.vx / sp) * 220f
            p.vy = (p.vy / sp) * 220f
          }
        }
      }

      p.x += p.vx * dt
      p.y += p.vy * dt
      if (Random.nextFloat() < 0.45f) spawnParticle(p.x, p.y, 0f, 0f, p.color, 0.18f, 2f, 0f)

      val tx = kotlin.math.floor(p.x / tile).toInt()
      val ty = kotlin.math.floor(p.y / tile).toInt()
      val hitTile = getTile(tx, ty)

      if (p.fromPlayer && hitTile == 'I' && ty in 0 until levelH && tx in 0 until levelW) {
        grid[ty][tx] = '.'
        pIt.remove()
        spawnBurst(tx * tile + 8f, ty * tile + 8f, Color(0xFF8CEEFF), 10, 75f)
        continue
      }
      if (isSolid(hitTile) && p.kind != "thorn" && p.kind != "scythe") {
        pIt.remove()
        if (p.explosive) triggerExplosiveSplash(p.x, p.y, p.color)
        else spawnBurst(p.x, p.y, p.color, 5, 45f)
        continue
      }

      if (p.fromPlayer) {
        var hit = false
        for (e in enemies) {
          if (p.x >= e.x && p.x <= e.x + e.w && p.y >= e.y && p.y <= e.y + e.h) {
            damageEnemy(e, p.dmg, p.color)
            if (p.explosive) triggerExplosiveSplash(p.x, p.y, p.color)
            hit = true
            break
          }
        }
        if (!hit) {
          boss?.takeIf { !it.defeated }?.let { b ->
            if (p.x >= b.x && p.x <= b.x + b.w && p.y >= b.y && p.y <= b.y + b.h) {
              damageBoss(p.dmg)
              if (p.explosive) triggerExplosiveSplash(p.x, p.y, p.color)
              hit = true
            }
          }
        }
        if (hit) pIt.remove()
      } else if (p.x >= player.x - 2f && p.x <= player.x + player.w + 2f &&
        p.y >= player.y - 2f && p.y <= player.y + player.h + 2f
      ) {
        hurtPlayer(p.dmg)
        pIt.remove()
      }
    }

    val pkIt = pickups.iterator()
    while (pkIt.hasNext()) {
      val pk = pkIt.next()
      pk.t += dt * 4f
      if (hypot(player.x + 6f - pk.x, player.y + 10f - pk.y) < 16f) {
        pkIt.remove()
        when (pk.type) {
          PickupType.SOUL -> {
            player.mana = (player.mana + 22f).coerceAtMost(player.maxMana)
            souls += 1
            score += 50
            sound.playPickup()
            addFloatText(pk.x - 6f, pk.y - 6f, "+22 MP", Color(0xFF9EC5FF))
          }
          PickupType.ELIXIR -> {
            player.hp = (player.hp + 1).coerceAtMost(player.maxHp)
            score += 100
            sound.playHeal()
            addFloatText(pk.x - 6f, pk.y - 6f, "+1 HP", Color(0xFFFF7096))
          }
          PickupType.SHROOM -> {
            player.mana = player.maxMana
            player.hp = (player.hp + 1).coerceAtMost(player.maxHp)
            score += 200
            sound.playHeal()
            addFloatText(pk.x - 12f, pk.y - 8f, "CURSED SHROOM!", Color(0xFFE08AFF))
          }
        }
        spawnBurst(pk.x, pk.y, Color(0xFFE8A8FF), 8, 55f)
      }
    }
  }

  fun emitHud() {
    val seasonMeta = GameData.SEASONS[seasonIdx]
    val stageTitle = GameData.LEVELS[currentStage]?.name ?: currentStage
    val b = boss?.takeIf { !it.defeated }
    _hud.value = HudSnapshot(
      screen = screen,
      currentStage = currentStage,
      stageTitle = stageTitle,
      seasonId = seasonMeta.id,
      seasonName = seasonMeta.name,
      isDayMode = isDayMode,
      currentWeapon = currentWeapon,
      unlockedWeaponCount = unlockedWeapons.size,
      hp = player.hp,
      maxHp = player.maxHp,
      mana = player.mana,
      maxMana = player.maxMana,
      shieldActive = player.shieldActive,
      score = score,
      souls = souls,
      activeCompanions = getActiveCompanions().map { it.copy() },
      selectedCompIdx = selectedCompIdx,
      debugAllCompanions = debugAllCompanions,
      bossName = b?.type?.dragonName,
      bossSubtitle = b?.type?.subtitle,
      bossHp = b?.hp ?: 0,
      bossMaxHp = b?.maxHp ?: 1,
      bossPhase = b?.phase ?: 1,
      bossColor = b?.type?.flameOuter ?: seasonMeta.palette.accent,
      bannerText = bannerText,
      bannerVisible = bannerTimer > 0f,
      redeemBoss = redeemBossType,
      fatalityTimer = fatalityTimer,
      selectSeasonIdx = selectSeasonIdx,
      selectStageIdx = selectStageIdx,
    )
  }
}
