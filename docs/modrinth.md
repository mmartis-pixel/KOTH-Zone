# Modrinth page: KOTH

Copy the parts below into the Modrinth project form.

**Name:** KOTH (working name: check on Modrinth that it is free before publishing)
**Summary (max 256 chars):** King of the Hill events for Paper: hold the zone alone to win. Schedule in your time zone, bossbar, particle outline of the zone, command rewards and PlaceholderAPI placeholders. Small, clean config.
**Categories:** Minigame, Game Mechanics
**Environment:** Server only
**Loaders / versions:** Paper, 26.3
**Dependencies:** PlaceholderAPI (optional)

## Description (paste as the project body)

KOTH runs King of the Hill events on your server: a zone, a timer and one rule. The player who holds the zone alone for long enough wins.

**How an event plays**
- Step into the zone alone and the capture starts; the bossbar shows your name and progress.
- A second player in the zone makes it contested: the timer pauses until one of you leaves.
- Leave, die, log out or switch to creative and your time is gone; whoever stays alone starts from zero.
- The zone is outlined on the ground with particles: white when empty, green while someone captures, red when contested.

**Made for admins**
- Arenas are set in game with two corners, no WorldGuard needed.
- Start events by hand, or on a schedule like `SAT 18:00 arena1` or `DAILY 20:00 arena2` in your time zone, with chat announcements before the start.
- Rewards are console commands with `%player%`, so any economy or crates plugin works.
- Commented `config.yml`, every text in `messages.yml` with MiniMessage colours, `/koth reload` without a restart.
- A typo in the config only falls back to the default for that value; the console tells you what and why.

**Reliable**
- Time is measured by the clock, not by ticks: lag or `/tick` never changes how long a capture takes.
- After a restart nothing is left running and no bossbar stays on screen.
- Daylight saving changes and two events at the same time are handled.

**Placeholders** (with PlaceholderAPI): `%koth_active%`, `%koth_arena%`, `%koth_capper%`, `%koth_progress%`, `%koth_time_left%`, `%koth_next_start%`, `%koth_wins%`. Use them in your scoreboard or TAB plugin.

**Requirements:** Paper 26.3, Java 25. PlaceholderAPI is optional.

**Permissions:** `koth.use` (everyone: status and next start), `koth.admin` (operators: arenas, start, stop, reload).

**Not included (yet):** own sidebar scoreboard, teams, several events at once, WorldGuard regions, loot chest, a second game mode, Folia, vanish support.

Source code, issues and full documentation: see the GitHub link on this page.
