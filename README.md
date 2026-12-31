# Spawner Hunter (Fabric, Minecraft 26.3, Baritone 1.20.0)

Walks to the mob spawners you choose and mines them, locally or long range.

## Build

**On GitHub (no local setup):** put this folder in a repository (keep the hidden `.github` folder), open the
Actions tab, run `build`, and download the `spawner-hunter` artifact.

**Locally:** install JDK 25 and Gradle 9.8.1, then run `gradle build`. The jar is in `build/libs/`
(use the one without `-sources`).

## Install

Put these in your `mods` folder, with Fabric Loader 0.19.5 or newer:

- the Spawner Hunter jar
- Fabric API for 26.3
- `baritone-api-fabric-1.20.0.jar` from https://github.com/cabaletta/baritone/releases/tag/v1.20.0
  (**not** the `standalone` jar, which hides the API this mod uses)

## Use

| Command | Effect |
|---|---|
| `#mine zombie spawner` | Search, walk to and mine zombie spawners |
| `#mine skeleton zombie spawner` | Same, for several mobs |
| `#stop` | Stop the mod and Baritone |
| `/spawnerhunter overlay` | Turn the drawn overlay on or off (saved) |
| `/spawnerhunter status` | Show progress |

Any `#mine` that does not end in `spawner` behaves as normal Baritone. The search limit is `globalRange` in the
config (2000 blocks). Baritone's `#pause` does not pause a hunt; use `#stop`.

Bring a pickaxe and a sword; an axe, a shovel, food and XP bottles are optional. Keep a free hotbar slot.

## Search

Baritone has no separate "global goal" API. The hunt uses its `GoalXZ` long-range pathing and its saved world
cache, which records where spawners are in chunks you have **already visited** with Baritone installed.

- The cache does not store the mob type, so the mod walks there, checks, and skips the wrong kind (yellow boxes).
- It does not explore new terrain to search for spawners.
- You may end up far from base; when targets run out it walks back to the start. Bring plenty of food.
- Keep Baritone's `chunkCaching` setting on (the default).

## Overlay

Drawn from Baritone's render event and visible through walls.

| Colour | Meaning |
|---|---|
| Green | Current target |
| Red | Other matching spawners |
| Yellow | Cached spawner, type not yet checked |
| Cyan | Current path (Baritone's own path line is hidden while this is on) |
| Blue | Blocks dug |
| Magenta | Spawners mined |

Targets more than 160 blocks away are drawn closer, as a direction marker.

## Behaviour

- **Targets:** only the chosen spawner types. Baritone is told never to break any spawner while path-finding,
  so others are left alone.
- **Staying put:** only spawners within `globalRange` of the start are targeted. If a route strays more than 128 blocks
  outside it, that target is skipped. When none are left, you walk back to the start and the mod stops.
- **Tools:** fastest pickaxe, axe or shovel for the block being dug; sword for cobwebs and hostiles.
  A tool with 10 uses left is put away instead of broken.
- **Combat:** attacks hostiles in reach and steps toward visible ones within 6 blocks. Endermen, piglins and
  zombified piglins are left alone unless the game marks them as aggressive.
- **Food:** eats at 14 hunger or lower, or when hurt and below 18. Skips risky foods.
- **Repair:** XP bottles **only repair items with Mending**. Below 25% durability the mod throws bottles at your
  feet and holds the tool until it reaches 90%. Worn Mending armour may soak up some of the XP.
- **Low health:** at 4 hearts or fewer it stops mining and only eats and defends itself.

Settings are in `config/spawnerhunter.json` (edit with the game closed).

## Limits

- It sees spawners in loaded chunks and Baritone's cache. It does not explore.
- Trial spawners are not targeted.
- It does not flee, dodge arrows or back away from creepers. It can die. Test in a throwaway world first.
- Mined spawners are destroyed; vanilla does not let you collect them.
- Many servers ban automation like this. Check the rules before using it anywhere but your own world.

## How it was checked

The source compiles with Java 25 against the official Baritone 1.20.0 API jar, using stand-in declarations for
Minecraft and Fabric (the overlay relies on Fabric API's access wideners). Minecraft names were compared with the Baritone 1.20.0 jars and 26.3 open-source code.
It has **not** been built with Gradle against the real game, or run in game.
