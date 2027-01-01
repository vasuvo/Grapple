# Our changes to Grapple

Grapple is made by Terslenk (MIT). This file lists everything ATDisc changed in it.
Anything not listed here is the author's original code. The author's code alone is on the branch `original`;
`python tools/fork.py diff Grapple` in the ATDisc workspace shows the exact difference.

There is no public source, so `original` holds the decompiled jar. Our version is a restructured rewrite of it, so nearly
every file differs. To update: `fork.py jardiff` between the author's old and new jar shows what they changed; port that by hand.

Each entry needs What, Why, Files (in backticks, `*` allowed), Since and Status. How it works:
`plugins/MODIFYING.md` in the workspace.

## C1: Rebuilt from the decompiled jar

- **What:** The author's three classes became a documented Gradle project with small classes and tests, with the same behaviour. `original/` in our branch is an older copy of the same decompiled code.
- **Why:** No source was published, and the decompiled code was hard to change safely.
- **Files:** `*`
- **Since:** 1.0.0 (585ee6e, tag `v1.0.0-baseline`)
- **Status:** active
- **When updating:** The author's jar calls itself 1.0.0 too; on Modrinth it is 0.0.

## C2: Sneak lowers the player

- **What:** Holding sneak lets rope out (`physics.reel-out-speed`) instead of cutting it. Left-click still lets go.
- **Why:** Asked for by the user.
- **Files:** `src/main/java/io/terslenk/grapple/physics/*`, `src/main/java/io/terslenk/grapple/hook/HookManager.java`, `src/main/java/io/terslenk/grapple/listener/GrappleListener.java`
- **Since:** 1.0.0 (5cd384a)
- **Status:** active

## C3: Iron hoe with a controls tooltip

- **What:** The item is an unbreakable iron hoe with its own cooldown group, and its tooltip lists the controls (`item.lore`).
- **Why:** The original tripwire hook showed a ghost block for a moment when used.
- **Files:** `src/main/java/io/terslenk/grapple/item/GrappleItem.java`, `src/main/resources/config.yml`
- **Since:** 1.0.0 (5cd384a)
- **Status:** active

## C4: Energy

- **What:** Reeling in costs energy, which comes back over time and is saved per player (`energy:` settings).
- **Why:** Asked for by the user.
- **Files:** `src/main/java/io/terslenk/grapple/energy/*`
- **Since:** 1.0.0 (20f3359)
- **Status:** active

## C5: Player settings

- **What:** `/grapple settings` lets each player turn auto-release at the anchor on or off. Permission `grapple.settings`.
- **Why:** Asked for by the user.
- **Files:** `src/main/java/io/terslenk/grapple/settings/*`, `src/main/java/io/terslenk/grapple/command/GrappleCommand.java`
- **Since:** 1.0.0 (20f3359)
- **Status:** active

## C6: Display that doesn't jump around

- **What:** The status text above the hotbar has fixed-width parts and shows the energy.
- **Why:** Parts moved whenever a number changed width.
- **Files:** `src/main/java/io/terslenk/grapple/hook/FixedWidth.java`, `src/main/java/io/terslenk/grapple/hook/GrappleHud.java`, `src/main/java/io/terslenk/grapple/hook/HeldItemHud.java`
- **Since:** 1.0.0 (20f3359)
- **Status:** active

## C7: Rope snaps when teleported

- **What:** The rope breaks when the player is further than `snap-distance` (80) from the anchor.
- **Why:** `/spawn` or an ender pearl stretched the rope across the map.
- **Files:** `src/main/java/io/terslenk/grapple/physics/SwingPhysics.java`, `src/main/java/io/terslenk/grapple/hook/HookManager.java`, `src/main/resources/config.yml`
- **Since:** 1.1.0 (094f38f)
- **Status:** active

## C8: Dropping the hook lets go

- **What:** Dropping the grappling hook cuts the rope, and discards a hook still in flight. Dropping a spare while holding another hook doesn't.
- **Why:** Players kept swinging without the hook, and couldn't let go because left-click only works while holding it.
- **Files:** `src/main/java/io/terslenk/grapple/listener/GrappleListener.java`
- **Since:** 1.1.1
- **Status:** active

## C9: Hooking a creature ropes it

- **What:** The hook no longer does vanilla arrow damage and knockback to creatures. Instead it deals `entity-hook.damage` once, goes on a longer cooldown, and becomes a normal rope with a moving end: the player swings from other players, big creatures and bosses, while small creatures hang on the rope from the player. Reeling in on a creature's rope is a bit faster (`entity-hook.pull-speed`). Settings under `entity-hook:`; a tooltip line was added.
- **Why:** The hook could be fired again and again for heavy damage and knockback.
- **Files:** `src/main/java/io/terslenk/grapple/hook/EntityHookHandler.java`, `src/main/java/io/terslenk/grapple/physics/EntityHookRules.java`, `src/main/java/io/terslenk/grapple/physics/SwingPhysics.java`, `src/main/java/io/terslenk/grapple/physics/SwingState.java`, `src/main/java/io/terslenk/grapple/hook/HookManager.java`, `src/main/java/io/terslenk/grapple/hook/GrappleSession.java`, `src/test/java/io/terslenk/grapple/physics/*`, `src/main/java/io/terslenk/grapple/hook/HookLauncher.java`, `src/main/java/io/terslenk/grapple/listener/GrappleListener.java`, `src/main/java/io/terslenk/grapple/GrapplePlugin.java`, `src/main/java/io/terslenk/grapple/config/GrappleSettings.java`, `src/main/resources/config.yml`
- **Since:** 1.2.0
- **Status:** active

