# Tuples

An Android implementation of the card game **Set** built with **Kotlin** and **Jetpack Compose**, supporting both single-device tabletop play and multi-device local Wi-Fi play for 1–4 players.

## Features

* **Single-Device Play (1–4 Players):**
  * **Solo (1 player):** Tap any three cards directly—no buzzer button required.
  * **Duo / Trio / Quad (2–4 players):** Tabletop layout with top player buttons rotated 180°. Press your **SET!** button to lock other players and claim a Set within the time limit; selecting a third card submits automatically.
* **Local Wi-Fi Multi-Device Play (2–4 Players):**
  * Host or join a room on the same Wi-Fi network with automatic discovery (NSD/mDNS) plus manual IP fallback.
  * Host-configurable claiming mode: **Direct Race** (each player selects 3 cards privately on their own screen; first valid Set wins) or **Buzz-In Lock** (shared timed claim).
  * Host-authoritative sync, mid-game reconnect support, graceful room close handling, and anyone-can-pause/resume.
* **Smart Dealing:** Cards stay in place when replaced. If no valid Set exists on the board, an extra card is dealt automatically with an on-screen notification.
* **Configurable Rules (Persisted):** Player count, player names, claim time limit, optional `-1` point penalty, and optional lockout cooldown on invalid Sets or timeouts.
* **Game Timer & Per-Mode Leaderboards:** Continuous game clock with top-10 fastest completion leaderboards tracked separately for Solo, Duo, Trio, and Quad games hosted on the device (with expandable player initials in multiplayer modes).
* **Pause & Anti-Peek:** Manual pause button and automatic pause when backgrounded (single-device)—flips all cards face-down and blocks Android's Recent Apps thumbnail preview from revealing the board.

## Project Structure

* `:game-core` — Pure-Kotlin Set game engine, rules, timers, leaderboard logic, and multi-device wire protocol/room controller (zero Android dependencies, structured for future Kotlin Multiplatform and online play).
* `:app` — Android Jetpack Compose UI, custom vector card renderer, adaptive launcher icon, LAN WebSocket/NSD transport, and local persistence.

## Building & Testing

Open the project in Android Studio and run the `app` configuration, or use Gradle from the command line:

```bash
./gradlew :game-core:test :app:assembleDebug
```
