---
type: spec
date: 2026-11-16
updated: 2026-11-16
project: Minecraft Commissions
plugin: b) KOTH event
status: návrh po review, nestavět před vydáním a)
---

# Spec b) KOTH event plugin

Pracovní název: `koth` (finální název ověřit na Modrinthu, ať není obsazený).
Cíl: do 2027-01-31 vydat na GitHub + Modrinth. Odhad: **24–28 h**. Od vydání a) (15. 12.) je to 6,5 týdne včetně Vánoc, při 5 h týdně to vychází těsně.

## Proč tenhle plugin
Portfolio nemá porazit MimiKoth (ten má roky funkcí, víc módů, databázi, Folia). Má klientovi za 30 sekund ukázat, že umím to, co se v zakázkách objednává pořád dokola:
- plánované eventy a časovače
- herní stav pro víc hráčů najednou (kdo je v zóně, kdo vede)
- bossbar
- PlaceholderAPI expanzi
- odměny přes příkazy

Proto: malý scope, čistý config, žádné chyby při restartu. Kód z modulů 3, 5, 6 a 7 se dá znovu použít skoro v každé event zakázce.

## Scope V1

**Arény**
- Kvádr ze dvou bodů. `/koth create <jméno>`, pak `/koth pos1 <jméno>` a `/koth pos2 <jméno>` na pozici hráče.
- Oba body musí být ve stejném světě. Aréna bez obou bodů nejde spustit.
- Zóna zahrnuje oba rohové bloky celé a sahá **2 bloky nad horní roh**, aby z ní hráč nevypadl skokem.
- Uloženo v `arenas.yml` (svět podle jména). Bez WorldGuardu.

**Hra (jeden mód: capture)**
- V zóně stojí právě jeden hráč → je „capper“ a běží mu čas. Po `capture-time` sekundách (default 180) vyhrává.
- V zóně je víc hráčů → „contested“, čas capperovi stojí (neresetuje se).
- Capper opustí zónu (odejde, umře, odpojí se, změní svět, přepne do spectatoru) → jeho čas se vynuluje. Kdo zůstal v zóně sám, začíná od nuly.
- Contested skončí a v zóně zůstal původní capper → pokračuje s časem, který měl.
- Contested od začátku (dva vejdou naráz do prázdné zóny) → capper není, čas neběží nikomu.
- `max-duration` (default 15 min): po vypršení event končí bez vítěze.
- Počítají se jen živí hráči v survival/adventure. Vanish neřešit (V2).
- Naráz běží jen jeden event.
- **Čas se měří hodinami (`Clock`), ne počtem ticků.** Rychlost ticků jde na serveru měnit (`/tick`).

**Start**
- Ručně: `/koth start <aréna>`, `/koth stop`.
- Rozvrh v configu, jeden řádek = `<DEN|DAILY> <HH:mm> <aréna>`, den je `MON`–`SUN`. Příklad: `schedule: ["SAT 18:00 arena1", "DAILY 20:00 arena2"]`. Časová zóna v configu (`timezone: Europe/Prague`).
- Oznámení předem: 10, 5 a 1 min (seznam v configu).
- Start zmeškaný kvůli vypnutému serveru se nedohání.

**Zobrazení**
- Bossbar (default zapnutý): jméno cappera + průběh, stav contested jinou barvou. Vidí všichni online, nebo jen hráči ve světě arény (config). Hráč, který se připojí během eventu, bossbar dostane taky.
- Zprávy do chatu: start, nový capper, contested, výhra, konec bez vítěze.

**Odměny**
- Seznam konzolových příkazů s `%player%`, např. `eco give %player% 500`, `crate key give %player% koth 1`. Funguje to s jakoukoli ekonomikou a crates pluginem, bez dalších závislostí.

**PlaceholderAPI** (soft-depend, plugin funguje i bez něj)
- `%koth_active%`, `%koth_arena%`, `%koth_capper%`, `%koth_progress%`, `%koth_time_left%`, `%koth_next_start%`, `%koth_wins%`
- Výhry hráče v PDC (persistent data container) na hráči. Jdou číst i pro offline hráče. Žebříček ne (to pokrývá plugin c).
- Scoreboard a TAB pluginy si stav eventu vezmou přes tyhle placeholdery.

**Příkazy a permissions**
| Příkaz | Permission |
|---|---|
| `/koth` (stav), `/koth next` | `koth.use` (default true) |
| `/koth create/delete/pos1/pos2/list/info` | `koth.admin` |
| `/koth start/stop/reload` | `koth.admin` |

**Config**
- `config.yml`: capture-time, max-duration, timezone, schedule, announce-before, bossbar, rewards. Každý klíč s komentářem.
- `messages.yml`: všechny texty v MiniMessage, včetně prefixu. Nic natvrdo v kódu.

## Mimo scope (napsat i do README jako „planned“)
Vlastní sidebar scoreboard, týmy/frakce, víc eventů naráz, WorldGuard regiony, loot bedna, druhý herní mód (score), Folia, databáze, GUI editor, vanish hooky.

