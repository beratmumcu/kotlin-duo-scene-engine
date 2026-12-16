package dev.beratmumcu.duo

/** Deterministic virtual clock. A UI adapter would complete flights from its renderer. */
fun main() {
    val stage = object : Stage {
        var time = 0L
        override fun show(prop: Prop, owner: Slot?): Boolean {
            println("0 ms  $prop at $owner")
            return true
        }
        override fun pose(slot: Slot, move: Move) = println("$time ms  $slot $move")
        override fun waitFor(ms: Long, done: () -> Unit) { time += ms; done() }
        override fun flyTo(target: Slot, ms: Long, arrived: () -> Unit) {
            time += ms
            println("$time ms  arrived at $target")
            arrived()
        }
        override fun clear() = println("$time ms  cleared")
    }
    DuoPlayer(stage) { println(it) }.play(Scene.exchange())
}
