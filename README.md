# Tuples

An Android implementation of the card game **Set** built with **Kotlin** and **Jetpack Compose**, designed for 1–4 players on a single device.

## Features

* **1–4 Players on One Device:**
  * **Solo (1 player):** Tap any three cards directly—no buzzer button required.
  * **Duo / Trio / Quad (2–4 players):** Tabletop layout with top player buttons rotated 180°. Press your **SET!** button to lock other players and claim a Set within the time limit; selecting a third card submits automatically.
* **Smart Dealing:** Cards stay in place when replaced. If no valid Set exists on the board, an extra card is dealt automatically with an on-screen notification.
* **Configurable Rules (Persisted):** Player count, player names, claim time limit, optional `-1` point penalty, and optional lockout cooldown on invalid Sets or timeouts.
* **Game Timer & Per-Mode Leaderboards:** Continuous game clock with top-10 fastest completion leaderboards tracked separately for Solo, Duo, Trio, and Quad modes.
* **Pause & Anti-Peek:** Manual pause button and automatic pause when backgrounded—flips all cards face-down and blocks Android's Recent Apps thumbnail preview from revealing the board.

## Project Structure

* `:game-core` — Pure-Kotlin Set game engine, rules, timers, and leaderboard logic (zero Android dependencies, structured for future Kotlin Multiplatform and multi-device play).
* `:app` — Android Jetpack Compose UI, custom vector card renderer, adaptive launcher icon, and local persistence.

## Building & Testing

Open the project in Android Studio and run the `app` configuration, or use Gradle from the command line:

```bash
./gradlew :game-core:test :app:assembleDebug
```
