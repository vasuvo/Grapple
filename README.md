# Grapple

A physics-based grappling hook plugin for Paper 1.21.4 through 26.3 with pendulum swinging, camera steering,
reeling, and curved `BlockDisplay` ropes.

This is a modified version of [Grapple by Terslenk](https://modrinth.com/plugin/grapple)
(MIT licensed). The upstream source wasn't published, so this codebase was rebuilt by decompiling the
`0.0` release jar and then restructured and documented. The original jar and the raw decompiler
output are kept in [`original/`](original/) for reference.

## Controls

| Input | Action |
| :--- | :--- |
| Right-click, not attached | Fire the hook |
| Right-click, attached | Reel in |
| Hold sneak, attached | Reel out (lower yourself) |
| Left-click | Cut the rope |

Get a hook with `/grapple` and reload the config with `/grapple reload` (permission `grapple.admin`).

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
   manager applies it to the player, redraws the rope along `RopeCurve`, and updates the HUD. Reeling in
   is set by right-clicks (`HookManager.reel`). Reeling out is read from `Player.isSneaking()` on each tick.
4. The session ends when the player left-clicks, reaches the anchor, dies, quits, changes world, or
   enters spectator mode. The rope entities are then removed.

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

## Geyser (Bedrock players)

Everything that affects gameplay works through [Geyser](https://geysermc.org). This was checked against
Geyser's source code (`BedrockInventoryTransactionTranslator`, `BedrockAnimateTranslator`, `InputCache`):

- **Right-click (fire and reel in):** Geyser turns a Bedrock "use item" on air into a Java use-item packet
  for any held item. Paper then fires `RIGHT_CLICK_AIR`. Using an item on a block becomes `RIGHT_CLICK_BLOCK`.
  *Not yet tested on a real Bedrock client:* whether every Bedrock platform sends "use item on air" for
  items with no Bedrock use action (hoes, sticks). Touch controls are the most likely problem. Holding
  right-click to reel in continuously may also repeat less often than on Java. Check both with a phone
  or console player.
- **Left-click (cut the rope):** a Bedrock swing at air, including a tap on touch screens, becomes a Java
  arm swing. Paper reports that as `LEFT_CLICK_AIR`.
- **Sneak (reel out):** Geyser forwards the sneak state in the Java input packet, so `isSneaking()` is
  correct. Mobile players can use the toggle sneak button.
- **Movement:** the plugin only uses `setVelocity`, which Geyser forwards to Bedrock clients as entity
  motion, like knockback. Expect it to feel slightly less smooth than on Java, especially with high ping.
- **Visual only:** Bedrock clients don't render the `BlockDisplay` rope. The HUD is shown on the action
  bar, which works on Bedrock. Java `item.model` and custom model data are ignored for Bedrock players
  unless you set up Geyser custom item mappings. They see the plain `item.material`.

**Item choice:** the default is `IRON_HOE`. Tools don't place blocks, so there is no fake tripwire hook
flash. Some known caveats:

- On Java, right-clicking grass or dirt with a hoe plays the till sound on the client, even though the
  server cancels the tilling. The block itself doesn't change.
- Axes are worse: the client briefly shows the stripped log.
- [Geyser issue #6753](https://github.com/GeyserMC/Geyser/issues/6753), still open, reports that hoes,
  shovels and axes don't till, path or strip for some Bedrock players on 26.3. That only affects using
  the item on a block, which the grapple doesn't need. Most shots are fired at blocks beyond reach,
  which counts as a click on air.
- If players right-clicking nearby blocks with a hoe causes problems, use a material with no block
  interaction instead, such as `IRON_PICKAXE` or `STICK`. To keep the hoe's look on Java, combine it
  with `model: "minecraft:iron_hoe"`.

## Differences from the original 0.0 jar

**Gameplay changes:**

- Sneaking now **reels out** (`physics.reel-out-speed`) instead of cutting the rope. Left-click still
  cuts it. Reeling out only pays out rope while it is under tension, so sneaking on the ground doesn't
  secretly let out lots of slack.
- The default item is an unbreakable `IRON_HOE` instead of a `TRIPWIRE_HOOK`. The hook also has its own
  cooldown group, so firing it doesn't put ordinary iron hoes on cooldown.
- The HUD shows `LOWERING` while reeling out.
- Lowering is a little slower than reeling in. Gravity drives the descent, so it can't beat free fall;
  `reel-out-speed: 0.8` sits close to that limit. `SwingPhysicsTest.reelOutIsSlightlySlowerThanReelIn`
  keeps the two speeds in proportion.
- The item tooltip lists the controls (`item.lore`, MiniMessage format). The "Unbreakable" line and
  the tool's attribute lines are hidden.

**Fixes and smaller changes** (these don't affect gameplay):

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
