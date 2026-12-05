# KOTH Zone

King of the Hill events for Paper servers: one player holds a zone alone long enough to win, with a schedule, a bossbar, a particle outline of the zone, command rewards and PlaceholderAPI placeholders.

![demo](docs/demo.gif)

## Download
- [Hangar](https://hangar.papermc.io/mmartis/KOTH-Zone) (recommended)
- [GitHub Releases](https://github.com/mmartis-pixel/KOTH-Zone/releases/latest)

## Features
- Box-shaped arenas set in game with two corners; the zone reaches 2 blocks above the top corner, so jumping does not throw anyone out.
- One player alone in the zone captures; with two or more the zone is contested and the capper's time pauses. Leaving, dying, logging out, changing world or switching to creative/spectator resets the capper.
- Start by hand (`/koth start`) or on a schedule (`SAT 18:00 arena1`, `DAILY 20:00 arena2`) in your time zone, with chat announcements before the start.
- Bossbar with the capper's name and progress: white while the zone is empty, green while someone captures, red while contested.
- The zone is outlined on the ground with particles in the same colours, for players within 48 blocks.
- Rewards are console commands with `%player%`, so any economy or crates plugin works.
- Wins are counted per player; PlaceholderAPI placeholders for scoreboards and TAB plugins.
- Time is measured by the clock, not by ticks: a lagging server or `/tick` never changes how long a capture takes.
- After a restart nothing runs and no bossbar is left behind.

## Requirements
- Paper 26.3 (not tested on other versions or server software)
- Java 25
- Optional: [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) for the placeholders

## Installation
1. Stop the server.
2. Put `KOTH-0.1.0.jar` into the `plugins` folder.
3. Start the server. The config files are created in `plugins/KOTH/`.
4. Create an arena in game (below), then run `/koth start <arena>` or add it to the schedule.

## Creating an arena
1. `/koth create hill`
2. Stand on one corner block of the zone and type `/koth pos1 hill`.
3. Stand on the opposite corner and type `/koth pos2 hill`. Both corners must be in the same world.
4. `/koth info hill` shows the corners; `/koth start hill` starts an event.

The zone contains both corner blocks whole and the 2 blocks above the higher one.

## Commands and permissions
| Command | What it does | Permission | Default |
|---|---|---|---|
| `/koth` | Status of the running event | `koth.use` | everyone |
| `/koth next` | Next scheduled start | `koth.use` | everyone |
| `/koth create <arena>` | Creates an arena | `koth.admin` | operators |
| `/koth pos1 <arena>`, `/koth pos2 <arena>` | Sets a corner where you stand | `koth.admin` | operators |
| `/koth delete <arena>` | Deletes an arena (not the one in use) | `koth.admin` | operators |
| `/koth list`, `/koth info <arena>` | Lists arenas, shows one | `koth.admin` | operators |
| `/koth start <arena>`, `/koth stop` | Starts or stops an event | `koth.admin` | operators |
| `/koth reload` | Reloads the files; a running event is stopped | `koth.admin` | operators |

`koth.admin` alone is enough for `/koth`, so you can take `koth.use` from everyone to hide the command from players.

## Configuration
Every option has a comment in `config.yml` itself. The main ones:

| Option | What it does | Default |
|---|---|---|
| `capture-time` | Seconds a player must hold the zone alone to win | `180` |
| `max-duration` | Minutes before the event ends without a winner | `15` |
| `timezone` | Time zone of the schedule, e.g. `Europe/Prague`; empty = the server's | `Europe/Prague` |
| `schedule` | Lines `<DAY> <HH:mm> <arena>`, DAY = `MON`-`SUN` or `DAILY` | `[]` |
| `announce-before` | Minutes before a scheduled start when the chat announces it | `[10, 5, 1]` |
| `bossbar.enabled` | Show the bossbar | `true` |
| `bossbar.visible-to` | `all` online players, or only players in the arena's `world` | `all` |
| `zone-particles` | Outline the zone with particles during an event | `true` |
| `rewards` | Console commands run for the winner, `%player%` = their name | one diamond command |

All texts are in `messages.yml` in [MiniMessage](https://docs.advntr.dev/minimessage/format.html) format, including the prefix and the bossbar titles.

A wrong value falls back to its default, and a wrong schedule line is skipped; the console says which and why. A broken YAML file keeps the previous configuration. After editing, run `/koth reload` (not `/reload`).

**Schedule notes:** a start missed while the server was off is not made up. If an event is already running at a scheduled time, that start is skipped and logged. On daylight saving changes, a start in the skipped hour moves forward, and a start in the repeated hour runs once.

## Placeholders
Requires PlaceholderAPI. Without it the plugin works the same, just without placeholders.

| Placeholder | Value |
|---|---|
| `%koth_active%` | `true` while an event runs, else `false` |
| `%koth_arena%` | Arena of the running event, empty when idle |
| `%koth_capper%` | Name of the capturing player, empty when nobody captures |
| `%koth_progress%` | Capture progress 0-100 |
| `%koth_time_left%` | Capture time the capper still needs, e.g. `1:25`; empty when idle |
| `%koth_next_start%` | Time until the next scheduled start, e.g. `1:02:03`; empty when nothing is scheduled |
| `%koth_wins%` | The player's number of wins (also for offline players) |

## Data
- Arenas are saved in `plugins/KOTH/arenas.yml`.
- Wins are stored on each player (persistent data in the player file), so they move with the world and need no database.

## Known limits
- One event at a time, one game mode (capture).
- No vanish support: a vanished player in survival counts in the zone.
- Wins are saved with the player file. If the server crashes right after a win, before that file is saved, the win is not counted (the reward command still ran).
- Paper 26.3 only, no Folia.

## Planned
Own sidebar scoreboard, teams/factions, several events at once, WorldGuard regions, loot chest, a second game mode (score), Folia, a database, a GUI editor, vanish hooks.

## Support
Found a bug? [Open an issue](../../issues). Need a custom plugin? Contact me through my GitHub profile.

## Licence
MIT. See `LICENSE`.
