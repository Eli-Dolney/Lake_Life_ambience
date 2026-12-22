# Northwoods Ambience 0.6.0 — Answering Calls

A client-only northern Minnesota lake-life soundscape for Minecraft **1.21.1 /
NeoForge 21.1.235+**, with **Dynamic Surroundings 0.4.5+** and **Architectury API
13.0.8+**. The development runtime is verified with Dynamic Surroundings 0.4.5.
See [CHANGELOG.md](CHANGELOG.md) for what changed.

## Install or upgrade

Close Minecraft, remove the old Northwoods JAR, and put
`northwoodsambience-0.6.0.jar` in your instance's `mods` folder alongside the
NeoForge builds of Dynamic Surroundings and Architectury. Servers do not need
Northwoods. No world migration is needed. Until 0.6.0 is published, build the JAR
as described below; published versions are on the
[releases page](https://github.com/Eli-Dolney/Lake_Life_ambience/releases). The optional
[Northwoods Sound Lab world](https://github.com/Eli-Dolney/Lake_Life_ambience/releases/download/v0.5.0/Northwoods-Sound-Lab-0.5.0.zip)
from 0.5.0 still works.

Existing config values are kept, and new keys are added on startup.
Dynamic Surroundings supplies the forest/meadow/bog recordings, remaining forest
wildlife (woodpeckers, doves, crows, coyotes, wolves), thunder, flowing-water
effects, and acoustics. Northwoods decides when the three daytime beds play.

Vanilla fish swimming and flop sounds play at 30% of their usual volume, so groups
of fish do not dominate the lake.

## Cabin, porch, and firelight (0.5.0)

- Roof and wall geometry recognizes plank, log, mixed-material, and village-style
  houses. Closed doors and glass block openings; open doors and unglazed windows
  within six blocks bring the outdoors closer, including through a covered porch.
  Mineshafts and strongholds deep below ground count as caves, not cabins.
  Shelter is resampled twice per second and its volume blends over about two seconds.
- Wildlife calls keep their world positions and update volume during playback as
  you walk away or enter a cabin. Forest/meadow/bog recordings still come from
  Dynamic Surroundings; Northwoods now schedules those three beds so they share
  the cabin fade without duplicate layers. Their dependency sound identifiers and
  Dynamic Surroundings sound-volume scaling remain in use.
- Rain comes from the detected roof surface only when precipitation reaches it.
  Trees, covered roofs, and freezing conditions do not trigger roof rain. Under an
  attic or upper floor (up to eight blocks of air) the rain is still there, but fainter.
- Nearby lit campfires, fire blocks, and fueled furnaces, smokers and blast furnaces
  use a soft recorded fire.
  Adjacent sources form groups with at most two active layers within 16 blocks.
  Matching vanilla crackles are suppressed only while their replacement is active.
  Fire uses Minecraft's **Blocks** slider; it is not an outdoor ambience layer.
  Discovery takes about two seconds; extinguished sources fade promptly. Disabling
  fire replacement restores the ordinary Minecraft fire sounds.
- Wooden buildings have occasional quiet creaks, normally every 120–240 eligible
  seconds. Wind/rain changes can shorten the next interval slightly. Creaks share
  wildlife spacing and never select the same bundled clip twice consecutively.

The optional **Northwoods Sound Lab** is a separate superflat world with eight
actual biome areas, houses, lakes, a ridge, and weather/time controls. See
[SOUND_LAB.md](SOUND_LAB.md) for installation and a short listening route. It is
not installed into or generated inside your existing worlds.

## The lake-life mix

- Temperate ocean shores sound like large freshwater lake shores by default.
  Broad inland water can host loons even when its biome is named river. Small
  ponds, narrow rivers, tropical oceans, frozen water and open ocean far from
  shore do not receive loon calls.
- Loons start after **10–25 eligible seconds**, then wait **45–90 seconds by day**
  or **25–60 seconds around dawn/dusk/night** at frequency 1. Calls stop being
  scheduled during rain/freezing conditions. Ducking underwater or crossing a biome
  corner pauses the countdown; ten seconds away from the habitat starts it over.
- Sometimes a **second loon answers** from another part of the lake 6–10 seconds
  later: about 40% of calls from dusk to dawn, 10% by day.
- **Barred and great horned owls** call at night from woods and bogs, every 70–160
  seconds, with a more distant owl answering a little under half the time. They are
  now muffled by cabins and have their own controls.
- Gentle lake lapping has two recordings, fades out at **32 blocks**, and is
  quieter at ponds. Narrow rivers retain Dynamic Surroundings' actual flowing-water
  effects instead of a constant biome water bed. In a **boat**, soft water laps against
  the hull, a little fuller as you move, even far from shore. Calm water is not boosted;
  rain or exposed wind increases its level modestly.
- Breeze follows local terrain exposure and grass/shore habitat; forest wind uses
  a foliage recording. Ridges get stronger wind; a high Y coordinate alone does
  not trigger it. Cabins mute Northwoods wind, and open shelters reduce it.
- Daytime gulls call at large lake shores; actual bald eagle chirps come from
  large-water habitat and red-tailed hawk calls from exposed grassland/mountains.
  Default intervals are 60–120 seconds for gulls and 90–180 for raptors.
- Crickets need woodland or nearby grass/ferns/flowers, warm weather, and dusk/night.
  A short directional mosquito flyby occurs every 150–300 eligible seconds around
  vegetation or shorelines. Roofs, freezing, heavier rain, and exposed wind suppress it.
- Northwoods birds, frogs and creaks share a **20-second minimum foreground gap**; an
  answering loon or owl is part of the call it replies to. Mosquitoes are brief and
  independent. Lapping and crickets reselect a variant with fades every two minutes.

The old rough surf, altitude-only wind rule, constant river bed, and duplicate
Northwoods cricket/raptor/gull biome layers are removed. Dynamic Surroundings'
virtual cloud wind is suppressed so it cannot double ridge wind. Daytime biome
beds are kept at lower levels. Vanilla rain remains; Northwoods' extra storm layer
requires both local rain and thunder, and roof rain requires exposed built cover.

## Controls

Open the settings in game: **Mods > Northwoods Ambience > Config**, the command
`/northwoods settings`, or the **Open Settings** key (unbound by default, under
Options > Controls > Key Binds > Northwoods Ambience). Changes apply at once, and
**Listen** plays a sample at the volume you have chosen. The same values are in
`config/northwoodsambience-client.toml`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `general.masterVolume` | 1.0 | All Northwoods-managed sounds |
| `general.cabinMuffle` | 0.65 | Maximum enclosure attenuation; openings and porches reduce it |
| `general.callAnswers` | true | A second loon or owl sometimes replies |
| `lake.treatTemperateOceanShoresAsLakes` | true | Freshwater lake life at temperate ocean shores |
| `loon.volume` / `loon.frequency` | 0.65 / 1.0 | Loon level and frequency |
| `frog.volume` / `frog.frequency` | 0.30 / 1.0 | Frog level and frequency |
| `owls.volume` / `owls.frequency` | 0.50 / 1.0 | Barred and great horned owls |
| `waves.volume` / `waves.boatWater` | 0.35 / true | Lapping volume; water around boats |
| `dayBeds.volume` | 1.0 | Daytime forest, meadow and bog background |
| `storm.volume` / `storm.roofVolume` | 0.40 / 0.40 | Outdoor storm and roof rain levels |
| `wind.volume` | 0.50 | Breeze, foliage and ridge wind |
| `gulls.volume` / `gulls.frequency` | 0.50 / 1.0 | Gulls |
| `raptors.volume` / `raptors.frequency` | 0.55 / 1.0 | Eagle and hawk calls |
| `mosquito.volume` / `mosquito.frequency` | 0.18 / 1.0 | Brief flybys |
| `crickets.volume` | 0.30 | Woodland/grass-cover crickets |
| `fire.enabled` / `fire.volume` | true / 0.28 | Real fire replacement, also uses Minecraft Blocks volume |
| `cabin.creaksEnabled` / `cabin.creaksVolume` / `cabin.creaksFrequency` | true / 0.12 / 1.0 | Rare wooden-building sounds |

Each sound category also has `enabled`; creaks use `cabin.creaksEnabled`. `storm.enabled` controls both rain layers.
Call frequency 0 disables scheduling; 0.5 approximately doubles waits; maximum 3.
Minimum waits and the shared foreground gap prevent a dense overlapping chorus.
Minecraft's Ambient/Environment slider applies to ambience and creaks; the Blocks slider applies to fire. Dynamic Surroundings' own
controls still govern its remaining beds and birds; its acoustics can further
attenuate Northwoods sounds.

## Diagnostics and limitations

| Command | What it does |
| --- | --- |
| `/northwoods` or `/northwoods status` | Where you are, what is playing, what calls next, and why the rest is quiet |
| `/northwoods debug` | The raw values behind it, for tuning and bug reports |
| `/northwoods play <sound>` | Plays one recording, anywhere, outside the world mix |
| `/northwoods stop` | Stops that recording |
| `/northwoods settings` | Opens the settings screen |

A ready call can wait for the shared foreground gap.

Water sampling refreshes every 40 ticks or eight blocks of movement and reads only
loaded chunks. Connected water at matching surface heights is used for shape
classification. The temperate ocean setting excludes warm/lukewarm oceans and
requires shore within 48 blocks; gulls require lake shore within 40 blocks.
Biome/shape rules are bounded heuristics and do not model water salinity.

Shelters use a bounded 16-block roof search, 32 horizontal wall rays up to 12
blocks, and a six-block door/window search. Log roofs require supporting building
geometry. This is a local heuristic, not a full room solver: unusually large,
underground, or heavily modded buildings may need additional tuning. Checks never
load chunks. `/northwoods debug` includes enclosure, opening direction/strength,
smoothed outdoor gain, roof position, grouped fires, and the creak countdown.
Fire discovery is amortized to at most 512 block probes per tick, nearest first, with
active sources revalidated separately, and covers a 16-block radius with eight
blocks above/below the listener. If Minecraft's Master, Ambient or Blocks slider is
at zero, the layers it controls stop, and return when you turn it up.

## Build and verify

Use JDK 21:

```sh
./gradlew build
python3 tools/verify_audio.py
./gradlew runClient
```

The JAR is in `build/libs/`. Audio checks require ffmpeg/ffprobe and the pinned
Dynamic Surroundings dependency JAR (found in Gradle's cache, or set
`DSURROUND_JAR` to its path). Tests cover environment rules, shelter geometry,
call scheduling, sound lifecycles and that every label has a translation. See [VERIFICATION.md](VERIFICATION.md) for results and the listening
checklist, [CREDITS.md](CREDITS.md) for licenses, and
[raw_sounds/README.md](raw_sounds/README.md) for the conversion workflow.

To open the copied development Sound Lab directly, use `./gradlew runClient -PsoundLab`
with the world installed in `run/saves/Northwoods Sound Lab`.
