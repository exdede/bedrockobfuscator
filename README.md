# Bedrock Obfuscator

A simple client-side Fabric mod that hides the bottom bedrock layers in the Overworld.

Also by me: [DonutMaparts](https://exdede.xyz/maparts), the mapart wall for DonutSMP.

At the very bottom of every Minecraft world there's a layer of bedrock with a
random bumpy pattern. That pattern is different in every spot, so people watching
your videos or streams can find your coords using server seed and figure out 
where you are. This mod hides that pattern so they can't.

It only changes what you see on your own screen. It doesn't touch the real world,
your collisions, or anything on the server. Everyone else sees the normal game.

## Features

- Hides bedrock from Y -64 to -60
- Pick any block to show instead (bedrock by default)
- Leaves real holes down to the void alone, so it won't cover a gap you could fall through
- Won't replace a block you're standing inside, so you never look stuck in the floor
- Turn it on and off with a hotkey
- Optionally hides ores (on by default) and other underground blocks like andesite,
  granite, diorite, tuff, gravel, and dirt (off by default) within a height range you
  choose, so people can't use exposed ore veins or stone patterns to guess your location
- Hidden ores are drawn like the rock around them, other hidden blocks as deepslate or stone

## How it works

The mod only changes the picture drawn on your screen. The real blocks never
change, so mining, walking, falling and multiplayer all work exactly like normal.
Turn the mod off and the real bedrock shows again right away.

## Requirements

- Minecraft 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3, or 26.4
- Fabric Loader
- Fabric API
- MaLiLib
- Mod Menu (optional, adds a settings button in the mod list)

## Controls

Default hotkeys:

- Toggle on/off: Left Shift + B
- Open settings: U + I
- Toggle underground hiding (ores and other blocks together): unbound by default

You can set or change any of these in the mod's settings screen or in Minecraft's own
Controls menu.

## Versions

This repo has one folder per supported Minecraft version, each a complete,
independent build:

- `versions/1.21.11/`
- `versions/26.1/`
- `versions/26.1.1/`
- `versions/26.1.2/`
- `versions/26.2/`
- `versions/26.3/`
- `versions/26.4/`

## Building

```bash
cd versions/26.3
./gradlew build
```

The finished jar will be in that folder's own `build/libs/`, named
`bedrockobfuscator-<mod version>-mc<game version>.jar`.

## License

MIT

my website: [exdede.xyz](https://exdede.xyz/)
