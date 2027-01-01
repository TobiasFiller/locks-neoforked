# Locks Mod 1.21.1 - Known Issues

## Local Sound Range (new in 1.8.4)

Lock sounds were reported as audible across the server, including pin attempts and rattles from locks the listener was nowhere near. In 1.21.1 `SoundEvent.createVariableRangeEvent` is the legacy range system: `ServerLevel#playSeededSound` uses `sound.getRange(volume)`, which is `16 * volume` for volume > 1 and `16` otherwise, and `PlayerList#broadcast` sends the packet only to players of the same dimension inside that sphere. The client side then applies `SimpleSoundInstance`'s `LINEAR` attenuation with `attenuation_distance` from `sounds.json`, which defaults to `16` — so with volume 1.0 the OpenAL reference distance equals the broadcast radius and the sound plays at **full volume everywhere it is sent**, then cuts off abruptly. Any mod or config that raises playback volume widens the legacy radius too.

**How it works:** `LocksSoundEvents#add` now registers every sound with `SoundEvent.createFixedRangeEvent(loc, LOCK_SOUND_RANGE)` where `LOCK_SOUND_RANGE = 8f`, so the server's radius is pinned at 8 blocks regardless of volume. Every entry in `assets/locks/sounds.json` sets `"attenuation_distance": 4`, giving a linear gain of `4 / distance` from 4 to 8 blocks so sounds fade out before the packet stops. The picker is always within interaction reach (< 5 blocks), so the lock, pin and unlock sounds remain clearly audible to the player operating the lock.

## Port-Specific Notes

1. **Refmap warning in dev**: `locks.mixins.json` declares `"refmap": "locks.refmap.json"`, and Mixin logs `Reference map 'locks.refmap.json' for locks.mixins.json could not be read`. The annotation processor does not emit the file and it is **not** in the production JAR either — this warning is therefore expected in both dev and production. It is harmless, not dev-only: NeoForge 1.21.1 resolves mixin targets against the same official (Mojang) names the code is compiled with, so no remapping layer is required and the mixins apply directly (confirmed by locked chests generating correctly). Cosmetic only; no fix needed.

2. **Worldgen datapack folder is NeoForge-specific**: `locks:lock_chests` is wired in through `data/locks/neoforge/biome_modifier/*.json`. Note the layout — `neoforge` is a folder **inside** the `locks` namespace, not the namespace itself. NeoForge resolves these via `listResources("neoforge/biome_modifier")`, which internally builds `<namespace>/<path>`; a file at `data/neoforge/biome_modifier/` parses fine but is never listed, so the feature is silently never invoked. There is no error, no log line and no crash — the registry just comes up empty. Worth remembering before adding more worldgen JSON, since a misplaced file is completely silent.

3. **Vanilla has no `add_features` in 1.21.1**: the biome modifier type is `neoforge:add_features` with fields `biomes` / `features` / `step`. Vanilla's `minecraft:add_features` only exists from 1.21.2 onwards, so a datapack copied from a newer version fails to parse here.

4. **Loot tables moved to a singular directory in 1.21**: vanilla resources live under `loot_table/`, not `loot_tables/`. Fixed in `LootValueCalculator` for 1.8.0 (it reported `0 chest loot tables` and silently disabled loot-scaled tiers). Note the two are deliberately different: Locks' **own** injections still read from `locks:loot_tables/inject/` with the plural, because that is our directory and not vanilla's. Do not "fix" it to match.

5. **A silent failure mode worth guarding against generally**: both bugs above (a misplaced worldgen folder, a renamed resource directory) produce no exception, no crash and no error log — the lookup simply finds nothing and the feature quietly stops running. The 1.8.0 fix for loot tables adds an explicit warning on a zero-count precompute for exactly this reason. When adding worldgen or loot JSON, confirm the feature actually *did* something rather than trusting that it loaded.

## Wind Charge Trigger Protection (new in 1.8.4)

