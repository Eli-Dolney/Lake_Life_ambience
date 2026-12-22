# Changelog

## 0.6.0 — Answering Calls

### Added
- In-game settings screen with a readable label and tooltip for every option, a Listen
  button for each sound, and Reset to Defaults. Open it from the mod list, with
  `/northwoods settings`, or with an optional key.
- A second loon sometimes answers from another part of the lake, and a second owl
  from deeper in the woods (`general.callAnswers`).
- Owls are now part of the Northwoods mix, with their own volume and frequency. They
  fade indoors and keep the same gap as other calls. Wolves and coyotes stay about
  as rare as before.
- Soft water against the hull while you sit in a boat (`waves.boatWater`).
- Volume and on/off for the daytime forest, meadow and bog background (`dayBeds`).
- Fainter roof rain on the ground floor of houses with an attic or upper floor.
- `/northwoods debug` and `/northwoods stop`.

### Fixed
- Wading, swimming at the surface, sitting in a boat, or standing on mud or soul sand
  was mistaken for being in a cave, which silenced the whole lake.
- Shorelines that fell between sample points were missed, so a straight shore could have
  no lapping, frogs or gulls.
- Loops could stay silent after a volume slider had been at zero during play. At zero,
  they were also restarted over and over, up to 20 times a second for fires, which could
  flood the subtitles.
- Ducking underwater reset every call timer and the shared gap, so calls could bunch up.
- Calls were cut off abruptly on entering water or a cave; they now fade out.
- `/northwoods play` was cut off in caves, underwater and outside the Overworld.
- Smokers and blast furnaces played their vanilla sound on top of the replacement fire.
- Fires were not picked up while sprinting, because the scan kept starting over.
- Many fires at once, such as a burning forest, made fire grouping very slow.
- Chunks that had not loaded yet were read as empty, giving false shores and ridges.
- Lily pads were treated as land.
- Mineshafts and strongholds counted as cabins, so lake sounds and creaks played there.
- Copper ore overhead counted as a roof. Stone stairs and slabs, sandstone and smooth
  stone now do.
- Loading into a world indoors played the outdoors at full volume for two seconds.

### Changed
- `/northwoods status` is now a short readable summary in place of raw values.
- Separate subtitles for roof rain, rustling leaves and spring peepers.
- Leaving a habitat for less than ten seconds pauses its call timer instead of resetting it.

## 0.5.0 — Cabin, Porch, and Firelight
- Cabin and porch muffling, roof rain, recorded fires, wooden creaks, and the Sound Lab world.

## 0.4.1
- Quieter vanilla fish swimming and flop sounds.

## 0.4.0
- Lake classification, gentle lapping, terrain-based wind, gulls, raptors and mosquitoes.

## 0.3.0
- Storm and roof rain, great horned owl and frog recordings.
