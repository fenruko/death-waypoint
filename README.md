# Death Waypoint

A client-side Fabric mod for **Minecraft 26.3** that remembers exactly where
you died — and then keeps telling you how far away you are from getting your
stuff back.

- **Automatic death tracking** — every death is recorded with coordinates,
  dimension, cause and timestamp (per world/server, stored on your PC).
- **`/deathwaypoint`** — a rich command tree with an organized, paginated
  list of all your deaths and waypoints, live distances, direction arrows,
  compass bearings, ages and clickable rows.
- **Live HUD tracker** — a styled panel showing your current target:
  distance (turns green when close), direction arrow, coordinates,
  dimension and death cause. Anchor it anywhere, recolor everything.
- **Extremely customizable button settings screen** — toggles, steppers,
  cyclers and color palettes for literally every option, also available
  through **Mod Menu**. No text fields, no JSON editing required.
- **Manual waypoints** — `/deathwaypoint add` your base, portals, farms…
- **Smart de-duplication** — dying repeatedly at the same spot (lava, void,
  a stubborn creeper) replaces the point instead of spamming your history.

## Installation

You need:

1. **Minecraft 26.3** with [Fabric Loader](https://fabricmc.net/use/) ≥ 0.19.3
   (install the Fabric profile for 26.3).
2. [**Fabric API**](https://modrinth.com/mod/fabric-api) for 26.3
   (0.170.0+26.3 or newer).
3. **Death Waypoint** — put `deathwaypoint-1.0.0.jar` in your `mods` folder.
4. *(Optional)* [**Mod Menu**](https://modrinth.com/mod/modmenu) 21.x for
   26.3 — Death Waypoint works without it, but with it you get a gear button
   that opens the settings screen right from the mod list.

The mod is **client-side only**: install it on your own game, not on the
server. It works in singleplayer and on multiplayer servers.

## Usage

| Command | What it does |
| --- | --- |
| `/deathwaypoint` | Full report on your tracked death: distance, direction, coordinates — plus your 3 nearest points |
| `/deathwaypoint list [page]` | Organized list of everything (coords, dimension, distance, age). Click a row to pin it |
| `/deathwaypoint list nearest\|newest\|oldest` | The list in a different order |
| `/deathwaypoint nearest [rank]` | Details of the n-th nearest point |
| `/deathwaypoint target <id>` | Pin point `#id` to the HUD |
| `/deathwaypoint target clear` | HUD goes back to tracking your latest death |
| `/deathwaypoint add <x> <y> <z> [label]` | Save a manual waypoint at those coordinates |
| `/deathwaypoint rename <id> <label\|clear>` | Rename a point (or clear its label) |
| `/deathwaypoint remove <id>` | Delete one point |
| `/deathwaypoint clear confirm` | Delete every point in this world |
| `/deathwaypoint hud on\|off` | Toggle the on-screen tracker |
| `/deathwaypoint config` | Open the settings screen |
| `/deathwaypoint pos` | Plain `X/Y/Z` lines, easy to copy into chat or a search |
| `/deathwaypoint reload` | Reload config + points from disk |
| `/deathwaypoint help` | In-game help |

Aliases: `/dw`, `/deathpos`, `/lastdeath`.

Points are addressed by the `#n` shown in `/deathwaypoint list` (newest
first numbering, stable regardless of how the list is sorted).

**Keybinds** (rebindable in Controls → Death Waypoint):

- `O` — open the settings screen
- `H` — toggle the HUD tracker

## Settings screen

Open it via Mod Menu, `/deathwaypoint config`, or the `O` key. Four pages,
every control is a real button (click to flip/cycle/step, **Shift+click**
to step backwards or by larger amounts):

- **General** — master switch, death chat notices, de-duplication
  (radius/window), history cap, list order, HUD target mode, distance
  format (m / km / auto) and the Nether↔Overworld distance hint.
- **HUD** — anchor (9 positions), X/Y offsets, scale, background panel +
  opacity + padding, and which lines to show (arrow, coords, dimension,
  cause).
- **Colors** — accent, text, panel, secondary and close-range highlight
  colors from a 18-color named palette, with swatches and a live preview.
- **Data** — erase-all / reset-settings (with click-again confirmation),
  reload from disk, and storage diagnostics.

Settings save immediately to `config/deathwaypoint/config.json`. Deaths are
stored per world/server in `config/deathwaypoint/worlds/*.json`, so your
deaths on one server never pollute another.

### Good to know

- Cross-dimension targets show both the raw distance and an Overworld-scale
  equivalent (Nether distances ×8), since a Nether coordinate is worth 8
  Overworld blocks.
- De-duplication: a new death within the configured radius **and** time
  window of your latest death updates that point instead of adding a new
  one. Manual waypoints are never de-duped.
- Corrupt or hand-edited config/death files degrade gracefully to defaults
  — the game will never fail to start because of this mod's files.

## Building from source

Requires a JDK 25 (Minecraft 26.3 is unobfuscated and uses Mojang's names;
the project uses Loom's non-remapping plugin accordingly).

```bash
./gradlew modTest   # pure-logic tests: unit + fuzz + simulated journeys
./gradlew build     # produces build/libs/deathwaypoint-1.0.0.jar
```

The GitHub Actions workflow (`.github/workflows/build.yml`) builds the jar,
validates its contents, and boots a real dedicated server with the mod
loaded as a smoke test. The compiled jar is attached to each workflow run
as the `death-waypoint-26.3` artifact.

## License

MIT — see [LICENSE](LICENSE).
