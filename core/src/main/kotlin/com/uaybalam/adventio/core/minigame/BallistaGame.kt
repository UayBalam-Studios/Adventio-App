package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.Rng
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.sqrt

enum class MinigameResult { WIN, LOSE }

enum class BallistaStep { LOAD, WIND, AIM }

sealed interface BallistaInput {
    val label: String

    data object Rack : BallistaInput {
        override val label = "rack"
    }

    data class Hold(val on: Boolean) : BallistaInput {
        override val label = "hold"
    }

    data class Crank(val turns: Float) : BallistaInput {
        override val label = "crank"
    }

    data class Tiller(val dxM: Float, val dyM: Float) : BallistaInput {
        override val label = "tiller"
    }

    data object Trigger : BallistaInput {
        override val label = "trigger"
    }

    data class SetAim(val aim: Aim) : BallistaInput {
        override val label = "set_aim"
    }

    data class RukulTo(val spot: Int) : BallistaInput {
        override val label = "rukul_to"
    }

    data object RukulAttack : BallistaInput {
        override val label = "rukul_attack"
    }

    data class RukulHold(val on: Boolean) : BallistaInput {
        override val label = "rukul_hold"
    }
}

sealed interface BallistaEvent {
    data object Loaded : BallistaEvent

    data class Click(val clicks: Int) : BallistaEvent

    data object Cocked : BallistaEvent

    data class Fired(val bolt: Int, val aim: Aim) : BallistaEvent

    data class Hit(val bolt: Int, val part: HitPart, val at: Vec3, val distM: Float, val hits: Int) : BallistaEvent

    data class Missed(val bolt: Int, val nearestHeadM: Float) : BallistaEvent

    data class Glide(val from: Int, val to: Int) : BallistaEvent

    data class Attack(val spot: Int) : BallistaEvent

    data class FireballOut(val id: Int) : BallistaEvent

    data class Burst(val id: Int, val burns: Int) : BallistaEvent

    data object Interrupted : BallistaEvent

    data class Rejected(val input: String, val reason: String) : BallistaEvent

    data class Over(val result: MinigameResult) : BallistaEvent
}

object MinigameClock {
    fun dt(
        lastNanos: Long?,
        nowNanos: Long,
        playing: Boolean,
    ): Float = if (!playing || lastNanos == null) 0f else ((nowNanos - lastNanos) / NANOS_PER_S).coerceIn(0f, BallistaConfigCore.MAX_FRAME_S)

    private const val NANOS_PER_S = 1e9f
}

data class BallistaSetup(
    val eye: Vec3,
    val rig: BallistaRig = BallistaRig.DEFAULT,
    val timing: RukulTiming = RukulTiming.DEFAULT,
    val track: HitTrack = HitTrack.DEFAULT,
)

data class BallistaState(
    val timeS: Float = 0f,
    val aim: Aim = Aim.REST,
    val loaded: Boolean = false,
    val crank: Crank = Crank(),
    val holding: Boolean = false,
    val bolts: List<Bolt> = emptyList(),
    val fireballs: List<Fireball> = emptyList(),
    val rukul: Rukul,
    val shots: Int = 0,
    val hits: Int = 0,
    val chestHits: Int = 0,
    val burns: Int = 0,
    val result: MinigameResult? = null,
    val nextId: Int = 1,
    val rngState: Long,
    val rngDraws: Int,
) {
    val step: BallistaStep
        get() =
            when {
                !loaded -> BallistaStep.LOAD
                !crank.cocked -> BallistaStep.WIND
                else -> BallistaStep.AIM
            }
}

data class BallistaFrame(val state: BallistaState, val events: List<BallistaEvent>)

data class GuideDot(val at: Vec3, val scale: Float)

data class AimGuide(val points: List<Vec3>, val ring: AimRing?, val lead: Float = 0f) {
    fun dots(
        eye: Vec3,
        clear: Float,
        edgeFade: Float,
    ): List<GuideDot> {
        val n = points.size
        val ringFade = ring?.let { ringFade(it, eye, clear, edgeFade) }
        return points.mapIndexedNotNull { k, p ->
            val ends = minOf(k + lead, n - k - lead).coerceIn(0f, 1f)
            val scale = minOf(ends, ringFade?.invoke(p) ?: 1f)
            if (scale > 0f) GuideDot(p, scale) else null
        }
    }

    private fun ringFade(
        ring: AimRing,
        eye: Vec3,
        clear: Float,
        edgeFade: Float,
    ): (Vec3) -> Float {
        val toRing = ring.center - eye
        val reach = toRing.length()
        if (reach < MIN_REACH_M) return { 1f }
        val ringAngle = atan(ring.radius / reach)
        val edge = ringAngle * clear
        val band = (ringAngle * edgeFade).coerceAtLeast(MIN_BAND_RAD)
        return { p ->
            val toDot = p - eye
            val length = toDot.length()
            if (length < MIN_REACH_M) {
                1f
            } else {
                val seen = acos((toDot.dot(toRing) / (length * reach)).coerceIn(-1f, 1f))
                ((seen - edge) / band).coerceIn(0f, 1f)
            }
        }
    }

