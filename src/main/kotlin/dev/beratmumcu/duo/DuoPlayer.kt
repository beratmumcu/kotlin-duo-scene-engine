package dev.beratmumcu.duo

enum class Slot {
    FIRST, SECOND;
    fun other() = if (this == FIRST) SECOND else FIRST
}

enum class Prop {
    BALL, LEAF, CUSHION, NONE;
    val travels get() = this == BALL || this == LEAF
}

enum class Move { READY, GREET, PASS, CATCH, CELEBRATE, REST }
enum class End { COMPLETED, CANCELLED, UNAVAILABLE }

data class Step(val actor: Slot, val move: Move, val durationMs: Long)

data class Scene(val prop: Prop, val steps: List<Step>) {
    fun validate() {
        val min = if (prop.travels) 5 else 3
        require(steps.size in min..12) { "Expected $min to 12 steps" }
        require(steps.all { it.durationMs in 150..3000 }) { "Each step must last 150 to 3000 ms" }
        require(steps.sumOf { it.durationMs } <= 12000) { "Scene exceeds 12 seconds" }
        if (!prop.travels) {
            require(steps.none { it.move == Move.PASS || it.move == Move.CATCH }) {
                "Only a ball or leaf can travel"
            }
            return
        }
        require(steps.first().move == Move.READY) { "Start with READY" }
        var owner = steps.first().actor
        var passes = 0
        var inFlight = false
        for ((i, step) in steps.withIndex()) {
            require(inFlight == (step.move == Move.CATCH)) { "Unexpected or missing catch at step $i" }
            when (step.move) {
                Move.PASS -> {
                    require(owner == step.actor) { "Only the owner may pass at step $i" }
                    owner = owner.other()
                    passes++
                    inFlight = true
                }
                Move.CATCH -> {
                    require(owner == step.actor) { "Wrong receiver at step $i" }
                    inFlight = false
                }
                else -> Unit
            }
        }
        require(passes == 2 && !inFlight) { "Expected one complete round trip" }
    }

    companion object {
        fun exchange(prop: Prop = Prop.BALL, first: Slot = Slot.FIRST): Scene {
            require(prop.travels)
            val flight = if (prop == Prop.LEAF) 1100L else 750L
            return Scene(prop, listOf(
                Step(first, Move.READY, 450),
                Step(first, Move.PASS, flight),
                Step(first.other(), Move.CATCH, 350),
                Step(first.other(), Move.PASS, flight),
                Step(first, Move.CATCH, 600)
            ))
        }

        fun rest() = Scene(Prop.CUSHION, listOf(
            Step(Slot.FIRST, Move.GREET, 500),
            Step(Slot.SECOND, Move.REST, 1700),
            Step(Slot.FIRST, Move.CELEBRATE, 600)
        ))
    }
}

/** Call all methods and callbacks on one thread. clear() releases timers and any visible prop. */
interface Stage {
    fun show(prop: Prop, owner: Slot?): Boolean
    fun pose(slot: Slot, move: Move)
    fun waitFor(ms: Long, done: () -> Unit)
    fun flyTo(target: Slot, ms: Long, arrived: () -> Unit)
    fun clear()
}

/** The host supplies the clock. Only the flight callback can trigger the next catch. */
class DuoPlayer(private val stage: Stage, private val ended: (End) -> Unit = {}) {
    private var token = 0L
    private var steps = emptyList<Step>()
    private var index = 0
    private var manual = false
    private var pending: (() -> Unit)? = null
    val running get() = steps.isNotEmpty()
    val canStep get() = pending != null

    fun play(scene: Scene, reducedMotion: Boolean = false, stepMode: Boolean = false) {
        val snapshot = scene.copy(steps = scene.steps.toList())
        snapshot.validate()
        val before = token
        val replacing = running
        stop()
        // A cancellation listener may already have started a replacement.
        if (replacing && token != before + 1) return
        index = 0
        manual = stepMode
        steps = if (reducedMotion) listOf(Step(Slot.FIRST, Move.GREET, 1200)) else snapshot.steps
        val prop = if (reducedMotion) Prop.NONE else snapshot.prop
        val owner = if (prop.travels) steps.first().actor else null
        if (prop != Prop.NONE && !stage.show(prop, owner)) {
            finish(End.UNAVAILABLE)
            return
        }
        advance()
    }

    /** In step mode the next pose is locked until an in-flight prop arrives. */
    fun step(): Boolean {
        val action = pending ?: return false
        pending = null
        action()
        return true
    }

    private fun advance() {
        if (index == steps.size) return finish(End.COMPLETED)
        val step = steps[index++]
        val current = ++token
        val other = step.actor.other()
        stage.pose(step.actor, step.move)
        val response = when (step.move) {
            Move.PASS -> Move.READY
            Move.READY, Move.GREET -> Move.GREET
            Move.CATCH -> if (index == steps.size) Move.CELEBRATE else Move.READY
            Move.REST -> Move.REST
            Move.CELEBRATE -> Move.CELEBRATE
        }
        stage.pose(other, response)
        val complete = {
            if (token == current && running) {
                token++
                if (manual) pending = ::advance else advance()
            }
        }
        if (step.move == Move.PASS) stage.flyTo(other, step.durationMs, complete)
        else if (manual) complete() else stage.waitFor(step.durationMs, complete)
    }

    fun stop() = finish(End.CANCELLED)

    private fun finish(reason: End) {
        if (!running) return
        token++
        steps = emptyList()
        pending = null
        stage.clear()
        ended(reason)
    }
}
