package dev.beratmumcu.duo

import org.junit.Assert.*
import org.junit.Test

class DuoPlayerTest {
    private class Fake : Stage {
        var visible = false
        var available = true
        var callback: (() -> Unit)? = null
        val poses = mutableListOf<Pair<Slot, Move>>()
        val flights = mutableListOf<Slot>()
        val ends = mutableListOf<End>()
        val player = DuoPlayer(this) { ends.add(it) }
        override fun show(prop: Prop, owner: Slot?): Boolean {
            check(!visible)
            assertEquals(prop.travels, owner != null)
            visible = available
            return available
        }
        override fun pose(slot: Slot, move: Move) { poses.add(slot to move) }
        override fun waitFor(ms: Long, done: () -> Unit) { callback = done }
        override fun flyTo(target: Slot, ms: Long, arrived: () -> Unit) {
            flights.add(target)
            callback = arrived
        }
        override fun clear() { visible = false; callback = null }
        fun tick() = checkNotNull(callback).invoke()
    }

    @Test fun roundTripsStartAtEitherSide() {
        for (prop in listOf(Prop.BALL, Prop.LEAF)) for (slot in Slot.entries) {
            val f = Fake()
            f.player.play(Scene.exchange(prop, slot))
            f.tick()
            assertFalse(f.poses.any { it.second == Move.CATCH })
            val arrival = f.callback!!
            arrival()
            arrival()
            assertEquals(slot.other() to Move.CATCH, f.poses[4])
            assertEquals(6, f.poses.size)
            repeat(3) { f.tick() }
            assertEquals(listOf(slot.other(), slot), f.flights)
            assertEquals(listOf(End.COMPLETED), f.ends)
            assertFalse(f.visible)
        }
    }

    @Test fun stopAndReplayIgnoreEveryOldCallback() {
        repeat(5) { position ->
            val f = Fake()
            f.player.play(Scene.exchange())
            repeat(position) { f.tick() }
            val old = f.callback!!
            f.player.stop()
            f.player.stop()
            f.player.play(Scene.rest())
            val before = f.poses.toList()
            old()
            assertEquals(before, f.poses)
            repeat(3) { f.tick() }
            assertEquals(listOf(End.CANCELLED, End.COMPLETED), f.ends)
        }
    }

    @Test fun manualModeWaitsForArrival() {
        val f = Fake()
        f.player.play(Scene.exchange(), stepMode = true)
        assertTrue(f.player.step())
        assertFalse(f.player.step())
        f.tick()
        assertTrue(f.player.step())
        assertEquals(Slot.SECOND to Move.CATCH, f.poses[4])
        f.player.stop()
        assertFalse(f.player.canStep)
    }

    @Test fun reducedMotionReplacesFlightWithGreeting() {
        val f = Fake()
        f.player.play(Scene.exchange())
        f.tick()
        f.player.play(Scene.rest(), reducedMotion = true)
        assertFalse(f.visible)
        assertTrue(f.poses.takeLast(2).all { it.second == Move.GREET })
        f.tick()
        assertFalse(f.player.running)
    }

    @Test fun rejectsBadOrderAndTimingWithoutStoppingCurrentRun() {
        val f = Fake()
        val scene = Scene.exchange()
        f.player.play(scene)
        val steps = scene.steps
        for (bad in listOf(steps.dropLast(1), steps + steps + steps, steps.map { it.copy(durationMs = 149) },
            steps.map { it.copy(durationMs = 3001) }, steps.map { it.copy(durationMs = 3000) },
            steps.map { if (it.move == Move.CATCH) it.copy(actor = it.actor.other()) else it },
            steps.map { if (it.move == Move.PASS) it.copy(actor = it.actor.other()) else it })) {
            assertThrows(IllegalArgumentException::class.java) { f.player.play(scene.copy(steps = bad)) }
        }
        assertThrows(IllegalArgumentException::class.java) { scene.copy(prop = Prop.NONE).validate() }
        assertTrue(f.player.running)
        assertTrue(f.ends.isEmpty())
    }

    @Test fun unavailableStageAndNoProp() {
        val f = Fake()
        f.available = false
        f.player.play(Scene.exchange())
        f.player.play(Scene.rest().copy(prop = Prop.NONE))
        repeat(3) { f.tick() }
        assertEquals(listOf(End.UNAVAILABLE, End.COMPLETED), f.ends)
        assertTrue(f.flights.isEmpty())
    }

    @Test fun playbackCopiesMutableInput() {
        val f = Fake()
        val steps = Scene.rest().steps.toMutableList()
        f.player.play(Scene(Prop.CUSHION, steps))
        steps.clear()
        repeat(3) { f.tick() }
        assertEquals(listOf(End.COMPLETED), f.ends)
    }
}
