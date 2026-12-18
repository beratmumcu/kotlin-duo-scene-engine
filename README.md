# Kotlin Duo Scene Engine

[![JVM checks](https://github.com/beratmumcu/kotlin-duo-scene-engine/actions/workflows/check.yml/badge.svg)](https://github.com/beratmumcu/kotlin-duo-scene-engine/actions/workflows/check.yml)

A Kotlin/JVM library for coordinating two actors and one shared prop. A receiver catches a ball only when the renderer reports that it arrived. The same scene can run on a canvas, in a step-by-step editor or in a deterministic test.

The engine has no Android dependencies, private artwork, coroutine runtime or background clock. See the [Android Canvas demo](https://github.com/beratmumcu/android-screen-pet-behaviors) for a working adapter.

![Console trace of one ball passing between two actors. Each catch follows the arrival event.](docs/round-trip.gif)

The animation replays the console output below. Playback pauses briefly to make each event readable.

## Run a round trip

Use JDK 17 or 21 and the included Gradle wrapper. On Windows use `gradlew.bat`.

```sh
./gradlew test demo
```

The [console example](src/test/kotlin/dev/beratmumcu/duo/Demo.kt) advances a virtual clock. The key transition is visible in the trace:

```text
450 ms  FIRST PASS
450 ms  SECOND READY
1200 ms  arrived at SECOND
1200 ms  SECOND CATCH
1200 ms  FIRST READY
```

## Use it in another project

Clone this repository alongside your project. Add the following to `settings.gradle.kts`:

```kotlin
includeBuild("../kotlin-duo-scene-engine")
```

Then add the dependency in the consuming module:

```kotlin
dependencies {
    implementation("dev.beratmumcu:kotlin-duo-scene-engine:1.0.0")
}
```

Gradle resolves the coordinates from the included build. Alternatively, run `./gradlew publishToMavenLocal` and add `mavenLocal()` to your repositories. This project does not require a package registry account.

## Playback

```kotlin
import dev.beratmumcu.duo.*

fun preview(stage: Stage): DuoPlayer {
    val player = DuoPlayer(stage) { reason -> println(reason) }
    player.play(Scene.exchange(Prop.LEAF, Slot.SECOND), stepMode = true)
    return player
}
```

Call `player.step()` on each Next action. It returns false during flight. Use `play(Scene.rest())` for a cushion, `play(Scene.exchange())` for a ball, or `reducedMotion = true` for a brief greeting without a prop. Call `stop()` on dismissal or when the host leaves the screen.

### Implementing Stage

| Method | Host responsibility |
| --- | --- |
| `show` | Display one prop. A stationary prop has no owner. Return false if the surface is unavailable. |
| `pose` | Draw the requested move for one actor. |
| `waitFor` | Schedule completion after the requested milliseconds. |
| `flyTo` | Animate the existing prop, then invoke the arrival callback. |
| `clear` | Cancel timers and animations and remove the prop. |

Use one thread for the player and its callbacks. A valid replacement cancels the active run. Duplicate completions and callbacks from a stopped run are ignored. Invalid input throws before replacing a running scene. End reasons are `COMPLETED`, `CANCELLED` and `UNAVAILABLE`.

### Scene rules

- A ball or leaf starts with READY and takes 5–12 steps. The holder passes twice in total, once in each direction. Each PASS must be followed by the receiver's CATCH.
- A cushion or a scene with no prop takes 3–12 steps and cannot contain PASS or CATCH.
- Each step lasts 150–3,000 ms. The full script may request at most 12,000 ms. In manual mode the user controls the pauses.

Adapted from the scene player in PixelBuddy. [MIT license](LICENSE).