## C10: A longer rope for an upgraded hook

- **What:** A hook item carrying the number `grapple:range_bonus` (another plugin writes it: our ValhallaMMO's Snatcher
  Line, a smithing upgrade with a Snatcher Squid, 0.5) has that much more range: the hook flies further before it is
  discarded, attaches further away, pays out rope up to its own range, the rope's culling box grows with it, and its
  snap distance grows by the extra range. At most +100 % (`RangeBonus.MAX`). Hooks without it work as before.
- **Why:** User, 2026-12-21: the Snatcher Squid's agreed fishing use.
- **Files:** `src/main/java/io/terslenk/grapple/item/RangeBonus.java`, `src/main/java/io/terslenk/grapple/hook/HookLauncher.java`, `src/main/java/io/terslenk/grapple/hook/HookManager.java`, `src/main/java/io/terslenk/grapple/hook/EntityHookHandler.java`, `src/main/java/io/terslenk/grapple/hook/GrappleSession.java`, `src/main/java/io/terslenk/grapple/physics/SwingPhysics.java`, `src/main/java/io/terslenk/grapple/render/RopeRenderer.java`, `src/test/java/io/terslenk/grapple/item/RangeBonusTest.java`, `src/test/java/io/terslenk/grapple/physics/SwingPhysicsTest.java`, `README.md`, `build.gradle.kts`
- **Since:** 1.3.0 (built as 1.3.0-fishing.1)
- **Status:** active (live since 1.3.0)
- **When updating:** Keep the key name `range_bonus` (ValhallaMMO's fishing content writes `grapple:range_bonus`).

## C11: A serrated hook bleeds what it grabs

- **What:** A hook item carrying `grapple:serrated_seconds` (with `serrated_bleed_damage`, `serrated_vulnerability` and
  `serrated_cooldown`; another plugin writes them: our ValhallaMMO's Serrated Hook, a smithing upgrade with a Shark Tooth: 5s,
  1, 0.15, 10s) makes a creature it grabs bleed and take that much more damage from every attacker (damage events at HIGH) for that
  long, at most once per cooldown per player. Only after the hook's damage landed, so PvP, regions and parties without friendly
  fire are respected. The bleed is ValhallaMMO's `Bleeder` when it runs (reflection; `softdepend: [ValhallaMMO]`), otherwise a hit of
  the bleed damage every 2s. Limits in `SerratedHook` (at most 20s, 4 damage, +50 %; cooldown at least 1s).
- **Why:** User, 2026-12-22: the hook's alternative upgrade to the Snatcher Line should buff the grab.
- **Files:** `src/main/java/io/terslenk/grapple/item/SerratedHook.java`, `src/main/java/io/terslenk/grapple/hook/SerratedEffects.java`, `src/main/java/io/terslenk/grapple/hook/EntityHookHandler.java`, `src/main/java/io/terslenk/grapple/GrapplePlugin.java`, `src/main/resources/plugin.yml`, `src/test/java/io/terslenk/grapple/item/SerratedHookTest.java`, `README.md`, `build.gradle.kts`, `CLAUDE.md`
- **Since:** 1.3.0 (built as 1.3.0-fishing.2)
- **Status:** active (live since 1.3.0)
- **When updating:** Keep the key names (ValhallaMMO's fishing content writes them, gear `serrated_hook`).

## C12: No grappling where assisted movement is denied

- **What:** While a player has the metadata `assisted-movement-denied`, their hook doesn't fire ("You can't grapple here."), a hook in
  flight doesn't attach and a rope they are on is cut. MovementGuard sets it in WorldGuard regions with `assisted-movement: deny`.
- **Why:** User, 2027-01-01: a region flag against assisted movement. MovementGuard alone can hold back the pull, but the rope would stay
  and keep protecting from fall damage.
- **Files:** `src/main/java/io/terslenk/grapple/hook/HookManager.java`, `src/main/java/io/terslenk/grapple/hook/HookLauncher.java`, `README.md`, `build.gradle.kts`
- **Since:** 1.4.0
- **Status:** active
- **When updating:** Keep the metadata name the same as in MovementGuard's `Guard.METADATA`.

## Updates from the author

| Date | Author's version | Our version | Notes |
| :--- | :--- | :--- | :--- |
| 2026-11-18 | 0.0 | 1.0.0 | Starting point (585ee6e) |
