# Grapple

A physics-based grappling hook plugin for Paper 1.21.4 through 26.3 with pendulum swinging, camera steering,
reeling, and curved `BlockDisplay` ropes.

This is a modified version of [Grapple by Terslenk](https://modrinth.com/plugin/grapple)
(MIT licensed). The upstream source wasn't published, so this codebase was rebuilt by decompiling the
`0.0` release jar and then restructured and documented. The original jar and the raw decompiler
output are kept in [`original/`](original/) for reference.

## Building

Requires JDK 25 or newer, because the 26.x compatibility check and test server need it. The built jar
still targets Java 21. No Gradle install is needed, because the wrapper downloads it.

```sh
./gradlew build        # compile + unit tests + 26.3 API check -> build/libs/Grapple-<version>.jar
./gradlew test         # unit tests only
./gradlew runServer    # boot a local Paper 26.3 test server with the plugin installed (in ./run)
```

The first time you use `runServer`, accept the Minecraft EULA in `run/eula.txt` and run it again.
Connect to `localhost`, `/op` yourself from the server console, then run `/grapple`.

Set the plugin version in `build.gradle.kts`; it's injected into `plugin.yml` at build time.

## Architecture

```
src/main/java/io/terslenk/grapple/
├── GrapplePlugin.java          entry point: wires components, owns current settings, reload
├── config/GrappleSettings      config.yml -> validated immutable records (only place config is read)
├── item/GrappleItem            creates the item / recognises it via a persistent-data tag
├── command/GrappleCommand      /grapple, /grapple reload, tab completion
├── listener/GrappleListener    Bukkit events -> actions (no logic of its own)
├── hook/
│   ├── HookLauncher            phase 1: hook projectile in flight
│   ├── HookManager             phase 2: attached sessions, ticked every server tick
│   ├── GrappleSession          per-player attached state (physics + rope)
│   ├── GrappleEffects          every sound & particle
│   └── GrappleHud              action-bar readout
├── physics/
│   ├── SwingState              per-player physics state (no Bukkit entities -> testable)
│   └── SwingPhysics            the movement model, pure math, all constants documented
└── render/
    ├── RopeCurve               rope shape: quadratic Bezier, drag bend, whip (pure math)
    └── RopeRenderer            owns the BlockDisplay segment entities
```

**How a grapple works:**

1. Right-clicking `GrappleListener` calls `HookLauncher.fire`, which launches a tagged, gravity-free arrow.
2. The arrow hits a block, then `HookLauncher.onHookHit` calls `HookManager.attach`. That creates a
   `GrappleSession` (a `SwingState` plus a `RopeRenderer`) and gives the player a boost toward the anchor.
3. On every tick, `HookManager.tickAll` runs `SwingPhysics.step`, which returns the new velocity. The
   manager applies it to the player, redraws the rope along `RopeCurve`, and updates the HUD.
4. The session ends when the player sneaks, left-clicks, reaches the anchor, dies, quits, changes world,
   or enters spectator mode. The rope entities are then removed.

**Design rules that keep it easy to change:**

- **Game logic is pure where possible.** `SwingPhysics` and `RopeCurve` never touch the server, so you can
  unit-test physics changes with `./gradlew test` instead of retesting by hand in-game.
- **Config is read only in `GrappleSettings.load`.** Other code calls `plugin.settings()`, so reloads
  just work.
- **No magic numbers.** Every constant is named and commented where it's used. Tunables meant for
  server owners are in `config.yml`; the rest are `static final` fields in `SwingPhysics`,
  `RopeCurve`, `RopeRenderer`, `GrappleHud` and `GrappleEffects`.
- All code runs on the main thread, so there is no locking.

## Common changes

**Add a config option:** follow the three steps in the `GrappleSettings` Javadoc. Give it a default
value in code, because existing servers keep their old `config.yml`.

**Make a hard-coded constant configurable:** move it from (for example) `SwingPhysics` into
`GrappleSettings.Physics`, read it in `load`, and add it to `config.yml`. Update `SwingPhysicsTest.DEFAULTS`.

**Change the swing feel:** edit `SwingPhysics.step`. Add a test to `SwingPhysicsTest` for the behaviour
you want, such as "reeling while looking up pulls harder".

**Change sounds or particles:** edit `GrappleEffects`.

**Add per-player state** (durability, a second anchor, and so on): add a field to `GrappleSession`. If the
physics needs it, add it to `SwingState` instead.

**Add a subcommand:** add a `case` in `GrappleCommand.onCommand` and add the name to `SUBCOMMANDS`.

**Add a permission for using the hook:** declare it in `plugin.yml`, then check it at the top of
`GrappleListener.onInteract`.

### Compatibility notes

- Grappling hook items are identified only by the `grapple:grapple_item` persistent-data tag. If you
  rename the plugin (`name:` in `plugin.yml`) or `GrappleItem.KEY_NAME`, every existing grappling hook
  stops working.
- The jar is compiled against the 1.21.4 API, the oldest supported version, so it never calls a method
  that older servers lack. `./gradlew build` also compiles the same code against the newest API
  (`compatApiVersion`, currently Paper 26.3), so a method that newer versions removed fails the build.
  When a new Minecraft version comes out, bump `compatApiVersion` and `testServerVersion`.
- If you need API that only exists in 26.x, raise `paperApiVersion` to `compatApiVersion` and raise
  `api-version` in `plugin.yml` to match. Doing that drops support for 1.21.x servers.

## Differences from the original 0.0 jar

The gameplay behaviour is the same. These are the changes:

- **Fixed:** in-flight hook arrows are now removed on plugin disable or reload. Before, they were left
  behind.
- **Fixed:** if rope entities are removed externally (for example by `/kill @e`), the session now ends
  cleanly instead of leaving an invisible rope attached.
- **Fixed:** the tick loop iterates over a snapshot, so another plugin reacting to velocity events can't
  cause a `ConcurrentModificationException`.
- **Added:** warnings in the console for invalid materials or segment counts. Before, these fell back to
  defaults silently.
- **Added:** tab completion for `/grapple`.
- **Added:** `item.custom-model-data` is now in the default `config.yml`. The code already read it, but
  the file didn't list it.
- Item settings are now read at reload time like everything else, not re-read every time an item is
  created. The result is the same.

## License

MIT. See [LICENSE](LICENSE). The original copyright notice must stay in copies you distribute. You can
add your own copyright line below it for your changes.