    private companion object {
        const val MIN_REACH_M = 1e-4f
        const val MIN_BAND_RAD = 1e-4f
    }
}

data class AimRing(val center: Vec3, val along: Vec3, val radius: Float)

object BallistaGame {
    fun start(
        seed: Long,
        scene: Int,
    ): BallistaState {
        val rng = Rng.seeded(seed xor (BallistaConfigCore.SEED_SALT * (scene + 1)))
        val rukul = RukulBrain.start(rng)
        return BallistaState(rukul = rukul, rngState = rng.state, rngDraws = rng.draws)
    }

    fun step(
        state: BallistaState,
        inputs: List<BallistaInput>,
        dtS: Float,
        setup: BallistaSetup,
    ): BallistaFrame {
        if (state.result != null) return BallistaFrame(state, emptyList())
        val run = Stepper(state, setup)
        inputs.forEach(run::apply)
        var left = dtS.coerceIn(0f, BallistaConfigCore.MAX_FRAME_S)
        while (left > 0f && run.state.result == null) {
            val h = minOf(left, BallistaConfigCore.SUBSTEP_S)
            run.advance(h)
            left -= h
        }
        return BallistaFrame(run.state, run.events)
    }

    fun rukul(
        state: BallistaState,
        setup: BallistaSetup,
    ): RukulPose = RukulBrain.pose(state.rukul, state.timeS, setup.eye)

    fun aimAt(
        state: BallistaState,
        setup: BallistaSetup,
        part: HitPart,
    ): Aim? = aimAtPoint(setup.track.spheres(rukul(state, setup)).first { it.part == part }.center, setup.rig, state.aim)

    fun aimAtPoint(
        target: Vec3,
        rig: BallistaRig,
        from: Aim = Aim.REST,
    ): Aim? {
        var aim = from
        repeat(AIM_ITERATIONS) {
            val d = target - rig.muzzleAt(aim)
            val across = sqrt(d.x * d.x + d.z * d.z)
            val pitch = Flight.pitchFor(across, d.y) ?: return null
            aim = Aim(aimYawOf(d), pitch)
        }
        return aim.takeIf { it.withinLimits }
    }

    fun guide(
        state: BallistaState,
        setup: BallistaSetup,
    ): AimGuide {
        val start = setup.rig.muzzleAt(state.aim)
        val velocity = state.aim.direction * BallistaConfigCore.BOLT_SPEED_MPS
        val head = setup.track.spheres(rukul(state, setup)).first { it.part == HitPart.HEAD }
        val across = sqrt(velocity.x * velocity.x + velocity.z * velocity.z)
        val toHead = head.center - start
        val reachS = if (across < MIN_SPEED_ACROSS) null else sqrt(toHead.x * toHead.x + toHead.z * toHead.z) / across
        val endS = minOf(reachS ?: Float.MAX_VALUE, Flight.landS(start, velocity), BallistaConfigCore.BOLT_LIFE_S)
        val lead = (state.timeS * BallistaConfigCore.AIM_GUIDE_FLOW_HZ).let { it - floor(it) }
        val points = (0 until BallistaConfigCore.AIM_GUIDE_DOTS).map { k -> Flight.at(start, velocity, endS * (k + lead) / BallistaConfigCore.AIM_GUIDE_DOTS) }
        val ring =
            reachS?.takeIf { it <= endS }?.let { t ->
                AimRing(Flight.at(start, velocity, t), Flight.velocityAt(velocity, t).normalizedOr(state.aim.direction), head.radius + BallistaConfigCore.BOLT_RADIUS_M)
            }
        return AimGuide(points, ring, lead)
    }

    private const val AIM_ITERATIONS = 6
    private const val MIN_SPEED_ACROSS = 1e-3f
}

