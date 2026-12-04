# Modrinth page: KOTH Zone

Copy the parts below into the Modrinth project form.

**Name:** KOTH Zone (slug `koth-zone`, free on 2026-11-28)
**Summary (max 256 chars):** King of the Hill events for Paper: hold the zone alone to win. Schedule in your time zone, bossbar, particle outline of the zone, command rewards and PlaceholderAPI placeholders. Small, clean config.
**Categories:** Minigame, Game Mechanics
**Environment:** Server only
**Loaders / versions:** Paper, 26.3
**Dependencies:** PlaceholderAPI (optional)

## Description (paste as the project body)

![KOTH Zone demo](https://raw.githubusercontent.com/mmartis-pixel/KOTH-Zone/main/docs/demo.gif)

KOTH Zone runs King of the Hill events on your server. There's a zone, a timer and one rule: whoever holds the zone alone for long enough wins.

## How an event plays out

Step into the zone alone and the capture starts. The bossbar shows your name and how far you are. If a second player walks in, the zone is contested and the timer pauses until one of you leaves. Leave, die, log out or switch to creative and your progress is gone, and whoever is left alone starts again from zero.

The zone is drawn on the ground with particles, so players can see exactly where it is. It's white while empty, green while someone is capturing and red when it's contested.

## For admins

You set up an arena in game by marking two corners, no WorldGuard needed. Events can be started by hand or put on a schedule like `SAT 18:00 arena1` or `DAILY 20:00 arena2`, in your own time zone, with announcements in chat before they start. Rewards are console commands with `%player%`, so they work with any economy or crates plugin.

Every option in `config.yml` has a comment, every text is in `messages.yml` with MiniMessage colours, and `/koth reload` applies changes without a restart. If you make a typo in the config, only that one value falls back to its default and the console tells you what happened.

## Built to be reliable

Capture time is measured by the clock, not by server ticks, so lag or `/tick` never makes a capture shorter or longer. After a restart no event is left half-running and no bossbar gets stuck on screen. Daylight saving changes and two events scheduled for the same time are handled too.

## Placeholders

With PlaceholderAPI you get `%koth_active%`, `%koth_arena%`, `%koth_capper%`, `%koth_progress%`, `%koth_time_left%`, `%koth_next_start%` and `%koth_wins%` for your scoreboard or TAB plugin.

## Requirements

Paper 26.3 with Java 25. PlaceholderAPI is optional.

Permissions: `koth.use` lets everyone see the status and the next start, `koth.admin` lets operators manage arenas and start, stop or reload events.

## Not there yet

No own sidebar scoreboard, no teams, one event at a time, no WorldGuard regions, no loot chest, no second game mode, no Folia and no vanish support. If you'd like one of these, open an issue on GitHub and let me know.