Throwing a wind charge at a locked door used to open it while the lock stayed locked. Wind charges explode with `Level.ExplosionInteraction.TRIGGER` → `Explosion.BlockInteraction.TRIGGER_BLOCK`, whose `finalizeExplosion` calls `BlockState#onExplosionHit` on every position in `toBlow`; vanilla `DoorBlock`, `TrapDoorBlock`, `FenceGateBlock`, `ButtonBlock`, `LeverBlock`, `BellBlock` and `AbstractCandleBlock` all toggle their state there when `explosion.canTriggerBlocks()` is true. That path never calls `DoorBlock#setOpen` (the villager/AI guard) and never consults the explosion damage calculator (so `ExplosionDamageCalculatorMixin`'s resistance boost does nothing for it either).

**How it works:** `mixin/ExplosionMixin` injects at HEAD of `Explosion#finalizeExplosion(Z)` (`remap = false`), and when `canTriggerBlocks()` is true on the server removes every locked position from `getToBlow()` via `LocksUtil.locked`. That is the single choke point for wind-charge-triggered blocks, including modded ones. Filtering before vanilla iterates `toBlow` also strips locked positions from the `ClientboundExplodePacket`'s `toBlow` list, so the client does not play block-break visuals on them. TNT, creepers and other breaking explosions use a different `BlockInteraction` and are untouched.

**Verified:** `./gradlew test build` clean; dev client boots to the title screen and a dedicated server reaches `Done`, both with `Mixing ExplosionMixin from locks.mixins.json into net.minecraft.world.level.Explosion` and no mixin error (under `defaultRequire: 1` a bad target would abort loading). **In-game confirmed:** a wind charge hitting a locked door leaves it closed and the lock locked; the double-door case, the other blocks a wind charge can trigger, and the unlocked-door / TNT counter-tests are confirmed in game as well (see the door list in the QA script below).

## Combining Worn Lock Picks (new in 1.8.4)

A lock pick stores its wear in custom data (`LockPickItem#getPickDamage`) rather than in vanilla `ItemStack` damage, so vanilla's `RepairItemRecipe` and the grindstone never saw a worn pick as damaged and refused to combine it. A worn pick could only be used until it broke.

**How it works:** `recipe/LockPickRepairRecipe` (serializer `locks:crafting_lock_pick_repair`, a `CustomRecipe` modelled on vanilla's repair recipe) combines two worn picks of the same item placed anywhere in a crafting grid. `LocksForgeEvents#onGrindstonePlace` / `#onGrindstoneTake` do the same on the grindstone, to which `LockPickItem#canGrindstoneRepair` now admits worn picks. `LockPickItem#canCombine` requires the same item and wear on both sides, as vanilla tool repair does, and deliberately ignores stack counts, so a stack of worn picks is combined one pair at a time; the grindstone take removes exactly one pick from each side. `util/LockPickRepair#combineDamage` is the vanilla tool-repair formula — the remaining durability of both picks plus a 5% bonus of the maximum, capped at the maximum — kept free of `ItemStack` so it is unit-tested in `LockPickRepairTest`. The combined pick keeps the curses of both picks and loses every other enchantment, as on a grindstone; other data of the first pick, such as a custom name, is preserved.

**Verified:** `LockPickRepairTest` covers the durability arithmetic. **In-game confirmed** for 1.8.4: worn picks combine as described. Two details were not recorded as tested separately:
- [ ] Combining out of a stack of worn picks, one pair at a time, in the crafting grid and on the grindstone
- [ ] The combined pick keeps curses from both picks and has no other enchantments left

## Advancements & Statistics (new in 1.8.1)

Two advancements ship with the mod: `locks:lockpicking/first_lock` (1 lock) and `locks:lockpicking/master_lockpicker` (100 locks, challenge frame). Both are driven by a custom criterion trigger, `locks:lock_picked`, registered in `common/init/LocksCriteria`; the trigger carries the player's lifetime `locks:locks_picked` stat so the `min` field in the advancement JSON decides the threshold instead of duplicating the counting in Java.

**Where the count comes from:** `LocksCriteria#onLockPicked` awards the stat and then triggers the criterion. It is invoked from the two server-side unlock paths that represent picking — `LockPickingContainer#commitUnlock` (physical and itemless minigame) and the Auto-Pick branch in `LocksForgeEvents`. Key, key ring, Master Key and Awareness unlocks deliberately do not count: they are not picking.

**Existing worlds:** the counter is a normal stat, so it starts at 0 on the first join after the update. Prior picks were never recorded and are not backfilled; Master Lockpicker therefore needs 100 fresh picks.

**Note on the advancement tab:** `first_lock` is the root advancement, so the tab in the advancements screen is titled after it ("First Pick" / "Erster Dietrich") rather than "Locks". Add a separate root advancement with a `background` if a dedicated Locks tab is wanted.

**Verified:** `gradlew build` and the JUnit suite pass; both advancement JSONs, the trigger codec and the `locks:locks_picked` custom stat are present in the 1.8.1 JAR. The in-game behavior is manual and listed in the Still Needs Testing list below.

## German Translation (new in 1.8.1)

`assets/locks/lang/de_de.json` covers every key in `en_us.json` (83/83 at the time of writing), including the advancement and statistic keys added in this release, all item and mechanism names, the twelve enchantments and their `.desc` entries, the two death messages, the lock-picking GUI, status/tooltip strings and sound subtitles.

**Verified:** the key sets are identical, every placeholder (`%1$s`, `%2$s`, `%s`) and the `` `ESC` `` hint match the English file, and the JSON parses. The file is UTF-8 without a BOM and is packaged verbatim in the JAR (hash matches the source). In-game rendering is manual and listed below.

## Lock Pick Durability (new in 1.7.3)

Lock picks are damageable items with a per-tier durability pool, and a wrong pin spends a fixed amount of
that pool decided by the **lock** being picked (`pick_wear`). A pick breaks only when the pool reaches
zero. This replaced the 1.7.2 roll in `LockPickingContainer#tryBreakPick`, where a losing
`random.nextFloat()` deleted the whole item — a wood pick (strength 0.2) died to 80% of far misses.

**Where the numbers live:** `pick_wear` on `LockStats` and `durability` on `LockPickStats`, both in
`common/init/LockTypeRegistry`, both flowing through the existing JAR JSON to config-folder JSON to TOML
to datapack override pipeline. The arithmetic is in `common/container/LockPickWearPolicy#wearFor`, a pure
static covered by 10 unit tests.

**Durability is fixed at registration and nothing later can move it.** `Item.Properties.durability(n)` is
read when `LocksItems.register()` builds the properties, which happens during mod construction — before
the TOML config is loaded and long before any datapack. So a `durability` key in a datapack
`lockpick_stat_overrides` file is ignored (with a warning), and there is deliberately no
`Lockpick Durability` TOML entry to match the `Lockpick Strength` ones. `config/locks/lockpick_types/`
*is* read before registration and does work. A lock's `pick_wear`, by contrast, is read fresh on every
wrong pin, so both the TOML entry and the datapack override work normally.

**"Did it break?" is read, never predicted.** `LockPickItem#damagePick` applies wear to one singleton and
reports the result observed from `hurtAndBreak`. Predicting the break from `damage + wear >= maxDamage`
looks equivalent and is not: `ItemStack#hurt` lets Unbreaking silently swallow part or all of the damage,
and `hurtAndBreak` is a no-op in creative. A prediction would report `PinOutcome.PICK_BROKE` — resetting
pin progress and firing Shocking — for a pick that is still usable.

**No protocol bump.** `TryPinResultPacket` carries `(correct, reset)`. A worn-but-alive pick is
`WRONG_CONTINUE`, which already sends `reset=false`, so the client leaves the pick sprite intact; only a
real break sends `reset=true` and plays the snap animation. `PROTOCOL_VERSION` stays `3`.

**Stacking with per-pick durability.** `durability(n)` normally forces a max stack size of 1, but
`LockPickItem#getMaxStackSize(ItemStack)` restores 64 through Forge's stack-sensitive hook. Pristine picks
merge normally. When wear actually lands on a multi-pick stack, one singleton becomes the held worn pick
and the pristine remainder returns to inventory; with a completely full inventory, the remainder is
dropped rather than deleted. If the active pick breaks, only one count is removed. This split matters
because damage is stack NBT: leaving a worn multi-item stack intact would duplicate its damage when split.
Recipes, trades, loot, and existing saves retain their pre-durability counts.
Anvil book-enchanting is refused on a stack: the anvil never consults `isEnchantable`, and its result
copies the whole left input, so one book would otherwise enchant all 64 picks. `isBookEnchantable`
blanks the result slot for any pick stack above one; a single pick enchants, repairs and renames as before.

**Deliberate behaviour changes:** a third-party item in the `locks:lock_picks` tag that is not damageable
is now unbreakable rather than consumed, and a definition with `"durability": 0` registers an unbreakable,
still-stackable pick on purpose. `strength` no longer influences breakage, only the Complexity gate.

**Verified:** 10 new pure-logic tests (71 in the suite overall), `compileJava`, `compileTestJava` and
`test` all clean. Everything in-game is manual and is listed in the 1.7.3 script below.

## 1.7.3 Manual QA Script (NOT YET RUN)

Durability, wear rates, trades, recipes and loot all need a live client — none of it is reachable from
the unit tests, which may not touch `ItemStack`, config values, tags or `Level`.

- [ ] Every lock pick tier shows a durability bar in the inventory, and F3+H reports the value from its JSON (wood 32 … netherite 768).
- [ ] Miss one pin on a wood lock and on an iron lock with the same iron pick: the iron lock costs 3× the durability.
- [ ] A fresh wood pick survives exactly 32 far misses on a wood lock and breaks on the 33rd. Run this twice — the whole point of the release is that it is the same number every time.
- [ ] On the breaking miss: the pick-snap animation plays, pin progress resets, and a replacement pick from the inventory is pulled into the hand.
- [ ] On a non-breaking miss: the pick sprite stays intact, `pin.fail` plays, and solved pins are **not** reset.
- [ ] A guess off by exactly one pin costs about a third of a far miss, and never zero (check on a wood lock, where 1 × 0.33 must still cost 1).
- [ ] Finesse III visibly reduces wear; Sturdy III on the lock visibly raises it; Last Catch occasionally costs nothing; Shocking fires only on the actual break.
- [ ] Mending repairs a worn pick; Unbreaking III applied at an anvil makes a pick last measurably longer.
- [ ] With `Netherite Lockpick Unbreakable = true`, a netherite pick takes no wear at all.
- [ ] Craft and trade picks that yield 2, and open a dungeon chest whose pool rolls 2–4 picks — pristine picks must merge into normal stacks.
- [ ] Miss with a stack of picks: exactly one worn singleton stays in hand and the pristine remainder returns to inventory. Repeat with a full inventory and confirm the remainder drops nearby rather than disappearing.
- [ ] Put a stack of picks and an enchanted book in an anvil: the result slot stays empty. A single pick still takes the book normally, and repairing or renaming a single pick is unchanged.
- [ ] Itemless picking is untouched: with `Allow Itemless Lock Picking = true`, an empty-handed miss still resets progress and spends no durability anywhere.
- [ ] Set `Pick Wear` for wood locks in `locks-common.toml`, and `pick_wear` in a datapack `lock_stat_overrides` file; `/reload` and confirm both take effect.
- [ ] Set `durability` in `config/locks/lockpick_types/wood_lock_pick.json`, restart, and confirm the item's max damage changed. Then put `durability` in a datapack `lockpick_stat_overrides` file and confirm it is ignored with a warning in the log.
- [ ] Load a 1.7.2 save holding a stack of 5 wood picks: it remains a valid stack and takes wear from only one pick.
- [ ] A lock placed before 1.7.3 wears picks at its tier's rate (the lock's stored ItemStack still identifies its tier).

## Awareness Owner Lockout (fixed in 1.7.2)

An Awareness lock used to make its block permanently unusable for the player who placed it: the LOCKED interaction path denies and cancels the click unconditionally before any authorization branch runs, and the UNLOCKED path's Awareness branch checked only the lock's enchantment and owner UUID — not the held item, not aim, not sneaking — so it fired on every click and re-locked immediately. The chest GUI could never open, and because that branch set `relocked` it also returned before the lock-removal branch, so the lock could not be taken off.

**The general shape:** this is what happens to any credential the player cannot put away. A held key escapes because both toggle branches gate on the held stack — stow it and the block behaves normally. Awareness has no off switch at all, so any design where it claims every right-click leaves no click that opens the block.

**An aim gate cannot fix it, and this was verified rather than assumed.** For a vanilla chest, `Lockable.State` places the lock model's clickable box (after `inflate(1/32)`) at x ∈ [0.344, 0.656], y ∈ [0.219, 0.656], against a front face spanning [0.0625, 0.9375] × [0, 0.875] — centred on the face, covering about 36% × 50% of it. "Aim at the padlock" and "aim at the chest" are the same crosshair position, so gating a lock action on aim reintroduces the lockout for the most common way to click a chest. **Do not add aim-based lock gestures.** Sneak is the only unambiguous modifier.

**Resolution:** an Awareness lock does not apply to its owner. An ordinary click passes straight through to the block and never touches lock state; sneak + right-click with an empty hand unlocks; the existing sneak-with-an-empty-hand removal gesture then takes the open lock off. The rules live in `common/util/PassiveLockPolicy` as plain booleans and are unit-tested, including a regression test asserting that no combination of inputs leaves an owner with no click that reaches their own block. Handing the click back is done with `setUseBlock(DEFAULT)` while `setUseItem` stays `DENY`, so the block opens but the held item can never be placed or consumed; it is gated on every locked lockable at the position being the owner's own, since the container GUI is otherwise protected solely by this handler denying the click.

**Deliberate consequence:** an owner who opens their own Awareness-locked **door** leaves it physically open while the lock still reports locked, so a villager can path through the open doorway until it closes. The "locked implies closed" invariant is enforced on transitions *to* locked, not continuously, and a player opening their own door is not a transition. No worse than any door left open, and better than the alternative reading, where the door would be left unlocked as well.

**Verified:** 8 pure-logic policy tests (61 in the suite overall), `clean build` clean. In-game behaviour is manual and is listed in the 1.7.2 script below.

## Villager-Proof Doors (new in 1.7.2)

Locked doors are now guarded at `DoorBlock#setOpen`, the method every non-player door opener funnels through — the villager Brain behavior, the legacy `DoorInteractGoal`, raider goals, and modded AI driving a vanilla or subclassed `DoorBlock`.

**How it works:** `mixin/DoorBlockMixin` injects at HEAD, cancels when `open == true` and `LocksUtil.locked(world, pos)` reports locked, and does nothing else — no sound, no game event, no AI-memory or navigation mutation, because AI retries constantly. It runs server-side only: on the client `LocksUtil.locked` reads the lockable mirror, which can legitimately be stale, and `setOpen` has no vanilla client callers anyway. It reuses the existing non-forcing chunk lookup, so it adds no `getChunk`/`getChunkAt` call.

**Why not the player path:** `DoorBlock#use` does its own `state.cycle(OPEN)` and never calls `setOpen`, so the mixin and the existing `LocksForgeEvents#onRightClick` denial cannot overlap or double-fire.

**The closed-door invariant:** blocking future opens is not enough if the door was already open. `LocksUtil.setLocked` closes any open door inside the lockable's box before flipping the lock, and every transition — held key, key ring, Curios ring, Master Key, Awareness, Auto-Pick, completed minigame — routes through it. `LocksUtil.closeDoors` runs on *every* lock-to-locked request rather than only on a state change, because `Lock#setLocked` is idempotent and would otherwise skip a door under an already-locked lock. It guards each position with `hasChunkAt` first, since `Level#getBlockState` force-loads.

**Scope, verified not guessed:** `TrapDoorBlock` and `FenceGateBlock` have no entity-facing open method in 1.21.1 — their only non-wind-charge writers of OPEN are `use` (players, already covered) and `neighborChanged` (redstone, already covered by `LevelMixin`). They do toggle on wind-charge explosions via `onExplosionHit`, which is covered separately by `ExplosionMixin` (see "Wind Charge Trigger Protection" above). No AI bypass exists for them, so no extra mixin was added; a speculative one would be dead code plus an injection-failure risk under `defaultRequire: 1`.

**Known gap (pre-existing, not fixed in 1.7.2):** mobs that *break* doors, such as zombies via `BreakDoorGoal`, are not stopped by `Protect Lockables` — that protection hangs off `BlockEvent.BreakEvent`, a player-only event. "Villager-proof" should not be read as "zombie-proof".

**Verified:** `./gradlew test` (53 tests pass), `clean build` / `runData` clean, and the mixin annotation processor resolves `setOpen` to `m_153165_` in the refmap. Dev **client boots to the title screen** and a **dedicated server reaches `Done`**, both with no mixin apply error — under `injectors.defaultRequire: 1` a mis-targeted `DoorBlockMixin` would abort loading, so this is what proves the guard is live. In-game door *behavior* is in the manual matrix below and **has not been run yet**.

## Optional Itemless Lock Picking (new in 1.7.2)

Server option **Allow Itemless Lock Picking**, default `false`. When on, an empty main hand opens the normal pin minigame with no lock pick.

**How it works:** the server decides a `LockPickingMode` (`ITEM_BACKED` / `ITEMLESS`) once, at menu-open time, and writes it into the menu's extra data as a bounded byte purely so the client can draw the right tool and pick the right failure animation. It is never re-derived from the held stack on either side, so swapping a pick for air mid-session cannot flip modes. Decoding clamps an unknown value to `ITEM_BACKED`, the restrictive mode, rather than indexing the enum unchecked.

**Where the rules live:** `common/container/LockPickingPolicy` — plain booleans, no game state, unit-tested. `LockPickingContainer#canAttempt` and the interaction handler gather world state and delegate. `stillValid` and `TryPinPacket` share that one gate, so a pin can never be accepted under conditions that would have closed the screen.

**Itemless semantics:** never rolls the break chance (so no durability loss, no break event, no replacement-pick scan, and no stat helper ever sees an empty stack), never rolls Auto-Pick, ignores Complexity and every pick-side enchantment, and resets all solved pins on a wrong pin. Quiet Hand needs no special case — an empty hand yields enchantment level 0, which already means full volume. Shocking `PICK_BREAK` cannot fire; the opt-in `WRONG_PIN` trigger still can.

**Interaction precedence:** physical pick, then Master Key, matching held key, held key ring, Awareness owner, Curios key ring, then itemless, then the normal denial. A player who can simply open the lock is never pushed into the minigame. There is no clash with the sneak + empty-hand lock removal gesture: that path is only reachable when every lockable at the position is already unlocked, and itemless only runs while one is locked.

**Protocol:** `LocksNetwork.PROTOCOL_VERSION` moved `2` → `3`. Both acceptors are exact-match, so a mixed 1.7.1/1.7.2 connection is refused at the channel handshake before any menu bytes are decoded.

**Reach check (intentional deviation):** session validity now also requires normal container reach (`distanceToSqr <= 64`) and a non-spectator player, **for physical picking too**. 1.7.1 let a player keep the minigame open from any distance through a wall. This is the only intentional change to physical-pick behavior in the release.

**Verified:** 16 pure-logic tests over mode selection, session validity, pin outcomes and the wire codec. A dedicated-server boot generates `world/serverconfig/locks-server.toml` containing `"Allow Itemless Lock Picking" = false` with its full comment block, and loads no client-only class. All in-game *behavior* is manual and **has not been run yet**.

## Key Pairing (new in 1.7.2)

**Root cause of the reported failure:** locks and keys get their `Id` during a server-side inventory tick, and the recipe required that tag to already be present. A lock that went creative menu → cursor → crafting grid never ticked in an inventory, so it had no `Id` and the recipe silently refused it. `LockingItem#onCraftedBy` now stamps the id at craft time, `inventoryTick` remains the backstop for `/give`, loot and third-party paths, and `KeyRecipe#assemble` assigns one server-side if it is still missing.

**Correction to the 1.7.2 spec:** the spec attributed the failure to `canCraftInDimensions` returning `x >= 3 && y >= 3`, blocking the 2×2 grid. That is wrong. `CustomRecipe#isSpecial()` returns `true`, so `locks:crafting_key` never enters the recipe book, and `RecipeManager#getRecipeFor` filters purely on `matches(...)` — nothing in vanilla consults `canCraftInDimensions` for this recipe. **Pairing in the 2×2 grid already worked in 1.7.1.** The bound was corrected to `x * y >= 2` for honesty, but it changes no behavior and must not be advertised as a fix.

**Source validation:** `common/recipe/KeyPairing` classifies each slot as EMPTY / BLANK / SOURCE / INVALID. Exclusions (Master Key, Key Ring, lock picks) are checked *before* the tag lookup, so a datapack adding the master key to `locks:keys` cannot turn it into a pairing source. The pure `isValidLayout` rule — exactly one source, exactly one blank, nothing else — is unit-tested.

**Security model unchanged:** you pair from an unplaced lock item or an existing paired key. A blank still cannot copy a placed lock; right-clicking one with a blank shows an instructional message and mutates nothing. The Key Blank tooltip never reveals an ID and stays correct with `Hide Lock ID` enabled.

**Implementation note:** `KeyBlankItem` extends `Item`, deliberately **not** `LockingItem`. `LockingItem` forces `stacksTo(1)` and stamps an `Id` every inventory tick — either would break blanks, and the stack-size change would silently truncate the stacks of blanks in existing worlds.

**Verified:** 9 pure-logic layout tests. All in-game crafting behavior is manual and **has not been run yet**.

## 1.7.2 Manual QA Script (NOT YET RUN)

None of the following has been executed. Run before release and tick individually.

**Awareness owner (the 1.7.2 lockout fix)**
- [ ] Awareness lock on a chest, empty hand, crosshair on the chest centre → one click opens the chest, and the lock still reads locked *(the reported bug)*
- [ ] Same holding a torch, not sneaking → chest opens, torch not placed
- [ ] Sneak + right-click the locked lock with an empty hand → lock opens, chest does **not** open
- [ ] Sneak + empty hand on the now-unlocked lock → lock drops as an item; place it back → locked again
- [ ] Sneak + torch beside your own locked chest → chest is not unlocked
- [ ] Break your own Awareness-locked chest in survival → allowed
- [ ] Door: one click opens it; sneak + empty hand unlocks it; villagers still cannot open it while it is locked and closed
- [ ] Your lock **plus a stranger's locked lock** on one chest → your click does not open it, and sneaking opens only yours
- [ ] Second player without Awareness → rattle, shock and minigame all unchanged
- [ ] `Enable Awareness = false` → owner treated as a stranger throughout
- [ ] Worn Curios key ring + sneak + empty hand on an unlocked lock → the lock is removed, not re-locked

**Doors**
- [ ] Villager cannot open a locked oak door; place a villager, a POI and a locked door between them and let it run — the door never reaches `OPEN=true`, no sound spam, tick time stable
- [ ] The same villager opens the door once the lock is unlocked
- [ ] A villager may still *close* a locked open door
- [ ] Re-locking an open door closes it; placing a lock on an open door closes it
- [ ] Double doors and locks spanning both halves are protected on every leaf
- [ ] Redstone still cannot open a locked door, and works again after unlock
- [ ] An ordinary unprotected door behaves exactly as vanilla
- [ ] A modded `DoorBlock` subclass using `setOpen` is protected
- [ ] Trapdoors and fence gates behave as vanilla (no regression from the door work)
- [x] Wind charge at a locked door → door stays closed and lock stays locked *(in-game confirmed)*
- [x] Same on a double door (both halves); unlock and throw again → door opens *(in-game confirmed)*
- [x] Wind charge at a locked trapdoor, fence gate, button, lever, bell and candle → none of them activates while locked, all work again after unlock *(in-game confirmed)*
- [x] Wind charge near an unlocked door, and TNT/creeper near a locked door → normal vanilla behavior (no over-broad suppression) *(in-game confirmed)*

**Itemless picking**
- [x] Generated server config contains `Allow Itemless Lock Picking = false` (verified on a fresh dedicated-server boot)
- [ ] An existing 1.7.1 world whose config lacks the key keeps physical-pick-only behavior
- [ ] Empty main hand opens the minigame only when enabled; an arbitrary held item never does
- [ ] A matching Curios ring, key ring, held key, Master Key and Awareness ownership all still take precedence over itemless
- [ ] No item is consumed, damaged, created or moved by an itemless attempt
- [ ] Maximum Complexity cannot block itemless access
- [ ] A wrong itemless pin resets progress with the **intact** tool animation, not the split-pick break
- [ ] Completion unlocks once and resolves loot once, **and the unlock sound is audible to the picker** (`removed()` became server-only; the sound must be broadcast with a null player or the picker is excluded)
- [ ] Closing the screen early leaves the lock locked
- [ ] Itemless failure never fires Shocking `PICK_BREAK`; it does fire `WRONG_PIN` when that trigger is enabled
- [ ] Walking out of reach, changing dimension, going spectator, filling the recorded hand, removing the lock, or toggling the config mid-session all invalidate the session
- [ ] A dedicated server rejects malformed or stale pin packets without crashing or mutating state
- [ ] A 1.7.1 client is refused by a 1.7.2 server with a clear protocol message, and vice versa

**Physical-pick regression**
- [ ] Every built-in and data-driven pick opens its normal GUI texture
- [ ] Complexity and Attunement thresholds unchanged; Sturdy, Finesse and Last Catch break maths unchanged
- [ ] Quiet Hand and Grounded unchanged; Auto-Pick stays physical-only at its old probability
- [ ] Broken-pick replacement still selects a valid inventory pick
- [ ] Netherite durability and the unbreakable config still correct
- [ ] Lock-picking GUI still renders correctly with ImmediatelyFast

**Key pairing**
- [ ] Lock + Key Blank pairs in the 2×2 inventory grid and in a crafting table
- [ ] The source lock returns unchanged with all NBT and enchantments; the key ID matches
- [ ] A paired key + blank duplicates correctly and preserves the source key
- [ ] Exactly one blank is consumed per output, including shift-crafting a stack
- [ ] Two blanks, two sources, and any extra unrelated item are all rejected
- [ ] An unrelated mod item carrying an `Id` NBT field is rejected; Master Key, Key Ring and lock picks cannot act as the source
- [ ] A lock dragged straight from the creative menu into the grid pairs on the first try, and source and output end with the same server ID
- [ ] `Hide Lock ID = true` hides the numeric ID but keeps the Key Blank instructions
- [ ] Right-clicking a placed lock with a blank shows the pairing hint and alters neither the stack nor the lock

**Persistence and compatibility**
- [ ] Locks and keys created in 1.7.1 still match in 1.7.2
- [ ] Lock state persists across chunk unload, restart, and adjacent-chunk load order
- [ ] C2ME smoke test: no hang, no off-thread mutation, no new blocking chunk fetch in door or picking validation
- [ ] Carry On retains lock state and door protection after a move
- [ ] Hopper, furnace, chest capability, piston, explosion and break protections unchanged
- [ ] Clean boot with Curios absent, and a clean build and boot with the Carry On jar absent

**JAR inspection** — all verified on the 1.7.2 build
- [x] Filename and embedded `mods.toml` both report 1.7.2
- [x] `locks.refmap.json` present; packaged `locks.mixins.json` lists `DoorBlockMixin` (15 common + 1 client)
- [x] All new translation keys present; `data/locks/recipes/key.json` still points at `locks:crafting_key`
- [x] No client-only class loaded by the dedicated server (server log clean of `NoClassDefFoundError` / `net.minecraft.client`; the only client references in common code remain the pre-existing ones inside `@OnlyIn(Dist.CLIENT)` methods)

## Steel is external (rewritten in 1.8.0)

The native steel material — `steel_ingot`, `steel_nugget`, `steel_ore`, `deepslate_steel_ore`, its ore generation and the whole `common/steel` detection policy — has been **removed**. Locks no longer ships, generates or produces any steel; the steel tier is whatever your pack's steel mod provides.

**How it works now:** nothing. The steel recipes (`steel_lock`, `steel_lock_mechanism`, `steel_lock_pick`) draw from the standard `c:ingots/steel` / `c:nuggets/steel` tags and carry a stock `neoforge:not` + `neoforge:tag_empty` condition. If no mod populates `c:ingots/steel`, those recipes are never loaded — the steel tier is simply absent rather than showing up as an uncraftable recipe with a missing ingredient.

**The steel tier gates nothing, and is craft-only.** `gold_lock` and `diamond_lock` use `locks:iron_lock_mechanism` as their only mechanism ingredient (the old `gold_lock_from_iron` / `diamond_lock_from_iron` fallback pair is gone — the steel-based variant no longer exists), so the rest of the progression never needs steel. The steel lock is absent from the default `Generated Locks` / `Loot Value Tiers` config lists, is hard-gated at generation time by the `locks:steel_provider_locks` item tag, has been stripped from every bundled chest injection in `loot_tables/inject/chests/`, and is not sold by any villager or wandering trader. The wandering trader's *Enable Wandering Trader Lock Mechanism Trades* config option was removed with its only entry, the steel mechanism.

**Modpack authors:** if your steel mod does not tag its steel into `c:ingots/steel` / `c:nuggets/steel`, add a datapack tag entry — Locks hardcodes no specific mod's item.

**Migration note for existing worlds:** placed `locks:steel_ore` / `locks:deepslate_steel_ore` blocks and existing `locks:steel_ingot` / `locks:steel_nugget` stacks from a ≤1.7.x save become unknown entries. If you relied on them, add a datapack (or a small shim mod) restoring those IDs and their tag membership.

## Lock Pick Enchantments (new in 1.7.0)

Five lock-pick-side enchantments in a new `LOCK_PICK` enchantment category, complementing the seven lock-side enchantments and providing counterplay ("locks define resistance, lock picks define technique"). Each is config-gated (enable toggle + tunable values under the `Enchantments` → `Lock Pick` section) and, when disabled, restores the exact prior behavior.

- **Finesse** (RARE, max III) — reduces break chance by boosting effective pick strength in the break roll only (+15%/level default). Never affects Complexity/`canPick`; keeps ≥5% break chance so a pick can't become unbreakable via Finesse. Counters Sturdy. Incompatible with Last Catch.
- **Attunement** (VERY_RARE, max II) — increases effective pick strength against Complex locks inside `canPick` only (+0.10/level). Counters Complexity.
- **Grounded** (RARE, max III) — reduces Shocking-lock damage while a pick is held in either hand (−20%/level, max level across both hands), floored at 0. Counters Shocking.
- **Quiet Hand** (UNCOMMON, max I) — lowers the wrong-pin sound volume (1.0 → 0.25 default); correct-pin sound unchanged.
- **Last Catch** (VERY_RARE, max I) — ~20% chance to cancel a break that would otherwise occur. Incompatible with Finesse.

**Data-driven enchantability:** lock picks are now enchantable at the enchanting table; per-pick enchantability comes from an optional `enchantment_value` field in `data/locks/lockpick_types/*.json` (wood 5, copper 7, iron 10, steel 12, gold 22, diamond 10, netherite 15). Picks with no entry default to 0 (not table-enchantable) and are unaffected.

Verified in the headless build: `./gradlew compileJava`/`build` clean, `runData` boots (registries + config spec build) without error, all JSON valid. In-game behavior is in the Still Needs Testing list below.

## Carry On Compatibility (new in 1.6.4)

Locks are moved together with the block when it is picked up and placed with [Carry On](https://www.curseforge.com/minecraft/mc-mods/carry-on). Server-authoritative; optional (only active when `carryon` is installed) and gated by an `IMixinConfigPlugin`.

**How it works:** three thin mixins into Carry On (`PickupHandler`, `CarryOnData`, `PlacementHandler`) delegate to `common/compat/CarryOnCompat` + `CarriedLockTransfer`. On pickup the intersecting `Lockable`s are serialized into the block entity's Forge persistent data (which rides inside Carry On's own carried `"tile"` NBT) and removed from the world; on placement they are offset to the new position and re-registered via `LockableHandler.add`, preserving lock id, `Lock` combo, locked state, enchantments, Awareness owner, and key/keyring/masterkey compatibility. No new storage — the canonical store stays the per-chunk `LockableStorage` + per-level `LockableHandler`.

**Config:** `[Compatibility.CarryOn]` in the server config — master toggle, allow/deny carrying locked blocks, optional authorization requirement (default off: anyone can carry, the lock just moves), deny partial multi-block pickup (default on), and transfer logging.

**Building:** requires `libs/carryon-forge-1.21.1-2.2.2.jar` (gitignored, like `respawningstructures`) on the compile classpath for the mixins. If the jar is absent the build automatically skips the compat (sources/config/mixin wiring excluded) and the mod builds normally.

Manual QA (needs a world with Locks + Carry On; not runnable in the headless build env):

- [ ] Lock a single chest → Carry On it → place elsewhere → lock is visible, locked, pickable, key-compatible; no ghost lock at old pos; no duplicate at new pos
- [ ] Unlocked locked-chest carried and placed, then re-locked with the same key
- [ ] With `Require Authorization` on: no matching key/ring/masterkey/owner in inventory → pickup denied, lock intact
- [ ] Awareness lock → only the owner can carry (auth on)
- [ ] Key ring and Curios key ring authorize (auth on)
- [ ] Carry across chunk borders / dimensions → all affected chunks save
- [ ] Server restart after moving → lock persists
- [ ] Death/drop while carrying (`placeCarried`) → lock restored at drop pos
- [ ] Locked double chest → pickup denied safely (partial multi-block), original lock intact
- [ ] After move: hopper extraction, redstone/open interaction, explosion resistance, break protection all honor the restored lock
- [ ] With Carry On **not** installed → existing Locks behavior unchanged (mixins inert)
- [ ] With C2ME installed → no blocking chunk fetch regressions during carry/place

## Resolved Compatibility Issues

- **Locks saved in structure templates never generated** *(fixed in 1.8.4)*: Reported as *"I'm adding locks to structure chests (not loot chests), but when I let them generate naturally, the locks disappear."* `StructureTemplateMixin#placeInWorld` built the template's lockables and handed them to `LockableHandler#add` one server tick later. During natural generation `placeInWorld` runs on a `ChunkGenerationTask` worker inside `ChunkStatusTasks.generateFeatures`, while the chunk is still a `ProtoChunk`; its promotion to a `LevelChunk` (`ChunkStatusTasks.full`) is queued on the main-thread mailbox behind the lighting step, so a tick later the chunk is normally still not loaded. `LockableHandler#add` resolves chunks with the non-blocking `getChunkNow`, which returns `null` for anything but a full `LevelChunk`, so it refused the lock without a message. Loading the template by hand works because that targets loaded terrain. Loot-chest locks never had the problem: `LockChestsFeature` queues them in the `ProtoChunk`'s pending list (drained by `LevelChunkMixin`) or writes them through an `ImposterProtoChunk`. That mechanism is now `ChunkLockWriter`, shared by both paths, extended with what a template needs: a template is placed once per chunk it intersects (`TemplateStructurePiece#postProcess` limits each call to that chunk's box), so each call offers only the lockables inside its box, and `writeOnce` recognises a border-spanning lockable that a neighbouring call offers a second time (by bounding box, under one lock, so parallel workers cannot both create it). A template entry without a lock item is skipped with a one-time warning instead of storing an invisible lock that blocks the chest. **Verified on a dedicated server** with a datapack structure holding three loot-less chests (two with a plain captured lock, one with an enchanted lock), 18 blocks wide so it straddles chunk borders, on the same world before and after the fix (same seed, same 130 structures): locked chests **34 → 383 of 383**, duplicate overlapping locks 0, and the old code's `Detected off-thread chunk/structure operation` log line (that deferral, on a server **without** C2ME) is gone. The 34 that did survive before are the chunks that happened to finish generating within that single tick — which is why the bug could look intermittent.

- **Enchanted lock stacks could not be decoded** *(fixed in 1.8.4)*: `Lockable#toNbt/fromNbt`, `LockableInfo#toNbt/fromNbt` and `CarriedLockTransfer` encoded the lock item with `RegistryAccess.EMPTY`. In 1.21 enchantments are a data-driven registry that exists only in a world's registry access, and `RegistryFixedCodec` returns an error for a registry the lookup provider does not have (`ImmutableRegistryAccess#registry` has no fallback, despite its javadoc). `ItemStack.parseOptional` then logs `Tried to load invalid item: 'Can't access registry ResourceKey[minecraft:root / minecraft:enchantment] …'` and hands back an empty stack, so an enchanted lock captured in a structure arrived without its lock item and nothing was placed (that exact line appears in the before-run of the test above). `LockableStorage` was given the real `HolderLookup.Provider` by NeoForge all along (`ChunkSerializer` passes `level.registryAccess()`) but ignored it. The provider is now used: chunk storage takes the one it is handed, Carry On uses `level.registryAccess()`, and the template save/load hooks — which only receive a `HolderGetter<Block>` — fall back to the running server's registries (`ItemStackNbt#fallbackRegistries`). Same test world: enchanted template locks stored **with** their enchantment **0 → 129 of 129**. Not verified at runtime, only by reading: on the old code *saving* a chunk that holds a player-placed enchanted lock, since `ItemStack#save` throws for an unresolvable registry component; the before-run cannot show it because the template path never produced such a lockable.

- **Server shutdown crash — `Cannot get config value before config is loaded`** *(fixed in 1.8.3)*: `LocksModEvents#onConfigLoad` subscribed to the base `ModConfigEvent`, which NeoForge also fires as `ModConfigEvent.Unloading` when a dedicated server shuts down. FML calls `ModConfigSpec#acceptConfig(null)` *before* dispatching that event, so the handler's `LocksServerConfig.init()` then read `LOCKABLE_BLOCKS.get()` from a detached spec and threw `IllegalStateException`, which FML turned into a `ModLoadingException` on the server thread. The "stuck while trying to close" warnings afterwards were a side effect of that aborted shutdown, not a separate AWT problem. The handler now only refreshes derived values for `ModConfigEvent.Loading` and `Reloading` (file edits still take effect); `init()` in both config classes additionally no-ops unless `SPEC.isLoaded()`. The derived server-config tables are `volatile` because `Reloading` can be dispatched from the config file-watcher thread. Verified with `gradlew compileJava test` and a full `runServer` boot → `stop` cycle: clean shutdown, no config exception.

- **Watchdog hang — `ServerHangWatchdog` "a single server tick took ... seconds"** *(fixed in 1.8.2)*: A dedicated server froze during structure placement in chunk generation. The thread dump showed a worldgen worker parked in `LocksUtil.biomeGatedLocksAllowed` → `Level.getBiome` → `ServerChunkCache.getChunk` → `CompletableFuture.join`, while the server thread waited for that generation task — a circular wait. Root cause: `Level#getBiome` is a blocking chunk fetch, and 1.21.1 runs `ChunkGenerator.applyBiomeDecoration` / `StructureTemplate.placeInWorld` on `ChunkGenerationTask` workers even **without** C2ME. The `LocksThreadUtil` no-blocking-fetch contract had only been applied to the deferred handler mutation, not to the biome read that happened before it. Fixed by adding `LocksWorldAccess` (cache-only `WorldGenRegion#getChunk` / `ChunkSource#getChunkNow` reads), changing `biomeGatedLocksAllowed` to take a `Holder<Biome>` instead of a `Level` so a blocking fetch is impossible at that call site, evaluating the gate at each lockable's own position rather than the structure origin, and guarding the remaining worldgen lookups. The Gradle task `checkNoBlockingWorldgenCalls` now fails the build if `mixin/` or `common/worldgen/` reintroduce `getBiome(` / `getChunk(` / `getChunkAt(`. Note: the reported "60000004 seconds" is a tick-loop timing artifact, not real elapsed time.

- **C2ME hang — world generation freezes (re-entrant blocking chunk fetch)** *(fixed in 1.6.4)*: A silent hang (no crash report, no exception) during initial world load. C2ME's `beforeAwaitChunk` redirect makes the spawn-chunk-blocked Server thread drain the chunk executor (`managedBlock`), which fires `ChunkEvent.Load` re-entrantly on that same thread; `onChunkLoad` ran inline (already "on the server thread") and called a **blocking** `Level#getChunk(x, z)` that re-parked on the chunk future the thread was mid-completing — a permanent self-deadlock. Proven with live `jstack` dumps on the minimal C2ME + locks repro. Fixed by using the live `LevelChunk` the event already supplies (the re-fetch was redundant) with only a non-blocking `hasChunk` guard; hardening `LocksThreadUtil` (no-blocking-fetch contract + safe null-server degrade); and replacing every `hasChunk`-guarded blocking `getChunk`/`getChunkAt` in `LockableHandler` with the non-blocking `getChunkNow`. Also: border-spanning generated locks on already-finished `ImposterProtoChunk` neighbours are now written through to the wrapped chunk's storage instead of an orphaned (never-drained) list, and per-chunk `LockableStorage` map access is now synchronized (`snapshot()`).

- **C2ME crash — `ArrayIndexOutOfBoundsException` reading the handler map off-thread** *(fixed in 1.6.3)*: The 1.6.2 fix made all *writes* to `LockableHandler.lockables` main-thread-only, but `StructureTemplateMixin#fillFromWorld` still *read* the map from a C2ME worker thread via `new ArrayList<>(handler.getLoaded().values())`. Copying a fastutil open-addressing map while the main thread rehashes it reads a torn backing array — the snapshot itself throws `Index -1`. Fixed by guarding every structural mutation of the map with an internal monitor and adding `LockableHandler.snapshotLoaded()` (a synchronized copy) for the cross-thread readers (`fillFromWorld`, Respawning Structures compat). Also synchronized the neighbour-`ProtoChunk` lock-list writes from `LockChestsFeature` (border-spanning generated locks on worldgen worker threads), drained under the list monitor in `LevelChunkMixin`.

- **Ghost-locked door — blocked with no visible/pickable lock** *(fixed in 1.6.3)*: Door-blocking reads the per-chunk `LockableStorage` (`getInChunk`), while rendering and the pick minigame read the world-global `LockableHandler` index / client mirror. A divergence (e.g. a missed sync under async chunk loading) left a door blocked authoritatively while its lock was invisible and unpickable; force-loading didn't help because the chunk was already loaded. Fixed with a server-side self-healing reconcile at interaction time: the chunk's storage is re-registered into the world index (idempotent, makes the lock canonical and observed so its state persists/syncs), and a blocking lock is pushed to the interacting player so a desynced client re-renders it. The open-screen packet now carries the full lockable so the pick minigame can't dead-end with "Lockable not found" on a sync race; pin order remains server-authoritative.

- **Resurrected / duplicate locks after chunk reload or structure respawn** *(fixed in 1.6.3)*: `LockableHandler.remove` skipped a multi-chunk lockable's chunks that were unloaded, leaving a stale on-disk copy that `registerChunkStorage` resurrected as canonical on reload. On the server `remove` now force-loads every chunk the lockable spans (the chunks already exist on disk) and clears the lock from all of them; the client path stays best-effort and never force-loads.

- **C2ME crash — `ArrayIndexOutOfBoundsException` in `LockableStorage.deserializeNBT`** *(fixed in 1.6.2)*: The 1.6.0 fix funneled the `LevelChunk` constructor and structure-template mixins onto the main server thread, but **missed the chunk capability deserialization path**. Forge reads each chunk's `LockableStorage` NBT inside `ChunkSerializer.read`, which C2ME runs on parallel worker threads, and `deserializeNBT` was mutating the world-global non-thread-safe `LockableHandler.lockables` map (and registering observers) directly off-thread — so concurrent chunk loads corrupted the shared map's backing array (`Index -1 out of bounds for length 33`, surfacing as `Couldn't load chunk [x, z]`). Fixed by making `LockableStorage.deserializeNBT` pure chunk-local NBT parsing (no handler, observer, packet, or level access) and moving world-handler registration to the main thread via `LockableHandler.registerChunkStorage`, driven by `ChunkEvent.Load` (and routed through `LocksThreadUtil` like the other paths). Chunk-unload bookkeeping is likewise deferred to the main thread. Defensive parsing now skips a malformed lockable entry (with a warning) instead of failing the whole chunk load.

- **Locks disappear after chunk reload / server restart** *(fixed in 1.6.2)*: Two causes. (1) The lockable id counter lives on the `LockableHandler`, a **Level capability** that Forge does not persist, so it reset to `0` every restart and newly placed locks reused ids of already-saved (unloaded) locks; on reload the by-id merge made the old lock adopt the new lock's object/position and vanish. Now persisted per-level via `LocksSavedData` and advanced to the max id seen on chunk registration, with an early main-thread bootstrap on `LevelEvent.Load`. (2) Lock state changes only synced to clients without marking all occupied chunks unsaved; state now dirties every loaded chunk the lockable occupies. Chunk-border lockables also now resolve to a single canonical instance regardless of chunk load/unload order, and the client `AddLockableToChunkPacket` handler no longer force-loads chunks.

- **C2ME crash — `ArrayIndexOutOfBoundsException` in `LevelChunk`** *(fixed in 1.6.0, issue #10)*: C2ME (Concurrent Chunk Management Engine) runs chunk loading/generation on parallel worker threads. `LevelChunkMixin` was mutating the world-global `LockableHandler.lockables` map (a non-thread-safe `Int2ObjectLinkedOpenHashMap`), registering observers, and sending packets directly from the `LevelChunk` constructor — so several chunks loading at once corrupted the shared map's backing array, surfacing as an `ArrayIndexOutOfBoundsException`. Fixed by funneling all handler mutation and packet sync onto the main server thread via `LocksThreadUtil.runOnServerThread` (inline when already on the server thread, deferred to the next tick otherwise). The same deferral was applied to `StructureTemplateMixin#placeInWorld`; `ChunkMapMixin` and `StructureTemplateMixin#fillFromWorld` now snapshot lockable collections before iterating; and `LootValueCalculator`'s cache is now a `ConcurrentHashMap`. Behavior without C2ME is unchanged. A one-time INFO log notes when the off-thread deferral path first activates.

## Resolved (Inherited from 1.16.5)

- **Lock reshuffling doesn't persist** *(fixed)*: The original mod regenerated lock combinations from the lock ID seed on every load. If a combination was ever reshuffled at runtime, the change would be lost. Fixed by storing the `combo` byte array directly in NBT (`Lock.toNbt`/`fromNbt`) and syncing it over the network (`Lock.toBuf`/`fromBuf`). Backward compatible — locks saved without a `Combo` tag fall back to seed-based generation.

- **Performance: new quaternion every frame** *(fixed)*: The original code allocated new `Quaternionf` objects on every render frame in 3 locations (`Sprite.draw`, `LocksClientForgeEvents.renderLocks`, `LocksClientUtil.worldToScreen`). Fixed by caching static `Quaternionf` fields and using JOML's in-place mutation methods (`rotationX`/`rotationY`/`rotationZ`).

- **Loot injection behavior change** *(non-issue)*: The original mod merged loot pool entries directly into vanilla loot tables via mixin + GSON deserialization. The 1.20.1 port uses `LootTableLoadEvent` to add pools from inject JSON files. Investigation confirmed this produces identical gameplay results — pool names don't conflict and probability distributions are the same.

- **JOML math migration** *(verified correct)*: All active quaternion/matrix operations in `LocksClientUtil.worldToScreen`, `LocksClientForgeEvents.renderLocks`, and `Sprite.draw` correctly use 1.20.1 JOML patterns. The `vec.transform(quat)` → `quat.transform(vec)` change was applied correctly throughout.

## Resolved During Build

- **Access Transformer SRG mapping**: AT entries updated to use SRG (intermediary) names. Fixed `PistonStructureResolver` package path.
- **CapabilityItemHandler removed**: Replaced with `ForgeCapabilities.ITEM_HANDLER` across 6 files.
- **Item.is(TagKey) API change**: Tag checking moved from `Item` to `ItemStack` — all `.getItem().is(tag)` calls updated to `stack.is(tag)`.
- **IForgeMenuType.regular() removed**: Replaced with `IForgeMenuType.create()`.
- **AbstractContainerScreen.tick() now final**: `LockPickingScreen.tick()` renamed to `containerTick()`.
- **LockPickingContainer missing quickMoveStack**: Added required override returning `ItemStack.EMPTY`.
- **Options.renderDistance type change**: Now `OptionInstance<Integer>`, accessed via `.renderDistance().get()`.
- **RenderType.create() access**: Used 7-parameter overload (already AT'd by Forge) instead of 5-parameter package-private version.
- **Random vs RandomSource**: `LocksConfig` methods updated to accept `RandomSource` instead of `java.util.Random`.
- **getPlayers() returns List**: Added `.stream()` call in `LocksPacketDistributors`.
- **ModConfigEvent promoted**: Changed from inner class `ModConfig.ModConfigEvent` to top-level `ModConfigEvent`.

## Resolved During Runtime Testing

- **LevelMixin `hasNeighborSignal` failure**: In 1.20.1, `hasNeighborSignal` moved from `Level` to the `SignalGetter` interface as a default method. Mixin cannot `@Inject` or `@Overwrite` interface default methods on the implementing class. Fixed by having `LevelMixin implements SignalGetter` and providing an `@Override` method that checks the lock state before delegating to the original signal-checking logic.
- **Registry already frozen**: Items, enchantments, menu types, features, and recipe serializers were being eagerly instantiated during class loading (via static field initializers like `new Item(...)`). In 1.20.1, `Item.<init>()` calls `createIntrusiveHolder()` which requires the registry to be unfrozen. Fixed by wrapping all instantiation in lambda suppliers: `ITEMS.register("name", () -> new Item(...))`.
- **build.gradle mixin config incomplete**: Added `config "${project.mod_id}.mixins.json"` to the `mixin {}` block and `mixin.env.remapRefMap`/`mixin.env.refMapRemappingFile` properties to run configs.

## Testing Status

### Verified
- [x] All 13 mixins in `locks.mixins.json` apply successfully at runtime on both client and dedicated server (no MixinApplyError) — re-verified for 1.8.4 (the 13th, `ExplosionMixin`, arrived with the wind charge fix and is not part of 1.8.3)
- [x] Mod loads to title screen without errors
- [x] Config files created with correct defaults
- [x] Creative tab registered

### Config defaults are not a guarantee

The steel lock kept spawning on chests after it had been removed from the `Generated Locks` / `Loot Value Tiers` **defaults**, because `run/client/config/locks-common.toml` still held the seven-entry list written by an older build. NeoForge only fills in keys that are *missing*; it never rewrites stored values, so changing a default silently does nothing for anyone who has already run the mod (renaming a key is the only thing that forces the new value — see the `Chest Lock Chance` note in 1.8.0).

Anything that must hold regardless of an existing config has to be enforced in code. Here that means the `locks:steel_provider_locks` item tag: while `c:ingots/steel` is empty, every lock in that tag is stripped from the weighted and loot-scaled generation tables. **When testing a default change, delete the local config first** — otherwise the new default is not being tested at all.

### Deleting a loot-value tier needs re-spacing, not just removal

Removing `16.0` (steel) while leaving gold at `24.0` widened iron's band from `[10, 16)` to `[10, 24)`. Nearly every structure chest is worth 10–24, so the whole game turned into iron locks. The thresholds are cumulative `floorEntry` lookups, not per-tier widths — removing a value silently hands its whole range to the tier below it. Re-space the list whenever a tier is dropped.

The shipped `2, 5, 9, 13, 17, 21` was set against the **measured** vanilla 1.21.1 distribution (`min=0.0, p25=4.9, median=9.8, p75=15.9, p90=22.2, max=50.4` over 56 chest tables), after the blind `14/19/26` guess also failed to produce netherite locks in playtesting. The earlier `24/40` top tiers sat above p90 and made the netherite lock mathematically unreachable — see the next note. Still to confirm by hand: that the real spawn distribution across a sample of chests matches the intent.

### The netherite lock's threshold is bounded by the End, not by the Overworld

`chests/end_city_treasure` (22.2) is the only End chest table in vanilla, and `locks:netherite_lock` is in `locks:biome_gated_locks` / End-only. The two constraints combine into a hard ceiling: **the netherite tier must sit at or below ~22**, or the lock cannot be generated anywhere at all — not "rarely", never. Any future re-spacing of `Loot Value Tiers`, any change to `Item Value Overrides`, or any mod adding a cheaper end city table moves that bound. Check the distribution log before raising it.

### Diamond is the Overworld's real top tier, so its threshold behaves inverted

Outside the End a chest that would have earned a netherite lock falls back to the next-best tier rather than being left bare (deliberate, so a rich chest never goes lockless). That makes **diamond the effective top tier in the Overworld**, which means *every* chest worth at least the diamond value receives one. Lowering the diamond value therefore makes diamond locks **more** common, not less — the opposite of the intuition that a lower bar means fewer chests. At `17` roughly a quarter of all chests qualified (`p75` is 15.9), which is what playtesting reported.

This also caps the tuning range: diamond must stay below netherite, and netherite cannot exceed ~22, so **diamond can never usefully go above ~20**. Making diamond rarer in the Overworld than that would require changing the End-gate fallback itself (dropping the lock instead of stepping down a tier), which is a design change, not a number change.

### The tier walk must terminate

`getLockForLootValue` walks down the sorted tier map, rolling `Lock Tier Chances` at each step, and returns `EMPTY` if it runs off the bottom. Two properties keep that safe: the walk always moves strictly down (`lowerEntry`), so it cannot loop, and if the lowest tier is configured at `0.0` the chest ends up with **no lock at all** rather than falling back — which is arguably the more honest outcome but is a real behaviour change from the old "always the best fit" rule. The shipped default leaves wood at `1.0`, so a chest that qualifies for anything always gets a lock.

### Still Needs Testing
- [ ] Steel gate in practice — with `c:ingots/steel` empty, a generated chest must never roll `locks:steel_lock` in either loot-scaled or weighted mode, and the "no steel provider" info line plus the skipped-lock warning must appear once at data load. Re-test with a datapack that adds a steel ingot to `c:ingots/steel` and confirm the steel lock becomes generatable again (and that a stale seven-entry `locks-common.toml` no longer matters)
- [ ] Tier spread after the threshold re-spacing — `2, 5, 9, 13, 20, 21` is measured against the distribution log but has not been confirmed in world. It must produce wood, copper, iron, gold, diamond **and** netherite across a sample of structure chests; `[3, 6, 10, 24, 40, 60]` put essentially every chest on iron, `3, 6, 10, 16, 24, 40` never produced a netherite lock at all. Confirm an end city chest now gets a netherite lock and that no Overworld chest ever can, now that the steel-less tables carry their own gated/ungated split
- [ ] **Lock Tier Chances** — the spread quoted in the README (rich Overworld chest → diamond 35 / gold 36 / iron 20 / copper 7 / wood 1; village always wood; End City → netherite 50 / diamond 18 / gold 18 / iron 10 / copper 4 / wood 1) is arithmetic from the defaults, not observed in world. Confirm it, and confirm that a config whose lowest tier is `0.0` really does leave such chests lockless rather than falling back
- [ ] **Maximum Loot Value** — with e.g. `25.0`, generate a fresh world and confirm chests above the cutoff are completely bare (no fallback to a lower tier) while chests at/below it still generate normally; `-1` restores unlimited generation. The boundary itself is unit-tested; the in-game loot-value estimate is not
- [ ] **Config screen** — open Mods → Locks → Config on the client and confirm all three files appear with translated labels, edits save to the TOML files, and the server config button is disabled on a remote server. The client-only entry point compiles and a dedicated server boots/stops cleanly, but no GUI has been rendered in this headless environment
- [ ] Lock persistence across chunk unload/reload
- [ ] Multiplayer sync when players enter lock areas (ChunkMapMixin packet fix applied in 1.3.0)
- [ ] Structure template locks — natural generation is verified on a dedicated server for 1.8.4 (see *Resolved Compatibility Issues*). Still to confirm by hand: capturing a structure with the structure block in-game (the test used a hand-built template file in the NBT shape the capture writes), that the client renders and can pick the generated locks, loading a template with the structure block's LOAD button after the fix, and `Randomize Loaded Locks` (off in the test). Also unchecked: Respawning Structures re-locks a respawned structure by clearing every lockable overlapping it and re-adding loot-chest locks only, which may remove a template lock again
- [ ] Modded block compatibility (blocks without BlockEntities)
- [ ] Loot table injection (verify lock picks/mechanisms appear in dungeon chests) — the injection path `locks:loot_tables/inject/` was never affected by the 1.21 `loot_table` rename and is unchanged in 1.8.0; still unverified in game, since a broken injection now also means loot-value estimation silently returns NaN and drops back to random tiers
- [ ] Villager/wanderer trades (verify lock items in trade lists)
- [ ] World generation — verified on a dedicated server for 1.8.0: `locks:lock_chests` loads, plains carries it at step 6 / 10, and Overworld chests receive locks. Still to confirm by hand: Nether + End chest generation, that an End City chest can roll a netherite lock, and that no Overworld chest ever can
- [ ] Lock picking minigame UI
- [ ] Key ring container UI
- [ ] Enchantment application on locks (7 lock-side: Shocking, Sturdy, Complexity, Silent, Auto-Pick, Reinforced, Awareness)
- [ ] Silent enchantment suppresses rattle sound
- [ ] Lock sounds are audible to the player at the lock and fade out by ~8 blocks; a second player >8 blocks away (same dimension) hears neither the rattle nor pin attempts
- [ ] Auto-Pick enchantment bypasses minigame at correct rates (10%/20%/30%)
- [ ] Reinforced enchantment scales explosion resistance
- [ ] Silent/Shocking incompatibility enforced by enchanting table
- [ ] Auto-Pick/Complexity incompatibility enforced by enchanting table
- [ ] Awareness enchantment stores owner UUID on lock placement
- [ ] Awareness lock auto-unlocks for owner (toggle behavior)
- [ ] Awareness lock rattles for non-owner players
- [ ] Overlapping Awareness locks from different owners work independently
- [ ] Awareness config toggle disables the enchantment
- [ ] Lock picks enchantable at the enchanting table; `enchantment_value` read from `lockpick_types/*.json` (netherite still 15)
- [ ] Finesse lowers observed break chance (I/II/III); never lets a pick bypass Complexity (`canPick` unaffected); break chance never drops to 0
- [ ] Attunement lets a weak pick cross a Complexity threshold (I >0.25, II >0.50); disabling it restores the failure
- [ ] Grounded reduces Shocking damage per level (−20/−40/−60%), from either hand, taking the max level; disabling restores full damage
- [ ] Quiet Hand reduces wrong-pin volume (1.0 → 0.25) only when present; correct-pin sound unchanged
- [ ] Last Catch occasionally saves a pick (~20%); anvil/table rejects combining it with Finesse
- [ ] Netherite unbreakable config still wins over Finesse/Last Catch; Grounded/Quiet Hand still function
- [ ] Each lock-pick enchantment's config toggle disables it (hidden from table/trades/loot) and its tunable values take effect
- [ ] Netherite lock has 14 pins in lock picking screen
- [ ] Netherite lock pick has 0.95 strength in tooltip
- [ ] Netherite lock pick rarely breaks (high strength)
- [ ] Netherite Lockpick Unbreakable config prevents breaking entirely
- [ ] Netherite lock and lock pick survive in lava (fire-resistant)
- [ ] Netherite smithing recipes work at smithing table
- [ ] Netherite items appear in creative tab after diamond
- [ ] Netherite lock pick sold by level 5 toolsmith
- [ ] Netherite lock sold by wandering trader (rare, enchanted)
- [ ] Async loot precompute doesn't block world loading
- [ ] Lockpicking GUI renders correctly with ImmediatelyFast installed

### Advancements, statistics and German (new in 1.8.1)
- [ ] A fresh player picks their first lock → **First Pick** toast appears, the advancement is listed in the tab, and the statistics screen shows **Locks Picked: 1**
- [ ] The stat increments on a physical pick, an itemless pick and an Auto-Pick instant unlock, but **not** on a matching key, key ring, Master Key or Awareness-owner unlock
- [ ] The 100th pick grants **Master Lockpicker** (challenge frame, toast/chat announcement), and the stat reads 100
- [ ] The counter survives death, respawn, dimension change and a full server restart
- [ ] Placing a lock on a door, trapdoor or barrel grants **Not Just Chests**; placing one on a chest does not
- [ ] Pairing a Key Blank with a lock grants **Lock and Key**; crafting or picking up a Key Ring grants **Key Ring**
- [ ] Enchanting a lock at an enchanting table grants **Enchanted Protection** (challenge frame)
- [ ] The advancement tab is titled **Locks** (root), not "First Pick"
- [ ] Set the game language to **Deutsch** → advancement titles/descriptions, item and mechanism names, all enchantment names/descriptions, death messages, lock-picking GUI text, status messages, tooltips and sound subtitles are German, with no missing-key fallback to the English string
- [ ] German death message keeps both arguments in order (`/kill` while shocked, and while fighting a second player)
