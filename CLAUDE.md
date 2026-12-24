# Bedrock Obfuscator

Client-side Fabric mod that hides Overworld bedrock patterns, and optionally ores and stone variants, so viewers can't work out coordinates from them. It changes only what is drawn: the real world, collision, mining and anything sent to the server stay untouched. Features are listed in `README.md`; the plan and spec under `docs/superpowers/` are history, not tasks.

## Layout and build

Each folder under `versions/` is a complete, independent Gradle project for one Minecraft version. There is no root build and no shared source, so a fix or feature goes into every folder. The sources are nearly identical; diff two folders to see where they differ.

```bash
cd versions/1.21.11 && JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew build   # JDK 21
cd versions/26.3 && JAVA_HOME=/path/to/jdk-25 ./gradlew build                         # 26.1 and later: JDK 25
```

The jar lands in that folder's `build/libs/bedrockobfuscator-<mod_version>-mc<minecraft_version>.jar`.

1.21.11 uses official Mojang mappings over an obfuscated jar. 26.1 and later ship unobfuscated, so they have no mappings step.

There is no test suite. Build every folder you changed, then check in game: toggle, fill-block picker, void-shaft holes, standing inside a hidden block, changing dimension. `./gradlew runClient` needs a display. If you couldn't run the game, say so instead of calling the change tested.

## How it works

A mixin swaps the `BlockState` a chunk mesher reads. Vanilla and Sodium have separate meshers, and Sodium (the default on Lunar Client) bypasses vanilla's, so there are two hooks:
- `mixin/RenderSectionRegionMixin.java`: vanilla, `RenderSectionRegion.getBlockState(BlockPos)`
- `mixin/LevelSliceMixin.java`: Sodium, `LevelSlice.getBlockState(int,int,int)`

Both implement `render/MeshTarget.java` and call `RenderState.decide(...)`, the only place that decides whether a block is swapped. Keep that logic out of the mixins so both renderers behave the same; a new renderer hook does the same two things.

`BedrockObfuscatorClient` copies config, dimension and player overlap into `RenderState` every tick and asks `render/RerenderHelper.java` for a re-mesh when something changed. Without the re-mesh, a change shows only when the chunk next happens to rebuild.

## Gotchas

- `decide(...)` runs on mesher worker threads, for every block. Its inputs are `volatile` fields written by the client thread: replace the `overlap` array, never modify it in place, and don't read the live `Level` or config there. Scratch state is thread-local in `render/MeshProbe.java`.
- A column that is all air from Y -64 to -60 is a real hole into the void and stays visible, so nobody walks into a painted-over gap. Blocks the player's hitbox overlaps stay real too, so they never look stuck in the floor.
- Underground hiding is independent of the bedrock toggle: it has to work, and re-mesh, while `enabled` is false.
- The Sodium mixin fails silently. It targets Sodium by string because there is no compile-time dependency, and its config has `required: false` so the mod loads without Sodium. If the target is wrong, the mod loads and hides nothing; the only sign is the in-game warning near the bottom bedrock (`hookMissing`). Keep the full method descriptor, because `LevelSlice` overloads `getBlockState`, and check it with `javap` against the Sodium jar for that Minecraft version.
- Mixin methods, and `MeshTarget` methods, are prefixed `bedrockobfuscator$` because they are merged into other projects' classes.
- MaLiLib 0.30 (Minecraft 26.3) reads key names without the `KEY_` prefix and treats a `KEY_` name as no key at all. Older folders need the prefix. `Configs.load()` in the newer ones converts saved configs, so keep that step.
- Each action has two bindings that must stay in step: a MaLiLib hotkey (`config/Configs.java`, `init/`) and a vanilla `KeyMapping` (`BedrockObfuscatorClient`), unbound by default.
- MaLiLib option names in `Configs.java` are both the on-screen label and the JSON key, so renaming one drops the player's saved value.
- The fill-block picker lists only full opaque cubes (`config/FillBlockFilter.java`). The text field accepts any block id on purpose.

## Adding a Minecraft version

Copy the newest folder and update `gradle.properties`, the Loom and Gradle versions, and `depends` in `fabric.mod.json`. Check both mixin targets with `javap`, because a wrong one can still compile. Add the version to both lists in `README.md`.

## Text players see

README, in-game messages, labels and store copy use plain language a non-technical viewer can follow: no implementation words (renderer, mesher, snapshot, hook), no em dashes, no filler. Technical explanations belong in code comments.
