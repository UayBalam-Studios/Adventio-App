package com.uaybalam.adventio.core.config

object SoundConfigCore {
    const val FOLDER = "sfx"
    const val PLACEHOLDER_PREFIX = "PH_"
    const val PLACEHOLDER_EXTENSION = ".wav"

    val EXTENSIONS = listOf(".mp3", ".ogg", ".wav")

    const val WINGS = "wings"
    const val ROAR = "roar"
    const val FIRE = "fire"
    const val THUD = "thud"
    val CREATURE_KINDS = listOf(WINGS, ROAR, FIRE, THUD)

    val FLYING_CLIPS = setOf("roam", "glide", "hover", "breath")

    const val SWING_BELL = "swing_bell"

    val EFFECT_SOUNDS = mapOf("fireflies" to "fireflies")

    val DISPLAY_SOUNDS = mapOf("a9_display" to "a9_hum")
    val DISPLAY_OFF_SOUNDS = mapOf("a9_display" to "a9_power_down")

    const val BALLISTA_CLICK = "ballista_click"
    const val BALLISTA_LOCK = "ballista_lock"
    const val BALLISTA_LOAD = "ballista_load"
    const val BALLISTA_TWANG = "ballista_twang"
    const val BOLT_HEAD = "bolt_head"
    const val BOLT_CHEST = "bolt_chest"
    const val FIREBALL_FLIGHT = "fireball_flight"
    const val FIREBALL_BURST = "fireball_burst"
    val MINIGAME_SOUNDS = listOf(BALLISTA_CLICK, BALLISTA_LOCK, BALLISTA_LOAD, BALLISTA_TWANG, BOLT_HEAD, BOLT_CHEST, FIREBALL_FLIGHT, FIREBALL_BURST)

    const val GATE_TICK = "gate_tick"
    const val GATE_CLICK = "gate_click"
    const val GATE_CLUNK = "gate_clunk"
    const val GATE_LATCH = "gate_latch"
    const val GATE_BUZZ = "gate_buzz"
    const val GATE_THUD = "gate_thud"
    const val GATE_CHIME = "gate_chime"
    const val GATE_DRUMS = "gate_drums"
    val GATE_SOUNDS = listOf(GATE_TICK, GATE_CLICK, GATE_CLUNK, GATE_LATCH, GATE_BUZZ, GATE_THUD, GATE_CHIME, GATE_DRUMS)

    const val BREACH_RAM = "breach_ram"
    const val BREACH_CRACK = "breach_crack"
    const val BREACH_CREAK = "breach_creak"
    const val BREACH_CLINK = "breach_clink"
    const val BREACH_KNOCK = "breach_knock"
    const val BREACH_CHOP = "breach_chop"
    const val BREACH_BURST = "breach_burst"
    val BREACH_SOUNDS = listOf(BREACH_RAM, BREACH_CRACK, BREACH_CREAK, BREACH_CLINK, BREACH_KNOCK, BREACH_CHOP, BREACH_BURST)

    const val STOPWORD_PICK = "stopword_pick"
    const val STOPWORD_WRONG = "stopword_wrong"
    const val STOPWORD_SCAN = "stopword_scan"
    const val STOPWORD_SILENCE = "stopword_silence"
    const val STOPWORD_CABLE = "stopword_cable"
    const val STOPWORD_LUNGE = "stopword_lunge"
    const val STOPWORD_GLASS = "stopword_glass"
    const val STOPWORD_SLAM = "stopword_slam"
    const val STOPWORD_HUM = "a9_hum"
    const val STOPWORD_POWER_DOWN = "a9_power_down"
    val STOPWORD_SOUNDS =
        listOf(STOPWORD_PICK, STOPWORD_WRONG, STOPWORD_SCAN, STOPWORD_SILENCE, STOPWORD_CABLE, STOPWORD_LUNGE, STOPWORD_GLASS, STOPWORD_SLAM)

    fun creatureSound(
        model: String,
        kind: String,
    ): String = "${model}_$kind"

    fun names(creatureModels: Collection<String>): Set<String> =
        creatureModels.flatMap { model -> CREATURE_KINDS.map { creatureSound(model, it) } }.toSet() +
            SWING_BELL + EFFECT_SOUNDS.values + DISPLAY_SOUNDS.values + DISPLAY_OFF_SOUNDS.values + MINIGAME_SOUNDS + GATE_SOUNDS + BREACH_SOUNDS +
            STOPWORD_SOUNDS

    fun fileFor(
        name: String,
        files: Set<String>,
    ): String? = EXTENSIONS.map { name + it }.firstOrNull { it in files } ?: (PLACEHOLDER_PREFIX + name + PLACEHOLDER_EXTENSION).takeIf { it in files }
}