private class Stepper(
    var state: BallistaState,
    private val setup: BallistaSetup,
) {
    val events = mutableListOf<BallistaEvent>()
    private val rng: Rng = Rng.restore(state.rngState, state.rngDraws)

    fun apply(input: BallistaInput) {
        val s = state
        when (input) {
            BallistaInput.Rack ->
                if (s.loaded) {
                    reject(input, "loaded")
                } else {
                    state = s.copy(loaded = true)
                    events += BallistaEvent.Loaded
                }
            is BallistaInput.Hold -> state = s.copy(holding = input.on)
            is BallistaInput.Crank -> if (s.crank.cocked) reject(input, "cocked") else wind(input.turns)
            is BallistaInput.Tiller -> state = s.copy(aim = Tiller.swing(s.aim, input.dxM, input.dyM, setup.rig))
            BallistaInput.Trigger ->
                when {
                    !s.loaded -> reject(input, "not_loaded")
                    !s.crank.cocked -> reject(input, "not_cocked")
                    else -> fire()
                }
            is BallistaInput.SetAim -> state = s.copy(aim = input.aim.clamped())
            is BallistaInput.RukulTo -> glideTo(input.spot.coerceIn(0, BallistaStaging.SPOTS - 1))
            BallistaInput.RukulAttack -> state = s.copy(rukul = s.rukul.copy(attackAtS = s.timeS))
            is BallistaInput.RukulHold -> state = s.copy(rukul = s.rukul.copy(held = input.on))
        }
        save()
    }

    fun advance(h: Float) {
        val t0 = state.timeS
        val t1 = t0 + h
        state = state.copy(timeS = t1)
        if (state.holding && !state.crank.cocked) wind(BallistaConfigCore.WIND_TURNS_PER_S * h)
        think(t1)
        flyBolts(t0, t1)
        if (state.result == null) flyFireballs(t1)
        save()
    }

    private fun reject(
        input: BallistaInput,
        reason: String,
    ) {
        events += BallistaEvent.Rejected(input.label, reason)
    }

    private fun wind(turns: Float) {
        val before = state.crank
        val after = before.wind(turns)
        state = state.copy(crank = after)
        for (click in before.clicks + 1..after.clicks) events += BallistaEvent.Click(click)
        if (!before.cocked && after.cocked) events += BallistaEvent.Cocked
    }

    private fun fire() {
        val s = state
        val bolt = Bolt(s.nextId, setup.rig.muzzleAt(s.aim), s.aim.direction * BallistaConfigCore.BOLT_SPEED_MPS, s.timeS, s.timeS)
        state = s.copy(loaded = false, crank = Crank(), holding = false, bolts = s.bolts + bolt, shots = s.shots + 1, nextId = s.nextId + 1)
        events += BallistaEvent.Fired(bolt.id, s.aim)
    }

    private fun glideTo(spot: Int) {
        val r = state.rukul
        if (r.move == RukulMove.FELLED || spot == r.spot && r.move != RukulMove.GLIDE) return
        state = state.copy(rukul = r.copy(from = r.spot, spot = spot, move = RukulMove.GLIDE, sinceS = state.timeS, fired = false))
        events += BallistaEvent.Glide(r.spot, spot)
    }

    private fun think(t: Float) {
        val r = state.rukul
        when (r.move) {
            RukulMove.HOVER ->
                when {
                    r.held -> Unit
                    t >= r.attackAtS -> {
                        state = state.copy(rukul = r.copy(move = RukulMove.BREATH, sinceS = t, fired = false))
                        events += BallistaEvent.Attack(r.spot)
                    }
                    t >= r.moveAtS -> {
                        val to = RukulBrain.neighbour(r.spot, rng)
                        state = state.copy(rukul = r.copy(from = r.spot, spot = to, move = RukulMove.GLIDE, sinceS = t))
                        events += BallistaEvent.Glide(r.spot, to)
                    }
                }
            RukulMove.GLIDE ->
                if (t >= r.sinceS + BallistaConfigCore.GLIDE_S) {
                    state = state.copy(rukul = r.copy(from = r.spot, move = RukulMove.HOVER, sinceS = t, moveAtS = t + RukulBrain.hoverS(rng)))
                }
            RukulMove.BREATH -> {
                if (!r.fired && t >= r.sinceS + setup.timing.fireS) launchFireball(t)
                val now = state.rukul
                if (t >= now.sinceS + setup.timing.clipS) {
                    state = state.copy(rukul = now.copy(move = RukulMove.HOVER, sinceS = t, moveAtS = t + RukulBrain.hoverS(rng), attackAtS = t + RukulBrain.attackS(rng)))
                }
            }
            RukulMove.FELLED -> Unit
        }
    }

    private fun launchFireball(t: Float) {
        val s = state
        val from = RukulBrain.mouth(RukulBrain.pose(s.rukul, t, setup.eye), setup.timing)
        val toEye = setup.eye - from
        val reach = toEye.length()
        val to = if (reach > BallistaConfigCore.BURST_SHORT_M) from + toEye * ((reach - BallistaConfigCore.BURST_SHORT_M) / reach) else from
        val ball = Fireball(s.nextId, from, to, t)
        state = s.copy(rukul = s.rukul.copy(fired = true), fireballs = s.fireballs + ball, nextId = s.nextId + 1)
        events += BallistaEvent.FireballOut(ball.id)
    }

    private fun flyBolts(
        t0: Float,
        t1: Float,
    ) {
        if (state.bolts.isEmpty()) return
        val spheres = setup.track.spheres(RukulBrain.pose(state.rukul, t1, setup.eye))
        val head = spheres.first { it.part == HitPart.HEAD }
        val kept = mutableListOf<Bolt>()
        for (bolt in state.bolts) {
            if (state.result != null) {
                kept += bolt
                continue
            }
            val a = bolt.at(t0)
            val b = bolt.at(t1)
            val pass = (Flight.closest(a, b, head.center) - head.center).length() - head.radius - BallistaConfigCore.BOLT_RADIUS_M
            val flown = if (bolt.spent) bolt else bolt.copy(nearestHeadM = minOf(bolt.nearestHeadM, pass))
            val hit = if (bolt.spent || state.rukul.move == RukulMove.FELLED) null else firstHit(a, b, spheres)
            when {
                hit != null -> strike(flown, hit, t1)?.let { kept += it }
                t1 - bolt.firedAtS > BallistaConfigCore.BOLT_LIFE_S || b.y < 0f -> if (!bolt.spent) events += BallistaEvent.Missed(bolt.id, flown.nearestHeadM)
                else -> kept += flown
            }
        }
        state = state.copy(bolts = kept)
    }

    private data class Strike(val sphere: HitSphere, val at: Vec3, val distM: Float)

    private fun firstHit(
        a: Vec3,
        b: Vec3,
        spheres: List<HitSphere>,
    ): Strike? {
        for (sphere in spheres) {
            val at = Flight.closest(a, b, sphere.center)
            val dist = (at - sphere.center).length()
            if (dist <= sphere.radius + BallistaConfigCore.BOLT_RADIUS_M) return Strike(sphere, at, dist)
        }
        return null
    }

    private fun strike(
        bolt: Bolt,
        hit: Strike,
        t: Float,
    ): Bolt? {
        val s = state
        return when (hit.sphere.part) {
            HitPart.HEAD -> {
                val hits = s.hits + 1
                var rukul = s.rukul
                if (hits >= BallistaConfigCore.HEAD_HITS_TO_WIN) {
                    val at = RukulBrain.pose(rukul, t, setup.eye).position
                    rukul = rukul.copy(move = RukulMove.FELLED, sinceS = t, felledAt = at)
                    state = s.copy(hits = hits, rukul = rukul, result = MinigameResult.WIN)
                    events += BallistaEvent.Hit(bolt.id, HitPart.HEAD, hit.at, hit.distM, hits)
                    events += BallistaEvent.Over(MinigameResult.WIN)
                    return null
                }
                if (BallistaConfigCore.HEAD_HIT_INTERRUPTS && rukul.move == RukulMove.BREATH && !rukul.fired) {
                    rukul = rukul.copy(move = RukulMove.HOVER, sinceS = t, moveAtS = t + RukulBrain.hoverS(rng), attackAtS = t + RukulBrain.attackS(rng))
                    events += BallistaEvent.Interrupted
                }
                state = s.copy(hits = hits, rukul = rukul)
                events += BallistaEvent.Hit(bolt.id, HitPart.HEAD, hit.at, hit.distM, hits)
                null
            }
            HitPart.CHEST -> {
                val normal = (hit.at - hit.sphere.center).normalizedOr(Vec3(0f, 0f, 1f))
                val v = bolt.velocityAt(t)
                val bounced = (v - normal * (2f * v.dot(normal))) * BallistaConfigCore.RICOCHET_SPEED
                val sooner = minOf(s.rukul.attackAtS, t + BallistaConfigCore.CHEST_HIT_ATTACK_S)
                state = s.copy(chestHits = s.chestHits + 1, rukul = s.rukul.copy(attackAtS = sooner))
                events += BallistaEvent.Hit(bolt.id, HitPart.CHEST, hit.at, hit.distM, s.hits)
                Bolt(bolt.id, hit.at, bounced, t, bolt.firedAtS, spent = true)
            }
        }
    }

    private fun flyFireballs(t: Float) {
        val s = state
        if (s.fireballs.none { t >= it.burstAtS }) return
        var burns = s.burns
        val flying = mutableListOf<Fireball>()
        for (ball in s.fireballs) {
            if (t >= ball.burstAtS && burns < BallistaConfigCore.BURNS_TO_LOSE) {
                burns++
                events += BallistaEvent.Burst(ball.id, burns)
            } else {
                flying += ball
            }
        }
        val over = burns >= BallistaConfigCore.BURNS_TO_LOSE
        state = s.copy(burns = burns, fireballs = flying, result = if (over) MinigameResult.LOSE else null)
        if (over) events += BallistaEvent.Over(MinigameResult.LOSE)
    }

    private fun save() {
        state = state.copy(rngState = rng.state, rngDraws = rng.draws)
    }
}