## Hrany, které musí být otestované
1. Capper se odpojí / umře / teleportuje pryč / změní svět během capture.
2. Dva hráči vstoupí do zóny naráz; contested skončí odchodem cappera, nebo odchodem druhého hráče.
3. Capper vyhraje ve stejném okamžiku, kdy vyprší `max-duration` (výhra má přednost).
4. `/koth stop` a `/koth reload` během běžícího eventu (reload event ukončí a oznámí to).
5. Restart serveru během eventu: event se po startu neobnovuje, bossbar nesmí zůstat viset.
6. Rozvrh: dva eventy ve stejný čas (druhý se přeskočí a zaloguje), přechod letní/zimní čas (start v neexistující hodině se posune, v opakované hodině proběhne jen jednou), špatně napsaný řádek nebo neplatná časová zóna (warning, ne crash).
7. Aréna ve světě, který není načtený; aréna jen s jedním bodem; body v různých světech; smazání arény s běžícím eventem.
8. Hráč v zóně přepne gamemode na spectator/creative.
9. Chybí PlaceholderAPI → plugin naběhne bez expanze, bez stack trace. Placeholder bez hráče (`null`) vrátí prázdný text.
10. Odměnový příkaz selže, neexistuje, nebo je seznam prázdný.
11. Hráč se připojí během eventu (dostane bossbar) a odpojí se (nic po něm nezůstane).
12. Hráč skáče v zóně vysoké 1 blok (nevypadne z ní).

## Technická rozhodnutí
(Ověření tvrzení: [[Research - Paper 26.3 API]].)
- Paper 26.3, Java 25, šablona zkopírovaná z `C:\MinecraftPlugins\guishop`.
- `plugin.yml` (klasický plugin, ne `paper-plugin.yml`, ten je pořád experimentální).
- Příkazy přes Brigadier: registrace v `onEnable` handlerem na `LifecycleEvents.COMMANDS`. Podle Paper docs to v některých situacích vypíná Bukkit `/reload`, proto vždy vlastní `/koth reload`.
- Kontrola zóny periodickým taskem každých 10 ticků, ne přes `PlayerMoveEvent`. Task jen sbírá, kdo je v zóně. Uplynulý čas bere z hodin.
- Herní logika (`CaptureGame`) je čistá Java bez Bukkit tříd: vstup = množina UUID v zóně + čas, výstup = události (CAPPER_CHANGED, CONTESTED, WON, TIMEOUT). Díky tomu jde celá otestovat bez serveru.
- Čas přes `java.time.Clock` předaný konstruktorem (v testech falešné hodiny).
- Rozvrh: task jednou za sekundu porovná aktuální čas v nastavené zóně s dalším plánovaným startem (`ZonedDateTime`). Paper na to žádný pomocník nemá.
- Plánování přes jedno malé vlastní rozhraní nad Bukkit schedulerem. Folia plánovače existují i na Paperu, ale Folia je mimo scope.
- PAPI expanze čte jen z hotového snímku stavu (neměnný objekt, prohazuje se z hlavního vlákna). Nesahá na Bukkit API, protože placeholder může přijít z jiného vlákna.
- Výhry: PDC na hráči, čtení pro offline hráče přes `OfflinePlayer#getPersistentDataContainer()`.
- Odměnové příkazy jen z hlavního vlákna, výjimka z příkazu se zaloguje a pokračuje se dalším.
- Žádné NMS, jen API.

## Paper věci, které se tu naučím
- Adventure `BossBar` + `player.showBossBar()/hideBossBar()`
- Bukkit scheduler (`runTaskTimer`) a jeho životní cyklus při disable
- Eventy: `PlayerJoinEvent`, `PlayerQuitEvent`, `PlayerDeathEvent`, `PlayerChangedWorldEvent`, `PlayerTeleportEvent`, `PlayerGameModeChangeEvent`
- PDC na hráči (`NamespacedKey`, `PersistentDataType`)
- PlaceholderAPI `PlaceholderExpansion` (registrace jen když je PAPI na serveru)
- `BoundingBox` a práce se světy

## Moduly a prompty pro Claude Code

**Příprava (ručně):** zkopírovat `guishop` → `C:\MinecraftPlugins\koth`, přejmenovat balíček, zkopírovat tenhle soubor do repa jako `SPEC.md`.

**Společná hlavička (vložit před každý prompt):**
```
Přečti SPEC.md. Udělej jen modul uvedený níže, nic mimo jeho scope.
Postup: nejdřív testy logiky (JUnit/MockBukkit), pak implementace.
Paper 26.3 API ověřuj v javadocu (jd.papermc.io), nehádej z paměti.
Co MockBukkit neumí nasimulovat, netestuj oklikou: dej to do herního checklistu.
Build na mém stroji trvá asi 5 minut. Spusť ./gradlew build jednou na konci, ne po každé změně.
Paper-specifické věci mi krátce vysvětli, Javu ne.
Na konci: shrnutí změn a checklist, co mám otestovat ve hře.
Necommituj, dokud nepotvrdím test ve hře.
```

