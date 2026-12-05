# Squishy Tsunamis (Fabric 1.20.1)

Four jelly-like fluids with a tiny **3D squishy model** floating inside every fluid block:

| Fluid | Squishy inside |
|---|---|
| `squishytsunami:pink_squishy_tsunami` | pink paw jellies |
| `squishytsunami:yellow_squishy_tsunami` | butter sticks |
| `squishytsunami:blue_squishy_tsunami` | blue Nee-Doh style cubes |
| `squishytsunami:rainbow_squishy_tsunami` | rainbow dumplings (color cycles) |

Each has: source fluid, `_flowing` fluid, fluid block and `_bucket` (Tools & Utilities tab).

## Requirements
Minecraft 1.20.1, Fabric Loader >= 0.15, Fabric API (0.92.2+1.20.1 or newer for 1.20.1), Java 17.

## Build
- GitHub: push the repo; `.github/workflows/build.yml` builds it and uploads the jar as an artifact.
- Local: Gradle 8.8 + JDK 17, then `gradle build` (jar in `build/libs/`, use the one without `-sources`).
- Dev client: `gradle runClient`.

## Differences from the Forge version
- Fluids are plain vanilla `FlowingFluid`s and are added to the `minecraft:water` fluid tag
  (`data/minecraft/tags/fluids/water.json`), so players swim, float, drown and boats work like in water.
  Side effects of that: buckets of it evaporate in the Nether like water.
- Forge `FluidType` viscosity (2500) and density (1200) have no Fabric equivalent, so movement inside
  the fluid is the same as water. Flow tuning (slope 3, decrease 2, tick rate 10) is kept in `SquishyFlowingFluid.java`.
- The jelly fog color/thickness and the per-color underwater overlay are done with two client mixins
  (`FogRendererMixin`, `ScreenEffectRendererMixin`). They use `require = 0`: if a mixin ever fails to apply
  the game still loads and only that cosmetic effect is lost.
- Models can no longer set `render_type` (Forge-only). All four fluid blocks use the translucent layer
  (set in `SquishyTsunamiClient`), which also works for the cutout-style yellow/rainbow textures.

## Summoning tsunamis (op level 2)
```
/squishytsunami summon <pink|yellow|blue|rainbow> [targets] [width] [height] [distance]
/squishytsunami wave   <pink|yellow|blue|rainbow> [width] [height] [distance]
/squishytsunami stop
```
- `summon`: **4 tsunamis are born 200 blocks away from the player, one from each direction (N/E/S/W), 50 blocks
  tall**, rush toward the player and stop 8 blocks past them. Defaults: 40 wide, 50 tall, 200 away (limits: width
  3-128, height 1-100, distance 20-400). Without `targets` it hits whoever runs the command; with `targets` use a
  selector, e.g. `/squishytsunami summon rainbow @a`.
- **Shape:** steep, slightly concave front face; the crest curls forward over the front (thin tongue, hollow
  underneath); long sloping back; ragged front edge and tapered sides. Each wave rises out of the ground when it
  spawns. Side profile: see `tsunami-side-profile.png` in the delivery.
- **Flood and drain:** when the waves reach their destination they stop and the area around the player stays
  flooded for ~2.5 s (`HOLD_TICKS`), then the water level **drops from the top down, fast, as if drained**
  (`DRAIN_ROWS_PER_TICK` = 2 layers per tick, about 2-3 s for a 50-block wave). Nothing is left behind.
- **Shelter:** a position is *covered* if a solid block is above it (up to the wave height + 2). Every ~0.5 s the
  mod computes the shelter of each covered player near a wave: all covered, passable cells connected to the
  player (flood fill, max 4000 cells, radius 24). **Waves never enter that region**, even through an open door or
  an open side; water already inside is removed the moment the player gets under cover. Sheltered players are
  not hurt and not pushed. Unsheltered players take **6 damage once per wave** (custom death message) and are
  swept along while the wave is moving.
- Walls stop the wave anyway: solid blocks and existing water are never destroyed or replaced; solid blocks cast
  a "shadow" at their height (a tall wave still rolls over low walls).
- Waves only exist where chunks are loaded: from 200 blocks away they appear as they enter the loaded area.
- `wave`: a single tsunami 2 blocks in front of you, rolling away in the direction you face (for tests/builds);
  it also stops at its distance, floods and drains.
- `stop`: stops every wave and removes its fluid.

### Performance (important)
The cost of a wave is proportional to the area of its silhouette (width x height) times its length of travel:
every block of that area is placed once at the front and removed once at the back. This version cuts it down:
- **Smaller silhouette:** default width 40 -> 28 and a lens-shaped outline (tall in the middle, low at the
  sides): about **44% fewer blocks moved** per trip and about half the blocks to drain (12,000 cells per wave).
- **Time budget instead of a block count:** all waves together may spend at most `WaveManager.TIME_BUDGET_MS`
  (12 ms) per tick changing blocks (cap `MAX_OPS_PER_TICK` = 6000). If the machine is too slow the waves slow
  down instead of lagging the server, so the speed adapts to the hardware.
- **Faster without more lag:** the step timer now runs while blocks are being built (before, build time and
  waiting time added up and the wave really moved at ~2.4 blocks/s). The wave jumps 2 blocks every 5 ticks
  (`SLICES_PER_STEP`, `TICKS_PER_STEP` in `TsunamiCommands.java`) = 8 blocks/s, and clients rebuild half as many
  chunk updates per second as when moving 1 block at a time.
- **Fewer models:** only ~1 in 32 wave cells carries a 3D squishy (`plain` state), the rest is plain jelly that
  is not even sent to the model renderer.
- Wave cells never spread or tick, and light never changes (cells let light through like air).

If it is still too heavy: lower the `width` argument (cost is proportional to it), lower `TIME_BUDGET_MS`, or
reduce the speed. If you want it faster and the server is strong: raise `TIME_BUDGET_MS` and the speed.
Other tuning constants: `TsunamiWave.java` (damage, push, shape, grow, hold and drain speed), `ShelterScan.java`
(shelter size limits). The wave is anchored to the Y of the player when it spawns (it can hover over deep
valleys) and lives in memory only (cleaned up on normal server stop).

## Test in game
`/setblock ~ ~ ~ squishytsunami:pink_squishy_tsunami`

## How the 3D squishies work
`SquishyLiquidBlock` renders as a block *model* in addition to the fluid surface (the same way waterlogged
blocks work). Each fluid block picks a random pose (offset, tilt, 90-degree yaw) from 6 baked models
(rainbow: 6 dumpling colors). Only source-like levels (0-2) and falling levels (8-15) show a squishy,
so thin flowing edges stay clean. Models are cuboids only (vanilla JSON model limit), so they are blocky.
They are static (no wobble). Chunk cost grows with the number of fluid blocks: if a huge tsunami
lags, reduce `VISIBLE_LEVELS` or the number of poses in `tools/generate_models.py`.

## Tweaking the look
Everything visual is generated by `tools/generate_textures.py` and `tools/generate_models.py`
(`pip install pillow numpy`). Edit colors, shapes (cuboids), poses, frame count/speed, then run
`python3 tools/generate_textures.py` from the project root. `python3 tools/preview_models.py out.png`
renders a rough isometric preview.
Flow speed is in `SquishyFlowingFluid.java`, fog thickness/colors in `FogRendererMixin.java` / `ModFluids.java`.
