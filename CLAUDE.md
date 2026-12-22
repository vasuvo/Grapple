# CLAUDE.md — working notes for Grapple

Context for future Claude sessions. The README holds the user-facing docs: controls, building,
architecture and how to make common changes. This file records what the README doesn't: the
history, the decisions behind them, measured facts, gotchas and how the owner likes to work.

## Project origin

- Grapple is a Paper plugin (https://modrinth.com/plugin/grapple, MIT, author Terslenk). No public
  source existed, so this repo was rebuilt by decompiling the 0.0 jar with Vineflower and then
  restructuring and documenting the result.
- Branch `original` holds only the author's decompiled code, and ATDISC-CHANGES.md lists what we changed. Author
  updates: workspace `plugins/MODIFYING.md`.
- `original/` keeps the original jar and the raw decompiled sources for reference. Don't edit it.
- Tag `v1.0.0-baseline` (commit 585ee6e) is the faithful rebuild, before any behaviour changes.
- Commit history (one commit per feature batch). Hashes changed on 2026-12-02 when the history was
  re-authored as vasuvo:
  1. 585ee6e: rebuild from the decompiled jar (baseline)
  2. 5cd384a: reel-out on sneak, iron hoe item, controls tooltip (lore)
  3. 20f3359: reel-in energy, auto-release player setting, fixed-width HUD
  4. f887ab4: this CLAUDE.md
  5. v1.1.0: rope snaps past `snap-distance` (teleport fix)
  6. v1.1.1: dropping the hook lets go
  7. v1.2.0: hooking a creature (damage + pull)

## How the owner works

- They test changes on their own local server (`run/`, started with `./gradlew runServer`) and
  report back. **Never stop or interfere with a running server process.** If files are locked
  because the server is running, tell them to restart it.
- **Commit only when asked.** End commit messages with
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` (or whatever the current attribution
  reminder says).
- They want the code robust and well documented (Javadoc on classes, named constants, and pure
  logic that can be unit-tested) so future additions are easy.
- Their main version is **Paper 26.3**. Geyser (Bedrock) compatibility matters for gameplay;
  visuals may be Java-only.
- They have accepted the Minecraft EULA in `run/` themselves. Leave that to the user in the future.
- **GitHub: vasuvo only.** The repo is public at https://github.com/vasuvo/Grapple. Every GitHub
  action and commit uses the vasuvo account (repo-local `user.name`/`user.email` and a repo-local
  `gh auth git-credential` helper are set); never the PC's other account.
- The repo lives at `Desktop/Claude/ATDisc/plugins/Grapple` (moved 2026-12-02). Releases and
  deploys to the live ATDisc server go through the ATDisc workspace: `bash tools/release.sh
  plugins/Grapple` from the ATDisc folder, then the HypeServ steps in `ATDisc/plugins/README.md`.
  Bump `version` in build.gradle.kts before every release.

## Build and toolchain

- Gradle 9.8.2 wrapper with Kotlin DSL. run-paper 3.1.0 drives the test server
  (`testServerVersion = "26.3"`). JUnit 5.13.4.
- Compiled against paper-api **1.21.4** with `--release 21`, so one jar runs on 1.21.4 through
  26.3. plugin.yml has `api-version: "1.21.4"`, and `${version}` is expanded by processResources.
- The `compileCompat` task (which `check` depends on) also compiles the sources against
  `paper-api 26.3.build.255-stable` with `--release 25` and
  `-Xlint:all,-processing,-serial,-classfile`. This catches API removals and deprecations in 26.3.
  Run `./gradlew build` (tests plus compat) before declaring work done.
- The jar is built as `build/libs/Grapple-<version>.jar` and includes LICENSE.
- `.gitattributes`: `* text=auto`, `gradlew eol=lf`, `*.bat eol=crlf`, `*.jar binary`. Line-ending
  warnings on commit are expected.
- Gotchas from earlier sessions:
  - Don't add a Gradle `toolchain {}` block. It was redundant and detection could fail; use
    `options.release`.
  - Use `configurations.create` and `tasks.register`, not the deprecated delegate syntax.
  - PIL isn't installed. Use Java single-file programs for ad-hoc scripts.
  - Complex bash heredocs with embedded Python break. Write scripts to the scratchpad instead.

## Code map (package `io.terslenk.grapple`)

- `GrapplePlugin`: wires everything together.
  - `tick()` runs `hooks.tickAll(); energy.tick(hooks::isHooked); heldItemHud.tick();`.
  - onDisable runs cancelAll, releaseAll and `energy.saveAll`.
- `config/GrappleSettings`: an immutable record tree with `Item`, `Hook`, `Physics`, `Energy`,
  `Visuals`, `PlayerDefaults` and `EntityHook`, loaded and validated from config.yml (bad values log warnings).
- `command/GrappleCommand`:
  - `/grapple` gives an item (needs `grapple.admin`).
  - `/grapple reload` (needs `grapple.admin`).
  - `/grapple settings [<id> <on|off>]` needs `grapple.settings`, which defaults to true.
  - The command itself has no permission, and tab completion respects permissions.
- `item/GrappleItem`: builds the item.
  - Applied to it: PDC tag `grapple:grapple_item`, max stack 1, unbreakable, and
    HIDE_UNBREAKABLE/HIDE_ATTRIBUTES.
  - Lore is written in MiniMessage, with italics off unless set.
  - It uses the UseCooldownComponent group `grapple:grappling_hook`, so ordinary hoes don't share
    the cooldown.
  - `isGrappleItem` reads `item.getPersistentDataContainer()` directly, without cloning ItemMeta.
- `listener/GrappleListener`:
  - Right-click reels in if attached, otherwise fires.
  - Left-click releases, and so does dropping the hook (unless another hook is still in the main hand).
  - It also handles arrow hits, blocks crafting with the item, and cleans up on quit, death and
    world change.
  - There is no sneak handler: sneak is read each tick inside the physics as reel-out.
- `hook/HookLauncher`: fire sequence is cooldown check, then in-flight check, then
  `energy.payForFire`. It also tracks in-flight arrows (PDC `grapple:grapple_arrow`) and their
  range.
- `hook/HookManager`: the per-player `GrappleSession`, holding `swing`, `rope` and
  `lastDeniedTick`.
  - `reel()` checks energy.
  - Each tick it pays for reeling in, builds `SwingPhysics.Input(sneaking, autoReleasePref)`, plays
    effects and sends the HUD.
  - The "out of energy" deny sound is throttled to one every 10 ticks.
- `hook/EntityHookHandler` (v1.2.0): the hook hitting a creature.
  - `GrappleListener.onHit` cancels the ProjectileHitEvent for entity hits only, so there is no
    vanilla arrow damage/knockback. Block hits are left uncancelled on purpose: the anchor is the
    arrow's position at the hit.
  - Damage is dealt with `DamageSource(ARROW, causing player, direct = the hook)` after
    `setNoDamageTicks(0)`. Whether it landed is learned from `EntityDamageByEntityEvent` at MONITOR
    (`onDamage`, a synchronous "pending target" field). No landed damage = no rope and no long
    cooldown; that is how PvP-off, WorldGuard regions, creative players and invulnerable mobs are respected.
  - The long cooldown needs the item that fired: `HookLauncher.firedWith` keeps a clone per player
    (1.21.4 has no cooldown-by-group-key API).
  - Ender dragon parts resolve to the dragon; armour stands, frames, boats and the shooter are ignored.
  - Then `HookManager.attachToEntity(p, target, targetSwings)`: a normal `GrappleSession` with
    `target` set. Each tick `swing.anchor.copy(...)` moves the anchor to the target's centre, or to
    the player's when `targetSwings` (a small creature hangs on the rope; the player is its anchor).
    The physics moves `session.swinger(p)`; a swinging creature gets a zero look vector (no
    steering). The player still owns the winch: right-click reel (energy), sneak reel-out,
    auto-release pref, HUD. `SwingPhysics.Input.pullSpeed` is `entity-hook.pull-speed` (0.085) for
    creature ropes vs `physics.pull-speed` (0.065) for blocks. The release hop goes to the swinger.
  - The session ends when the target dies, unloads or leaves the world (`targetStillThere`).
- ATDisc (C10, C11, branch `fishing`): `item/RangeBonus` (the Snatcher Line's `grapple:range_bonus`) and `item/SerratedHook`
  + `hook/SerratedEffects` (the Serrated Hook's `grapple:serrated_*`: bleed, through ValhallaMMO's `Bleeder` by reflection
  when it runs, and more damage taken, at most once per cooldown). Both numbers come from ValhallaMMO's smithing upgrades.
- `physics/EntityHookRules`: pure, unit-tested. `grappler()`: a hooked **player** always makes the
  grappler swing from them (user: players must never be dragged). Otherwise the player swings if the
  target is a boss, hitbox volume ≥ `heavy-volume` (2.0) or max health ≥ `heavy-max-health` (100);
  else the target swings. The health rule exists for MythicMobs bosses on small vanilla bases; note
  LevelledMobs-boosted mobs can cross it too.
- `hook/GrappleEffects`: sounds and particles. `outOfEnergy` uses BLOCK_DISPENSER_FAIL.
- `hook/GrappleHud`, `hook/FixedWidth`, `hook/HeldItemHud`: the action-bar HUD (see below).
- `physics/SwingPhysics`: pure, unit-tested.
  - Pendulum physics: a one-sided spring with gravity, steering and drag.
  - `ReelMode {NONE, IN, OUT}`, and `step()` returns a `Step(velocity, distance, reel, taut)`.
  - `step()` returns null only when distance < DETACH_DISTANCE (1.8) **and** auto-release is on.
  - `ropeSnaps(pos, anchor, snapDistance)` is checked first each tick in `HookManager.tickPlayer`;
    past `snap-distance` (default 80, clamped to ≥ max-range) the rope breaks with the release
    sound. This is the teleport fix: there is no PlayerTeleportEvent handler on purpose, the
    distance check covers every way of moving.
  - Reel-in takes priority over reel-out. Reel-out pays out rope up to
    `min(maxRange, dist + REEL_OUT_MAX_SLACK 0.5)`.
- `physics/SwingState`: per-session state.
- `render/RopeCurve`: a pure quadratic Bezier.
- `render/RopeRenderer`: the rope drawn with BlockDisplay segments. These are invisible on Geyser,
  which is acceptable.
- `energy/EnergyPool`: pure logic.
  - `drain` allows a partial spend and returns false if already empty.
  - `trySpend` is all or nothing.
  - Also has `regen` (with a delay after spending), `clamp` and `fraction`.
- `energy/EnergyManager`: one pool per player.
  - Loaded lazily from the player PDC `grapple:energy` and saved on quit and disable.
  - Keeps its own tick counter.
  - If energy is disabled in config, every check passes.
- `settings/Toggle`: an enum of per-player boolean settings (currently only `AUTO_RELEASE`). Its
  Javadoc lists the steps for adding one.
- `settings/PlayerSettings`: stores each toggle as a PDC byte `grapple:setting.<id>`. If unset, it
  falls back to `player-defaults` in config.
- `settings/SettingsMenu`: a chat GUI with clickable [ON]/[OFF] buttons and a footer showing the
  typed command (for Bedrock).

Tests (54, all passing at v1.2.0):

| Test class | Tests |
|---|---|
| SwingPhysicsTest | 25 |
| EntityHookRulesTest | 9 |
| RopeCurveTest | 4 |
| EnergyPoolTest | 8 |
| FixedWidthTest | 6 |
| GrappleHudTest | 2 |

Keep new logic pure where possible and add tests.

## Design decisions and why

- **Item is an IRON_HOE**, not the original TRIPWIRE_HOOK. A tripwire hook is a block item, so
  right-clicking a block briefly shows a fake placed hook client-side even though the server
  cancels it. A hoe still plays the till sound client-side on Java. If that becomes a problem, the
  alternative is a pickaxe or stick with a custom item model (documented in the README).
- **Controls:**
  - Right-click: shoot, then reel in while held.
  - Sneak: reel out / lower.
  - Left-click or dropping the hook: release.
  - The original had sneak release as well; the user wanted it changed to reel out.
- **Reel-out speed is 0.8** (config `physics.reel-out-speed`). The user wanted lowering "just a
  little slower than reeling". 0.12 was far too slow. Simulation showed reel-in averages about
  0.6–0.8 blocks/tick, and reel-out is effectively capped by free fall under gravity. A test
  checks that the ratio of reel-out to reel-in speed is between 0.6 and 0.95.
- **Energy (the nerf):**
  - Only reeling in costs energy (`reel-in-cost` per tick). Swinging and lowering are free.
  - Regen starts after `regen-delay-ticks` and can be allowed while attached.
  - **Known loophole:** firing is free (`fire-cost: 0`) and gives an attach boost, so repeated
    fire-and-release still gains speed for free. `energy.fire-cost` exists to close it if the user
    wants to.
  - Energy persists in the player PDC.
- **Hooking creatures** (user, 2026-12-14): the hook's arrow did heavy vanilla damage and knockback
  and could be spammed. Of the two options (no damage at all, or damage + pull + cooldown) the user
  chose to try the pull. After local tests the design became: **no automatic pull at all**, just a
  normal grapple with a moving anchor, where size decides who is the grappler and who is the anchor
  (players are always the anchor), and the reel-in is somewhat faster than on blocks. An earlier
  version with a separate auto-pull (EntityPullManager/PullPhysics) was dropped before release.
- **Auto-release** near the anchor became a per-player toggle (server default true). With it off,
  you can hang at the anchor until you left-click.
- **Settings UI** is a chat menu, so more toggles can be added by just adding enum constants.
  Clicking chat doesn't work on Bedrock, so the menu shows the typed command form.

## HUD: fixed-width layout (important detail)

The action bar is centred, so any change in text width shifts everything on it. The fix is to
pad with pixel accuracy.

- Glyph advances were measured from the 26.3 client font (ascii.png, advance = pixel width + 1):
  - digits 6, space 4, `.` 2, `I` 4, `■` 6 (the default for non-ASCII)
  - bold adds +1 per glyph, so a bold space is 5
  - the full table is in `FixedWidth.ASCII`
- Padding combines normal (4px) and bold (5px) spaces. This can make any width ≥12, plus 0, 4, 5,
  8, 9 and 10. `Slot.fitting()` adds the minimum slack so every expected content can be padded
  exactly.
- The speed slot is sized from `maxSpeed*20` (m/s). The distance slot is sized from
  `maxRange + 10`, as headroom for a stretched rope. **Never size a slot from the current value**:
  that was a bug once.
- Attached line: `STATE | meter pct% | speed m/s | dist m`, where the state slot holds REELING,
  LOWERING, SWINGING, LOOSE or ENERGY.
- Holding line (holding the hook, not attached):
  - The `ENERGY` label goes in the same state slot.
  - Then a separator and the energy bar.
  - Then blank padding the exact width of everything to the right of the meter in the attached
    line, so the bar and the percentage line up pixel for pixel in both states. `GrappleHudTest`
    enforces this.
- Energy colour blends red → yellow → green (`TextColor.lerp`). The bar has 10 segments and rounds
  up, so any energy left shows at least one segment.
- If energy is disabled, the attached meter shows the original speed bar and there is no holding
  HUD.
- `HeldItemHud` clears the action bar only once, when the player stops holding the hook, so it
  doesn't overwrite other plugins' messages.
- Resource-pack fonts would break the alignment. That's accepted.

## Geyser / Bedrock research findings

- Air-click (action type 1) is forwarded as use-item for any item, so right-click-air firing
  works.
- Bedrock arm swings become Java arm swings, which Paper reports as LEFT_CLICK_AIR, so release
  works.
- Sneak arrives through the input packet, so reel-out works.
- Geyser issue #6753 (open as of research): hoes, axes and shovels don't till, path or strip for
  some Bedrock players on 26.3. This doesn't affect us, because interactions are cancelled anyway,
  but keep it in mind for the hoe.
- Chat click events don't work on Bedrock, hence the typed `/grapple settings auto-release on|off`.
- **Unverified:** whether every Bedrock platform (touch screens especially) sends use-item-on-air
  for an item with no use action, and whether hold-to-reel works. This needs a real Bedrock client
  test.
- Display entities (the rope) are invisible on Bedrock. That's accepted.

## Config reference (defaults, `src/main/resources/config.yml`)

- `item`:
  - IRON_HOE, unbreakable
  - lore lines: "Right-click: shoot / reel in", "Sneak: lower yourself", "Left-click: release",
    "Hook a creature: rope it" (the last one since v1.2.0; existing items and configs keep their old lore)
- `hook`:
  - arrow-speed 4.0
  - max-range 56
  - snap-distance 80
  - min-rope 2.5
  - max-speed 1.35 (blocks/tick)
  - cooldown-ticks 10
- `physics`:
  - attach-boost 0.45
  - pull-speed 0.065
  - reel-out-speed 0.8
  - gravity 0.055
  - steer-force 0.025
  - spring 0.18
  - drag 0.975
- `energy`:
  - enabled true
  - max 100
  - reel-in-cost 2.5
  - fire-cost 0
  - regen 0.4
  - regen-delay-ticks 20
  - regen-while-attached true
- `player-defaults`: auto-release true
- `entity-hook`: enabled true, damage 4, cooldown-ticks 60, pull-speed 0.085,
  heavy-volume 2.0, heavy-max-health 100
- `visuals`:
  - rope-material
  - segments 14
  - thickness 0.07
  - show-hud true

`run/plugins/Grapple/config.yml` is a separate copy on the test server. When you change the
defaults, update it as well (or delete it so it regenerates), otherwise the server keeps the old
values.

## Ideas offered but not started

- Tune `energy.fire-cost` to close the free attach-boost loophole.
- Test on a real Bedrock client: firing at the air, holding right-click to reel in on touch
  screens.