| # | Modul | Hodiny | Model / effort | Prompt (za hlavičku) |
|---|---|---|---|---|
| 1 | Kostra, config, messages, reload | 2 | Sonnet, medium | `Modul 1: načítání config.yml a messages.yml (MiniMessage), /koth reload přes Brigadier, permissions v plugin.yml. Převezmi řešení z guishop, kde to jde. Žádná herní logika.` |
| 2 | Arény | 3 | Sonnet, medium | `Modul 2: model arény (kvádr, svět), ukládání do arenas.yml, příkazy create/delete/pos1/pos2/list/info. Zóna zahrnuje oba rohové bloky a 2 bloky nad horním rohem. Testy: obsahuje bod (rohy, hrana, nad zónou), uložení a načtení, hrana 7 kromě běžícího eventu.` |
| 3 | Herní logika | 4 | **Opus, high** | `Modul 3: třída CaptureGame bez Bukkit tříd podle sekce Hra a Technická rozhodnutí. Vstup: množina UUID v zóně a Clock. Výstup: události. Pokryj testy hrany 1, 2, 3 a 8 ze SPEC.md včetně všech variant konce contested.` |
| 4 | Napojení na server | 4 | Sonnet, high | `Modul 4: task každých 10 ticků, který sbírá hráče v zóně (živí, survival/adventure) a krmí CaptureGame. /koth start a stop. Hrany 4, 5, 7 a 12.` |
| 5 | Zobrazení | 3 | Sonnet, medium | `Modul 5: bossbar podle událostí z CaptureGame, zprávy do chatu. Hráč připojený během eventu bossbar dostane. Po konci eventu, při odpojení a při disable nesmí nic zůstat viset. Hrana 11.` |
| 6 | Rozvrh | 4 | Sonnet, high | `Modul 6: parser řádků rozvrhu, výpočet dalšího startu v nastavené časové zóně (čistá logika, Clock), oznámení předem, /koth next. Testy včetně všech částí hrany 6.` |
| 7 | Odměny, výhry, PAPI | 3 | Sonnet, medium | `Modul 7: odměnové příkazy s %player%, počet výher v PDC, PlaceholderExpansion se všemi placeholdery ze SPEC.md čtoucí jen ze snímku stavu, registrace jen když je PAPI přítomné. Nejdřív ověř ve wiki PlaceholderAPI aktuální vzor expanze a Maven souřadnice. Hrany 9 a 10.` |
| 8 | Review a vydání | 3 | **Opus, high** | `Modul 8: nic neopravuj. Projdi celý kód proti SPEC.md, vypiš nálezy podle závažnosti (soubor, řádek, návrh opravy). Po mém schválení oprav, pak napiš README (instalace, příkazy, permissions, config, placeholdery) a text Modrinth stránky.` |

## Hotovo, když
- [ ] Všech 12 hran projde ručním testem na lokálním serveru (2 účty, viz riziko níže)
- [ ] `./gradlew build` zelený, logika pokrytá testy
- [ ] README + komentovaný config + GIF z eventu
- [ ] Vydáno na GitHubu a Modrinthu

## Změny po review
Oponentní průchod + ověření faktů, 2026-11-16. Původní verze je v `~ARCHIVE~/2026-11-16 pred velkou revizi/`.
- **Vyškrtnuto:** vlastní sidebar scoreboard. Byl defaultně vypnutý, koliduje s TAB a podobnými pluginy a stál by 2–3 h. Stav eventu si scoreboard pluginy berou přes placeholdery.
- **Opraven rozpor v pravidlech hry:** nebylo jasné, co se stane po skončení contested. Doplněny tři případy (capper zůstal, capper odešel, contested od začátku).
- **Doplněno:** čas se měří hodinami, ne ticky (server umí měnit rychlost ticků). Zóna sahá 2 bloky nad horní roh (skákání). Body arény musí být ve stejném světě. Zmeškaný start se nedohání. Přesná gramatika řádku rozvrhu a chování při změně času.
- **Nové hrany:** 11 (připojení a odpojení během eventu), 12 (skok v nízké zóně), rozšířené 2, 6, 7, 9.
- **Opraveno podle researche:** formulace o `/reload` (docs říkají „v některých situacích“). Výhry jdou číst i offline přes PDC pohled. PAPI expanze nesmí sahat na Bukkit API (může běžet mimo hlavní vlákno, ⚠️ neověřeno, proto bezpečná varianta).
- **Odhad:** 20–25 h → 24–28 h (pomalý build, 8 modulů, parser rozvrhu). Do tabulky přidány hodiny po modulech. Modul 6 zvednut na high (letní čas).
- **Riziko, které zůstává:** hrany 2 a 11 potřebují dva hráče. Druhý klient na stroji se 7,8 GB RAM nejspíš nepoběží.
