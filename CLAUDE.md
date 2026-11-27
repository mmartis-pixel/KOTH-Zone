# KOTH (repo koth): pravidla pro každou session

## Stack
- Paper 26.3, Java 25, Gradle 9.9.1, MockBukkit 4.120.0, JUnit 5, PlaceholderAPI 2.12.3 (softdepend).
- Hlavní třída pluginu (`KothPlugin`) nesmí být `final` (MockBukkit ji dědí).
- Herní logika (`CaptureGame`, `Schedule`, `Arena`) je čistá Java bez serveru, čas přes `java.time.Clock`.

## Postup
- Pracuj podle `SPEC.md`. Dělej vždy jen modul, který zadám, nic mimo jeho scope.
- Nejdřív testy logiky (JUnit/MockBukkit), pak implementace.
- Paper API ověřuj v javadocu (https://jd.papermc.io), nehádej z paměti.
  Ověřená a neověřená fakta:
  `C:\Users\mmart\OneDrive\Plocha\ultimate ai brain\03 Projects\Minecraft Commissions\Build-out\00 Pre-build context & examples\Research - Paper 26.3 API.md`
- Co MockBukkit neumí nasimulovat, netestuj oklikou. Dej to do herního checklistu.
  MockBukkit 4.120.0: `OfflinePlayerMock#getPersistentDataContainer` a `Server#sendMessage` (audiences)
  hází UnimplementedOperationException; `MockBukkit.mock()` nemá žádný svět (`addSimpleWorld` v testu).
- Po buildu kontroluj i `skipped` testy (UnimplementedOperationException se hlásí jako skipped, ne failed).

## Stroj
- Pomalý stroj (Celeron, 7,8 GB RAM, build ~5 min): `./gradlew build` spusť jen jednou, na konci úkolu.
- Gradle spouštěj přes PowerShell (Bash hook ho přesměrovává).

## Komunikace
- Odpovídej česky.
- Paper-specifické věci vysvětluj krátce, Javu ne.
- Na konci úkolu: shrnutí změn a checklist, co mám otestovat ve hře.
- Necommituj, dokud nepotvrdím test ve hře.
