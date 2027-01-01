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
| Left-click, or drop the hook | Cut the rope |
| Hook hits a creature | Damage it, then a rope to it (see below) |

Reeling in costs **energy**, shown as a green-to-red bar on the action bar while you hold the hook.
Energy regenerates over time. Swinging and lowering are free.

| Command | Permission | |
| :--- | :--- | :--- |
| `/grapple` | `grapple.admin` (op) | Give yourself a hook |
| `/grapple reload` | `grapple.admin` (op) | Reload `config.yml` |
| `/grapple settings` | `grapple.settings` (everyone) | Clickable settings menu in chat |
| `/grapple settings <setting> <on\|off>` | `grapple.settings` | Change a setting directly |

**Hooking a creature** deals `entity-hook.damage` once (no arrow knockback) and puts the hook on a longer
cooldown (`entity-hook.cooldown-ticks`, 3 seconds). Then it is a normal rope whose end moves with the creature:
right-click reels in (for energy, a bit faster than on a block: `entity-hook.pull-speed`), sneak lets rope out
and left-click lets go. Other players, big creatures (iron golems, ravagers, wardens), bosses and creatures with
at least `heavy-max-health` are the anchor you swing from. Creatures about player-sized or smaller hang on the
rope instead, with you as their anchor, so reeling in brings them to you. If PvP settings or a protected region
block the damage, there is no rope and the hook just disappears.

**A longer rope (1.3.0):** a hook item with the number `grapple:range_bonus` in its data (0.5 = +50 %, at most
+100 %) flies, attaches and pays out rope that much further; its snap distance grows by the same amount. On ATDisc,
ValhallaMMO's Snatcher Line upgrade (smithing: lead + hook + Snatcher Squid) writes 0.5, so 56 → 84 blocks.

**A serrated hook (1.3.0-fishing.2):** a hook item with `grapple:serrated_seconds` (and `serrated_bleed_damage`,
`serrated_vulnerability`, `serrated_cooldown`, all doubles) makes a creature it grabs bleed and take more damage from
every attacker for that many seconds, at most once per `serrated_cooldown` seconds per player. Only when the hook's own
damage landed, so PvP, regions and parties are respected as for the hook. The bleed is ValhallaMMO's when that plugin runs
(a soft dependency, found by reflection), otherwise a plain hit every 2s. On ATDisc, ValhallaMMO's Serrated Hook upgrade
(smithing: flint + hook + Shark Tooth; it excludes the Snatcher Line) writes 5s, 1 damage, +15 %, 10s.

**Where grappling is forbidden (1.4.0):** while another plugin has put the metadata `assisted-movement-denied` on a player,
their hook doesn't fire and a rope they are on is cut. On ATDisc that is MovementGuard's WorldGuard flag
(`/rg flag <region> assisted-movement deny`). Without such a plugin nothing changes.

Player settings: `auto-release` is on by default (see `player-defaults` in the config). When it's on,
the hook lets go once you reach it. When it's off, you stay hooked until you left-click.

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
├── command/GrappleCommand      /grapple, /grapple reload, /grapple settings, tab completion
├── energy/
│   ├── EnergyPool              one player's energy: spend / regen / delay (pure, unit-tested)
│   └── EnergyManager           everyone's pools, costs, regen tick, saved in player data
├── settings/
│   ├── Toggle                  registry of on/off player preferences (add new ones here)
│   ├── PlayerSettings          reads/writes choices in player data, falls back to server default
│   └── SettingsMenu            the clickable chat menu
├── listener/GrappleListener    Bukkit events -> actions (no logic of its own)
├── hook/
│   ├── HookLauncher            phase 1: hook projectile in flight
│   ├── HookManager             phase 2: attached sessions, ticked every server tick
│   ├── EntityHookHandler       the hook hitting a creature: damage, cooldown, then a rope to it
│   ├── GrappleSession          per-player attached state (physics + rope)
│   ├── GrappleEffects          every sound & particle
│   ├── GrappleHud              action-bar readouts and the energy bar
│   ├── FixedWidth              pixel-exact padding so HUD elements never shift
│   └── HeldItemHud             shows the energy bar while holding the hook unattached
├── physics/
│   ├── SwingState              per-player physics state (no Bukkit entities -> testable)
│   ├── SwingPhysics            the movement model, pure math, all constants documented
│   └── EntityHookRules         who hangs on the rope when a creature is hooked (pure)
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
4. If the arrow hits a creature instead, `HookLauncher.onHookHit` calls `EntityHookHandler.hook`, which deals
   the damage and, if it landed, calls `HookManager.attachToEntity`. That session works like steps 2–3, but the
   anchor is moved to the creature (or, for a small creature hanging on the rope, to the player) every tick.
5. The session ends when the player left-clicks, drops the hook, reaches the anchor, dies, quits, changes world,
   enters spectator mode, or ends up farther than `snap-distance` from the anchor (teleports). The
   rope entities are then removed.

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

**Add a player setting:** follow the steps in the `Toggle` Javadoc. That means adding an enum constant
and a server default. The menu, the command and tab completion pick it up automatically.

**Change what costs energy:** costs are paid in `EnergyManager.payForReelTick` (called from
`HookManager.tickPlayer`) and `payForFire` (called from `HookLauncher.fire`). Add a new cost the same way:
a config value in `GrappleSettings.Energy`, plus a `payFor...` method.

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
- **Settings menu:** Bedrock chat can't be clicked, so Bedrock players type
  `/grapple settings auto-release off`. The menu's footer says so.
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
- **Energy:** reeling in costs `energy.reel-in-cost` per tick. Firing can cost `energy.fire-cost`
  (0 by default). Energy regenerates `energy.regen` per tick after a `regen-delay-ticks` pause.
  Running dry stops the reel mid-pull, with a "fail" click. The HUD's speed meter is now an energy
  meter, and it's also shown when holding the hook unattached. If you set `energy.enabled: false`,
  the old speed meter comes back and reeling is free.
- **The HUD layout is fixed.** Each value sits in a slot of constant pixel width, so nothing jumps
  around as numbers change. `FixedWidth` explains how; glyph widths were measured from the 26.3 client font.
- **Auto-release is a player setting** (`/grapple settings`). With it off, the player hangs at
  `min-rope` below the anchor until they left-click.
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
- **Fixed (1.1.0):** teleporting while hooked (`/spawn`, `/tp`, ender pearls) used to keep the rope
  attached and stretch it across hundreds of blocks. The rope now snaps once the player is farther
  than `snap-distance` (default 80, must be ≥ `max-range`) from the anchor.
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
