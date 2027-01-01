# Locks Reforged Changelog

## 1.8.4

### Lock sounds are strictly local

- **Fixed lock sounds being heard far from the lock.** Every sound event in `LocksSoundEvents` used `createVariableRangeEvent`, the legacy 1.21.1 system whose broadcast radius scales with playback volume, and `sounds.json` omitted `attenuation_distance` (default 16). Together that meant lock clicks, rattles and pin attempts were sent at full volume up to 16 blocks away with no falloff, and any volume boost could widen the radius further. All seven events now use `SoundEvent.createFixedRangeEvent` with an 8-block hard ceiling, and every sound entry sets `attenuation_distance: 4` so they fade out before reaching that ceiling.
- **Quiet Hand no longer changes the sound's reach.** With a fixed range, lowering the wrong-pin volume only makes it quieter; it cannot push the broadcast radius around.

### Locks saved inside a structure generate again

- **Fixed locks that were saved inside a structure never appearing when that structure generates naturally.** Reported as *"I'm adding locks to structure chests (not loot chests), but when I let them generate naturally, the locks disappear."* Only a chest with a loot table receives a generated lock on its own, so a chest you lock by hand and then capture with a structure block is the way to ship a lock on any other chest — and exactly those locks went missing. Loading the same structure by hand (the structure block's **LOAD** button, or `/place`) did show the lock, because that places the structure into terrain that is already loaded.
- **Cause.** A structure is placed while its chunk is still being generated, on a background thread. The lock was handed to the same routine that stores a lock a player places, and that routine only accepts chunks that are completely loaded, so it silently refused the lock — every time. Locks on generated loot chests were never affected: they are queued together with the chunk and stored once the chunk is finished. Locks saved in a structure now take that same route.
- A structure that spans several chunks stores each of its locks exactly once, and a lock on a chest right on a chunk border is stored in both of those chunks.
- **A lock with enchantments can now be saved in a structure.** Lock items can be enchanted, but the lock inside a saved structure was written and read back without access to the game's registries, and in Minecraft 1.21 an enchantment can only be resolved through them. Such a lock came back without its lock item, and nothing was placed. Saving and loading now use the registries the game already provides. A structure entry whose lock item is missing is skipped with a one-time warning instead of leaving an invisible lock that blocks the chest until the chunk is reloaded.

### Wind charges no longer open locked blocks

- **Fixed a wind charge opening a locked door.** Throwing a wind charge at a locked door swung it open while the lock itself stayed locked, so the door could be opened without a key or a lock pick. A wind charge triggers certain blocks directly — doors, trapdoors, fence gates, buttons, levers, bells and candles — on a path that never asks the lock for permission.
- **Locked blocks are now skipped when a wind charge triggers blocks.** This covers every kind of block a wind charge can activate, including ones from other mods.
- **Other explosions are unchanged.** TNT, creepers and everything else that destroys blocks still go through the existing explosion protection for locked blocks.

### Worn lock picks can be combined

- **Two worn lock picks of the same kind can now be combined into one.** A lock pick keeps track of its wear separately from ordinary item durability, so the usual ways of repairing a damaged tool — the crafting grid and the grindstone — did not work on it, and a worn pick simply had to be used until it broke. Worn picks can now be combined like damaged tools.
- **How it works:** put two worn picks of the same kind in a crafting grid, or on a grindstone. The result is a single pick with the remaining durability of both, plus a 5% bonus of its maximum, capped at that maximum — the same formula Minecraft uses to repair tools.
- **Only worn picks qualify.** As with tools, two undamaged picks have nothing to gain, so they do not combine.
- **Stacks are handled one pair at a time.** A stack of worn picks can be combined again and again, and the grindstone takes exactly one pick from each side.
- **Enchantments are lost, curses stay.** As on a grindstone, combining removes every enchantment except curses; the curses of both picks carry over. A custom name and other details of the first pick are kept.

### Release

- **Each release is now also published to Modrinth**, next to GitHub Releases and CurseForge. The separate build workflow that ran on every push has been removed; releases are built and published by the release workflow.

## 1.8.3

### Clean dedicated-server shutdown

- **Fixed a crash on server stop** (`Cannot get config value before config is loaded`). The config event handler also ran for NeoForge's `Unloading` event, after the config spec had already been detached; it now rebuilds derived values only on load and reload. Editing a config file while the server runs still refreshes the lockable blocks/tags and loot-table patterns.

### Optional upper loot-value cutoff

- **New `Maximum Loot Value` in `locks-common.toml`** under **Loot-Scaled Locks**. Set it to a number (for example `30`) and any generated chest whose estimated loot value is **above** that number receives **no Locks lock at all**, leaving the richest loot free for another mod's higher-stakes locks. Default `-1` means no upper limit, so existing worlds are unchanged.
- The cutoff works alongside the existing lower bound: a chest still needs to reach the lowest **Loot Value Tiers** threshold, pass **Chest Lock Chance**, and roll a tier. Exactly at the limit is still eligible; only values above it are cut off.
- Like the rest of loot-scaled generation, the setting only applies while **Enable Loot-Scaled Locks** is on. When loot scaling is disabled, the random weighted system is unchanged.

### In-game config screen

- **Locks now has a Config button in the Mods menu.** A client-only mod class registers NeoForge's built-in `IConfigScreenFactory` / `ConfigurationScreen`, so all three TOML files can be edited in-game without a third-party config GUI mod. English and German labels were added for every config value and section; descriptions still come from the TOML comments. Server config stays read-only while connected to a server or an open-to-LAN world.

## 1.8.2

### No more server freeze during structure generation

- **Fixed a dedicated-server freeze during chunk generation.** A server could hang while placing a structure; the watchdog then reported a single tick taking an absurd amount of time. In 1.21.1, features and structure placement run on `ChunkGenerationTask` worker threads even **without** C2ME, and Locks resolved chunks and biomes through `Level#getBiome` / `getChunk` there. Those calls join a chunk future; when the server thread was waiting for the same generation task, the two threads deadlocked permanently. Worldgen, chest placement and structure-template placement now use only cache reads (new `LocksWorldAccess` helper) and never force a chunk to load.
- **Missing chunk or biome data fails safe.** A lockable spanning a chunk outside the current generation dependencies is skipped instead of failing worldgen, and a biome-gated lock (the Netherite lock by default) is not generated when its biome cannot be read without loading a chunk. Randomised template locks evaluate that gate at each lockable's own position rather than the structure origin, so a structure spanning several biomes can no longer mint a Netherite lock in the Overworld.
- **A Gradle check guards the fix:** `checkNoBlockingWorldgenCalls` (part of `check`) now fails the build if `mixin/` or `common/worldgen/` reintroduce `getBiome`, `getChunk` or `getChunkAt`.
- **The JAR base name changed** from `locks_reforged` to `locks_neoforked`.

## 1.8.1

### Advancements for lock picking and lock use

- **A new root advancement, `locks:root`,** creates a dedicated **Locks** tab in the advancements screen (previously the tab was named after First Pick).
- **First Pick** (`locks:lockpicking/first_lock`) is awarded for the first successfully picked lock. **Master Lockpicker** (`locks:lockpicking/master_lockpicker`, a challenge, 100) follows.
- **Not Just Chests** rewards placing a lock on a door, trapdoor or barrel, highlighting that locks work on any block. Backed by a custom trigger (`locks:lock_placed_on_target`) fired only for those target blocks.
- **Lock and Key** rewards pairing a Key Blank with a lock; **Key Ring** follows for obtaining a Key Ring. Lock and Key uses a custom trigger (`locks:key_paired`, fired on crafting a key); Key Ring uses `inventory_changed`.
- **Enchanted Protection** (a challenge) rewards enchanting a lock for the first time.
- **A new server-side criterion, `locks:lock_picked`,** carries the player's lifetime total rather than a single event, so the `min` value in the advancement JSON decides the milestone. It defaults to 1, which also makes hand-written datapack advancements easy to add.
- **A real statistic backs them.** `locks:locks_picked` is registered as a custom stat, appears in the vanilla statistics screen as **Locks Picked**, and persists across death and respawn. The advancement and the stat can never disagree because both read the same counter.
- **Every successful pick counts, and nothing else does.** The pin minigame counts physical and itemless picks, and so does the Auto-Pick enchantment's instant unlock. Opening a lock with a matching key, key ring, Master Key or Awareness ownership is not a pick and does not advance either count.
- **Existing worlds start the counter at zero.** Picks made before 1.8.1 were never recorded, so Master Lockpicker requires 100 picks after the update; First Pick will award itself on the next successful pick.

### German translation

- **`de_de.json` is complete:** all 83 keys of `en_us.json` are translated, including the new advancement and statistic entries, item and mechanism names, all twelve enchantments and their descriptions, death messages, GUI/status/tooltip strings and sound subtitles.
- **Placeholders are preserved exactly** (`%1$s`, `%2$s`, `%s`, the `` `ESC` `` key hint), so death and tooltip messages keep their argument order.
- The file is UTF-8 encoded and ships inside the JAR alongside `en_us.json`.

## 1.8.0

### Roughly 30% of chests are now left unlocked

- **Finding a locked chest should be an event, not a given.** Until now every eligible structure chest got a lock, which drained the surprise out of it and made a lock on a crate feel like scenery. The default chance is now **0.7**, so about three in ten chests stay bare.
- Configurable as before via **`Chest Lock Chance`** in `locks-common.toml`. `1.0` locks every chest exactly as before, `0.0` turns lock generation off.
- **Renamed from `Lock Generation Chance` to `Chest Lock Chance`.** A renamed key deliberately resets to the new default; had the key kept its name, every existing config would have silently held on to its stored `1.0` and nobody would have seen the change. Same trick the mod used when `Generation Chance` became `Lock Generation Chance` in 1.5.0.
- The roll is independent of the tier. A chest can still come up bare because its loot value is under the lowest threshold **or** because it lost this roll — the two stack, so lowering the chance makes bare chests more common on top of the value-based ones.

### Loot-value estimation actually works now

- **Loot-scaled lock tiers were never being used.** The estimator looked for loot tables under `loot_tables/`, but Minecraft renamed that directory to `loot_table` (singular) in 1.21. Every lookup missed, the calculator reported **0 chest loot tables**, and `getLootValue` returned `NaN` for everything. The consequence was silent: `Enable Loot-Scaled Locks` defaults to **on**, was advertised as the headline generation mode, and did nothing at all — random weighted selection won every time without a word of warning.
- Now reports **56 chest loot tables** on a vanilla 1.21.1 server, so the tier a chest receives genuinely follows the value of its loot table. Village chests land on wood or copper; an end city chest is in the diamond/netherite band.
- **Fails loudly instead of silently.** An empty precompute pass now logs a warning naming the directory it searched, rather than reporting a cheerful `0` that reads like "no chest tables exist".
- Locks' **own** loot injection (`loot_tables/inject/`) is unaffected and still works — that path is ours and keeps the original plural name. Only vanilla's renamed directory was affected.
- Lock picks, keys and mechanisms therefore start appearing in dungeon chest loot again, as documented.

### Locked chests spawn again — and the netherite lock is now an End-exclusive reward

- **Locks generate again. At all.** The NeoForge port (1.7.0) silently dropped `data/locks/forge/biome_modifier/`, which is the only thing that ever wired `locks:lock_chests` into worldgen. Both feature definitions were registered and reachable, but nothing ever invoked them, so **no chest in any dimension received a lock** — Overworld, Nether, End and modded alike. The changelog for 1.5.2 claimed this had been fixed for the Nether/End; the file it was fixed in was the one that got lost, so the claim never held in this branch. Restored, and split into one entry per dimension group so the coverage is explicit rather than implied.
- **Coverage is the Overworld, the Nether and the End**, not just the Overworld — via separate `#minecraft:is_overworld` / `is_nether` / `is_end` modifiers. Modded dimensions keep working the moment their biomes join one of those tags, or by adding a modifier of your own.
- **The netherite lock only generates in the End.** It is the reward for surviving a run to an end city, and no Overworld, Nether or modded structure chest ever gets one. Every other tier is unaffected and still appears everywhere.
- **Outside the End a chest is not left bare.** A chest whose loot value would qualify for netherite drops to the next-best tier (diamond) instead of receiving no lock at all, so the distribution stays smooth rather than developing a diamond-shaped hole.
- **The same gate covers structure templates.** With *Randomize Loaded Locks* enabled, randomising a template no longer mints a netherite lock in the Overworld; if the draw is gated away entirely the template keeps its own lock instead of producing a lockless `Lockable`.
- **Datapack-controllable, no config edit needed.** `locks:biome_gated_locks` (item tag) names the restricted locks and ships with `locks:netherite_lock`; `locks:biome_gated_lock_biomes` (biome tag) names the biomes they may appear in and ships with `#minecraft:is_end`. Clear or extend either one to move a tier into other dimensions. Both are re-read on every tag load, so a `/reload` is enough.
- The generation tables are rebuilt from the tag on each load and are now `volatile`, since a `/reload` can swap them while worldgen threads are reading.

### Locks no longer ships steel — your modpack's steel, or none at all

- **Steel is not a Locks material anymore.** `locks:steel_ingot`, `locks:steel_nugget`, `locks:steel_ore` and `locks:deepslate_steel_ore` are gone from the registry, along with their ore generation, models, textures, loot tables and the recipes that smelted, blasted or nuggetted them. Locks produces no steel in any form and never generates a steel ore block.
- **The whole native-steel compatibility layer is removed with them** — the `common/steel` detection policy (`NativeSteelPolicy` and friends), the custom `locks:steel` recipe condition, the `locks:steel_ore` placement modifier, the server config **`Steel Material Mode`** and its `AUTO` / `FORCE_NATIVE` / `EXTERNAL_ONLY` values. A config file still carrying `SteelMaterialMode` loses the key on load; everything else in it is untouched.
- **Every steel recipe now reads the common tags and nothing else** — `#c:ingots/steel` and `#c:nuggets/steel`. Steel from Create, Immersive Engineering, Mekanism, Thermal or any other mod works exactly as before, and Locks still hardcodes no specific mod's item.
- **Without a steel provider the steel tier does not exist.** `steel_lock`, `steel_lock_mechanism` and `steel_lock_pick` are gated on `neoforge:tag_empty` for `c:ingots/steel`, so in a vanilla-only pack the recipes are never loaded — you get no recipe at all rather than the old uncraftable "missing ingredient" entry. The steel mechanism additionally requires a populated `#c:nuggets/steel`.
- **Gold and diamond locks are now built on the iron mechanism, permanently.** They previously needed `steel_lock_mechanism` — so removing the native steel material would have taken the whole upper progression down with it — and only fell back to the iron mechanism when no steel existed at all. Now the iron mechanism is the *only* recipe: the steel lock is a standalone tier that gates nothing, and wood → copper → iron → gold → diamond → netherite stays fully craftable in a pack with zero steel.
- **The steel lock no longer spawns on generated chests — and this is now enforced, not merely defaulted.** It is removed from the default **Generated Locks** and **Loot Value Tiers** lists, but that alone turned out to be insufficient: NeoForge never rewrites an existing `locks-common.toml`, so every config written before this change kept its stored seven-entry list, steel included, and chests kept getting steel locks. `locks:steel_lock` is therefore now in a new item tag **`locks:steel_provider_locks`**, and while `c:ingots/steel` is empty every lock in that tag is stripped from both the weighted and the loot-scaled generation tables — a stale config can no longer put it back.
- **The loot-value tiers shift down to close the gap steel left.** Simply deleting steel's `16.0` threshold while leaving gold at `24.0` stretched iron's band from `[10, 16)` to `[10, 24)`, and since almost every structure chest is worth 10–24, essentially *every* chest came out as an iron lock. The defaults are now **wood=2, copper=5, iron=9, gold=13, diamond=20, netherite=21**.
- **These defaults are now measured, not guessed.** They were placed against vanilla 1.21.1's actual 56 chest loot tables: `min=0.0, p25=4.9, median=9.8, p75=15.9, p90=22.2, max=50.4`. The previous top tiers sat at 24/40 — above `p90`, which is why playtesting found no diamond and **no netherite lock at all**. A first measured attempt (`…13, 17, 21`) then produced far too many diamond locks, for a structural reason: outside the End a chest that would have earned netherite falls back to the next tier, so **diamond is the Overworld's effective top tier and collects every chest worth at least its value**. At `17` that was about a quarter of all chests, since `p75` is 15.9.
- **Diamond's threshold is now 20.** Dungeons and abandoned mineshafts (~19.1) drop to gold, and only ruined portal, desert pyramid, shipwreck, ancient city, bastion and buried treasure still reach diamond in the Overworld. Note the coupling this creates: diamond must stay *below* the netherite value, which itself must stay at or below ~22 — so diamond can never be pushed much past 20. That is the price of keeping the netherite lock End-exclusive.
- **Loot-scaled generation now rolls for its tier instead of taking the strict highest fit.** A chest that qualifies for diamond used to receive a diamond lock, every single time — the tiers were a staircase with no variation, and any band that got busy dumped everything above it into one identical tier. New **`Lock Tier Chances`** list (one value per entry in `Generated Locks`, in `locks-common.toml`): the chest starts at the highest tier it qualifies for, rolls that tier's chance, and on a failure steps down and rolls again. Defaults `wood 1.0, copper 0.85, iron 0.7, gold 0.55, diamond 0.35, netherite 0.5`, which spread a rich Overworld chest to diamond 35% / gold 36% / iron 20% / copper 7% / wood 1% and an end city chest to netherite 50% / diamond 18% / gold 18% / iron 10% / copper 4% / wood 1%, while a village chest stays deterministically wood. Set a tier to `1.0` for certainty or `0.0` to remove it from the roll.
- **The netherite lock was mathematically impossible before.** `chests/end_city_treasure` at **22.2** is the only End chest table in the game, and the netherite lock is End-gated, so any threshold above 22.2 means it can never generate *anywhere* — not just rarely, never. The shipped value is now 21, which puts the end city chest in the netherite band with a little margin. The config comment states this constraint explicitly, because any future tuning that raises the value above ~22 silently reintroduces a lock that does not exist.
- **End city chests can now roll any tier, not just netherite.** Because `chests/end_city_treasure` is worth 22.2 it was always the ceiling tier, and a netherite keep-chance of 1.0 made the result deterministic. Netherite now sits at 0.5: it stays the most likely roll in the End — the reason to go there — while diamond, gold, iron and copper all become reachable.
- **Fixed a regression in the same area:** with no steel provider, chest generation briefly stopped honouring the biome gate, because the steel-less tables were built without also excluding biome-gated locks — a netherite lock could have appeared in the Overworld. The steel-less tables now come in gated/ungated pairs like the normal ones, so the netherite lock stays End-exclusive with or without steel installed.
- **The steel tier is now craft-only — you cannot loot or buy it.** Every `locks:steel_*` entry is gone from the bundled chest injections in `data/locks/loot_tables/inject/` — 12 files, covering the steel lock pick, the steel mechanism and the enchanted steel locks in buried treasure, shipwreck treasure and underwater ruin big. A chest no longer hands you a steel lock, pick or mechanism; the remaining tiers still drop as before.
- **No villager or wandering trader sells steel any more.** The level-4 toolsmith's steel lock pick, the level-5 steel mechanism, the wandering trader's steel lock pick, enchanted steel lock and steel mechanism are all removed. Because the steel mechanism was the wandering trader's *only* mechanism entry, the **`Enable Wandering Trader Lock Mechanism Trades`** config option is gone too — it could no longer have any effect. Everything else in the trade tables is unchanged.
- **Existing saves:** placed `locks:steel_ore` / `locks:deepslate_steel_ore` blocks and `locks:steel_ingot` / `locks:steel_nugget` stacks from a 1.7.x world become unknown entries. If you relied on them, add a datapack (or shim mod) restoring those IDs and their tag membership — the recipes and textures are a starting point.

## 1.7.4

### Lock picks stack again, and only one pick in the stack wears down

- **Lock picks stack to 64 once more.** 1.7.3 gave every pick tier real durability, and Minecraft makes a durable item unstackable as a matter of course — so picks silently dropped to a stack size of one, crafting yields halved, and trades halved with them. All of that is undone: fresh picks merge into ordinary stacks again, the copper, gold, iron, steel and diamond recipes are back to **2** per craft, and the villager and wandering-trader pick trades sell 2 again at the same emerald price. Loot tables were never changed and still roll 2–4.
- **Durability works exactly as it did in 1.7.3, and lands on exactly one pick.** Minecraft stores damage on the stack rather than on the individual items in it, so a damaged stack of 64 would show every pick as worn and hand you 64 damaged picks the moment you split it. Instead, the first wrong pin that actually costs durability splits the stack for you: the single pick you are working with stays in your hand carrying the damage, and the untouched remainder goes straight back into your inventory. Break that pick and only one item leaves the stack — the next pristine pick is already in your hand and the attempt continues as before.
- **A worn pick will not merge back into a fresh stack.** That is the point rather than an oversight: it is what keeps the lost durability on the one pick that earned it. Repair it at an anvil or with Mending and it stacks normally again.
- If every inventory slot is full when the split happens, the remainder drops at your feet rather than disappearing.
- Creative mode and Unbreaking are respected. If a wrong pin ends up costing no durability at all, the stack is left whole instead of being split for nothing.
- Worlds saved under 1.7.2 or earlier load unchanged, and a stack of picks carried over from them stays a valid stack that wears down one pick at a time.

### Anvils will not enchant a whole stack

- **An enchanted book applied to a stack of picks is now refused.** An anvil copies its left-hand input in full, count and all, so a single book would otherwise have enchanted all 64 picks at once for a flat 40 levels. The result slot now stays empty for any pick stack larger than one. A single pick enchants, repairs and renames exactly as before, and the enchanting table was already limited to single picks.

### Internal

- `LockPickItem#getMaxStackSize(ItemStack)` restores the maximum of 64 through Forge's stack-sensitive item hook, overriding the 1 that `Item.Properties#durability` bakes into the item. Vanilla's own `ItemStack#isStackable` already refuses to merge a damaged stack, and that is what keeps a worn pick separate.
- The split lives in `LockPickItem#damagePick`, which applies wear to a singleton copy and reports whether that pick broke. `LockPickingContainer#wearPick` now takes the break verdict from that return value instead of inferring it from an empty held stack, which was only correct while picks stacked to one.
- New `LockPickItem#isBookEnchantable` override, which Forge consults inside `AnvilMenu#createResult`.

## 1.7.3

### Lock picks now use durability instead of a random break chance

- **A lock pick no longer vanishes on a coin flip.** Every wrong pin used to roll against the pick's strength and, on a losing roll, destroy the whole item — a fresh wood pick was gone on 80% of far misses, sometimes on the very first guess, with nothing to show for it. A wrong pin now costs the pick a fixed amount of durability, and the pick breaks only when that durability reaches zero. The durability bar tells you exactly how many mistakes you have left.
- **The lock decides the cost.** Each lock tier carries a new `pick_wear` stat — the durability one wrong pin takes off whatever pick you are holding. Wood costs 1, iron 3, steel 6, diamond 12, netherite 24. Picking a netherite lock chews through a pick twenty-four times faster than picking a wood one, so lock tier is now a real economic defence and not just a longer combination.
- **Every pick tier has durability**, not just netherite: wood 32, gold 40, copper 48, iron 96, steel 192, diamond 384, netherite 768. The ladder is tuned so a pick gets roughly **32 wrong pins against a lock of its own tier**. Take a wood pick to a netherite lock and a single mistake ends it; take a netherite pick to a wood lock and it will outlast your patience.
- A guess that is off by exactly one pin still costs about a third as much, replacing the old 0.33 break-chance multiplier — and never rounds down to nothing.
- **Pick strength no longer affects breakage at all.** It now does one job: deciding which locks a pick may attempt in the first place (the Complexity gate). Raising `Lockpick Strength` in the config no longer makes a pick harder to break; set `durability` in `config/locks/lockpick_types/` for that.

### Enchantments carried over to the durability model

- **Sturdy** (on the lock) now makes each wrong pin cost +50% durability per level, replacing its old divisor on pick strength. Tunable as `Sturdy Wear Per Level`.
- **Finesse** (on the pick) now removes 15% of the durability cost per level. A wrong pin always costs at least 1 durability, so no combination of levels and config values can make picking free — the durability-era successor to the old "never fully unbreakable" clamp.
- **Last Catch** now has its ~20% chance to cancel the durability cost of a wrong pin entirely. It is the only die roll left anywhere in the break path, and it can only ever *save* durability: a pick still dies exactly when its pool hits zero and never before.
- `Finesse Strength Per Level` has been replaced by **`Finesse Wear Reduction Per Level`** (same 0.15 default). The old key described a break-roll bonus that no longer exists; it will simply sit unused in an existing config file.
- Added **`Near Miss Wear Multiplier`** (default 0.33), which was a hardcoded constant before.
- **Shocking's pick-break trigger now fires far less often**, because a pick only breaks when its durability runs out. Turn on `Shocking Triggers On Wrong Pin` for something closer to the old frequency.

### Consequences worth knowing before you update

- **Lock picks stack to one now.** Durability makes them proper tools, which in Minecraft means a stack size of one. Crafting recipes for the copper, gold, iron, steel and diamond picks now yield **1** instead of 2, and villager and wandering-trader pick trades sell 1 per trade instead of 2 at the same emerald price. Loot tables are unchanged — chests that roll several picks now hand them over as separate single items.
- Existing worlds holding a stack of several picks will load fine; the stack clamps to one as it is moved.
- **Picks can be repaired and enchanted like tools.** Mending works on every tier, and Unbreaking applied at an anvil genuinely reduces wear. Anvil repair with a material ingot is still netherite-only.
- A pick registered with `"durability": 0` is deliberately unbreakable and stays stackable — the escape hatch for pack authors who want the pre-1.7.0 "picks never break" feel. Third-party items in the `locks:lock_picks` tag that are not damageable are now unbreakable rather than consumed.
- Pick **durability** cannot be changed by a datapack stat override or by the TOML config: it is baked into the item at registration, before either is read. A datapack that tries logs a warning. Use `config/locks/lockpick_types/<name>.json`, which is read before registration.
- **The network protocol is unchanged at `3`.** A worn-but-alive pick is already indistinguishable on the wire from any other wrong pin, so 1.7.3 clients and servers talk to 1.7.2 ones at the protocol level — but the gameplay differs, so update both sides anyway.

### Configuration

- New per-lock **`Pick Wear`** entries under `[Lock Stats]` in `locks-common.toml`, and a new `pick_wear` field in lock JSON definitions and datapack lock stat overrides.
- New `durability` field in lock pick JSON definitions.
- New `Sturdy Wear Per Level` and `Near Miss Wear Multiplier` under `[Enchantments.Lock Pick]` in `locks-server.toml`.

### Internal

- The wear arithmetic lives in a new `common/container/LockPickWearPolicy`, a pure static class in the same style as `LockPickingPolicy`, covered by 10 unit tests (71 in the suite). `LockPickingContainer#tryBreakPick` became `#wearPick` and `LockPickingPolicy#shouldRollPickBreak` became `#shouldWearPick`.
- Whether a pick actually broke is read off the ItemStack after the damage lands rather than predicted, so Unbreaking eating a hit and creative mode ignoring one both give the right answer.
- `LockPickItem#getOrSetStrength` was replaced by a read-only `#getStrength`. The old version wrote NBT on every read, which meant a pick that had merely been looked at stopped stacking with a fresh one and every caller had to guarantee it never saw an empty stack.

## 1.7.2

### Awareness locks no longer shut their own owner out

- **Fixed an Awareness lock making its block permanently unusable for the player who placed it.** Every branch that recognised the owner also cancelled the interaction, so the click that opened the lock never reached the chest, and the next click silently re-locked it. Unlock, re-lock, unlock, re-lock — the chest never opened, and because the re-lock ran first the lock could not be taken off either. Reported as *"I could open the lock but not open the chest or remove the lock"*.
- **An Awareness lock now simply does not apply to its owner.** An ordinary right-click opens the chest or door and leaves the lock completely alone, so it stays shut to everyone else — the block is never left open behind you. Sneak + right-click with an empty hand is the gesture that acts on the lock: it opens a locked one, and once open the usual sneak-with-an-empty-hand gesture takes it off. Put the lock back on to re-lock it.
- Owners can now also break their own Awareness-locked block in survival, which the old behaviour made impossible because the lock was never open.
- The transparency applies only to the owner's own interactions. Hoppers, pistons, explosions, redstone and door-opening AI still see the lock as locked, so an Awareness door keeps villagers out **even for its owner** — better than leaving it unlocked would have been.
- Fixed a second latent flip-flop in the same code: the unlock loop toggled each lock individually, so where two of your own locks overlapped and one was already open, opening the other *closed* that one.
- Fixed a worn Curios key ring swallowing the sneak-with-an-empty-hand gesture, which stopped an unlocked lock from being removed in the same way.

### Locked doors now stop villagers and other door-opening AI
- **Fixed villagers walking straight through a locked door.** Lock enforcement ran on the player interaction event and on redstone, but mob AI does not simulate a right-click — it drives the door through Minecraft's own entity-facing door API, which nothing guarded. Locks now guard that method directly, so vanilla villagers, other door-opening mobs, raiders, and modded AI that operates a vanilla or subclassed `DoorBlock` are all covered by the same "is this locked" check every other protection already used.
  - Closing a locked door is still allowed — only opening is refused. Nothing is done beyond refusing: no sound, no game event, no interference with pathing or AI memory, because AI retries constantly and any feedback there would be spam.
  - **Re-locking an open door now closes it**, so a door can no longer stand physically open while its lock reports locked. Placing a lock on an already-open door closes it too. Every unlock and re-lock path — matching key, key ring, Curios ring, Master Key, Awareness owner, Auto-Pick, and a completed minigame — now runs through one helper that owns this rule.
  - *Boundary:* this covers doors that go through the vanilla door API. A modded "door" that does not extend `DoorBlock`, or that writes its open state directly, needs its own compatibility hook. Trapdoors and fence gates were checked and need nothing: neither has an entity-facing open method in 1.20.1, so their only openers are players and redstone, both already covered. Zombies *breaking* a door is a separate, pre-existing gap — break protection hangs off a player-only event.

### Optional itemless lock picking
- Added the server option **Allow Itemless Lock Picking** (default: **off**). When enabled, right-clicking a locked block with an empty main hand plays the normal pin minigame with no lock pick at all.
- Itemless attempts never consume, damage, move or create an item, never roll Auto-Pick, and are never blocked by Complexity — so loot can never end up permanently gated behind a pick you do not have. A wrong pin instead drops every solved pin, keeping a real failure cost. The pick-break shock never fires (nothing broke); the opt-in wrong-pin shock still can.
- Only a genuinely empty main hand qualifies. An arbitrary held item is never treated as a virtual pick, and a matching key, key ring, Curios ring or Awareness ownership still takes precedence — an empty hand never forces you into the minigame when you could simply open the lock.
- **Physical lock picks are unchanged**: tiers, strength, durability, breakage, replacement-pick selection, Auto-Pick probability, and Finesse, Attunement, Grounded, Quiet Hand, Last Catch and Sturdy all behave exactly as in 1.7.1.
- The server decides the mode when the screen opens and tells the client only so it can draw the right tool; the client can never claim a session is itemless. Every pin the client sends is re-validated server-side against lock state, mode, config, reach and hand contents.
- **Multiplayer note:** the network protocol moved from `2` to `3` because the lock-picking screen's payload changed. A 1.7.1 client cannot join a 1.7.2 server, or the reverse — the connection is refused cleanly at the handshake rather than misbehaving later. Update both sides together.

### Clearer and easier key pairing
- **Fixed a lock crafted or taken straight from the creative menu into a crafting grid refusing to pair.** Locks and keys are assigned their ID during an inventory tick, so one that never sat in a player's inventory had none yet — and the recipe required an ID to already be there. Locks and keys are now stamped the moment they are crafted, and the recipe assigns one server-side if it is still missing, so pairing works on the first try.
- **The recipe no longer accepts just any item carrying an `Id` NBT field.** It now recognises the source by item type and by the `locks:locks` / `locks:keys` tags, and explicitly rejects the Master Key, the Key Ring, and lock picks. An unrelated mod's item that happens to use a tag named `Id` can no longer cut a key.
- Added **Key Blank tooltips** and an in-world hint: right-clicking a placed lock with a blank now explains the pre-placement workflow instead of the generic "this block is locked" message. It reads nothing from the lock and changes nothing.
- Added full pairing instructions to the README and the mod description. Keys are paired from an **unplaced** lock; a blank key still cannot copy a lock that is already placed — that restriction is the point of the mod, not an oversight.
- Note for anyone who read the old notes: pairing in the 2×2 inventory grid already worked in 1.7.1. The recipe's grid-size rule was dead code that nothing consulted, and it has been corrected to say what it means, but that was never the failure people were hitting.

### Hardening
- **Lock-picking sessions now end when you walk away.** The screen previously stayed usable from any distance, through walls; it now closes beyond normal container reach (8 blocks) and in spectator mode. This applies to physical picking as well as itemless — an intentional change to 1.7.1 behavior, and the only one in this release.
- Fixed a lock-picking packet arriving with no Locks screen open throwing an `UnsupportedOperationException` on the server. Menu identity is now checked with `instanceof` rather than by asking for a menu type that a plain inventory does not have.
- Fixed scanning a key ring writing a random lock ID into `ItemStack.EMPTY`'s shared tag, which leaked NBT visible to other mods.

### Build
- Deleted two dead files from the project root: a byte-identical copy of `locks.mixins.json` that the build never packaged, and a stray `curios.mixins.json` belonging to Curios itself for classes this project does not contain. The project root is not a resource root, so neither was ever read — keeping them synchronized only invited drift. `src/main/resources/locks.mixins.json` is the only manifest that ships.
- Added 28 pure-logic unit tests covering picking-mode selection, session validity, pin outcomes, the mode wire codec, the key-pairing slot rules, and lock-state idempotence. `./gradlew test` now runs 53.

## 1.7.1

### Native steel fallback — self-sufficient steel that defers to a modpack's own steel economy
- **Fixed the reported "empty tag: forge:ingots/steel" crafting failure.** The mod shipped full steel *content* (steel lock, lock pick, and mechanism items, models, textures, lang, creative tab) but never provided the steel *material*, so in a vanilla-only pack every steel recipe showed an uncraftable empty-tag ingredient.
- Added **Steel Ingot** (`locks:steel_ingot`), **Steel Nugget** (`locks:steel_nugget`), **Steel Ore** (`locks:steel_ore`) and **Deepslate Steel Ore** (`locks:deepslate_steel_ore`) with models, textures, blockstates, loot tables, translations, and creative-tab entries. They populate the standard `forge:ingots/steel`, `forge:nuggets/steel`, `forge:ores/steel` tags (plus the `forge:ingots` / `forge:nuggets` / `forge:ores` umbrellas and `minecraft:mineable/pickaxe` + `needs_iron_tool`), so steel is fully craftable in a locks-only install **and** any external steel mod (Create, Immersive Engineering, Mekanism, Thermal, …) merges into the same tags automatically.
- **Prefers a modpack's own steel.** A single detection policy (`common/steel/NativeSteelPolicy`) inspects the members of the Forge steel tags — **ignoring Locks' own entries** so its own ingot never masks the check — and, per material form, only enables Locks' native version when no *foreign* mod already provides it. Each form falls back independently: an external mod that ships steel ingots but no nuggets still gets Locks' nugget as a missing-form fallback. When a complete external provider supplies ore + ingot + nugget, all native acquisition (recipes, ore generation) and the redundant creative-tab entries are suppressed.
- **Native ore generation** is conservative Overworld-only (uncommon veins, gated to `#minecraft:is_overworld`, no Nether/End) and only runs when no foreign steel ore exists and the native ingot is active — via a custom placement modifier that reads a cached, thread-safe policy snapshot, so it never double-generates against an existing steel economy. Steel ore drops itself (Silk-Touch-safe) and smelts/blasts to a steel ingot.
- **Registry safety.** The native blocks and items are **always registered under stable IDs** regardless of mode or installed mods — "disabled" only removes *acquisition* (no ore gen, no native-producing recipes, omitted from the creative tab, never a hardcoded ingredient). Existing worlds keep their placed `locks:steel_ore` and existing steel stacks; nothing is unregistered or remapped away.
- **New `Steel Material Mode` server config** (`AUTO` / `FORCE_NATIVE` / `EXTERNAL_ONLY`) overrides the automatic behavior — force native steel even alongside another mod, or disable native acquisition entirely. Server-authoritative; changing it may need a `/reload` (recipes) and world reload (ore generation).
- **Custom recipe condition** (`locks:steel`) replaces the naïve `forge:tag_empty` check, which was insufficient once Locks populates the tag itself. Recipes that *produce* native steel load only when that form's native fallback is active; steel locks/mechanisms/picks stay tag-based and accept any foreign tagged steel.
- **Fixed a copy/paste bug:** `steel_lock_pick.json` produced `iron_lock_pick` instead of `steel_lock_pick`. The steel lock pick now yields the steel pick.
- **Fixed hidden upper-tier breakage.** `gold_lock` and `diamond_lock` require `steel_lock_mechanism`; if steel is ever entirely absent, an iron-mechanism fallback recipe activates instead so gold/diamond/netherite stay craftable.
- **Diagnostics:** on server data load, a single concise summary logs the selected mode, any detected foreign ingot/nugget/ore IDs, and which native fallbacks are active. `EXTERNAL_ONLY` with empty steel tags logs a warning naming the missing forms instead of crashing.

## 1.7.0

### Lock pick enchantments — counterplay for the picker
- Added five **lock-pick-side** enchantments in a new `LOCK_PICK` enchantment category, complementing the existing seven lock-side enchantments. Design spine: locks define resistance, lock picks define technique. Each is config-gated (enable toggle + tunable values under the `Enchantments` section) and, when disabled, restores the exact prior behavior.
  - **Finesse** (RARE, max III) — reduces the chance a pick breaks after a wrong pin by boosting effective pick strength in the break roll only (+15%/level by default). Never affects Complexity/`canPick`; keeps at least a 5% break chance so a pick can never become unbreakable through Finesse alone.
  - **Attunement** (VERY_RARE, max II) — increases effective pick strength against Complex locks inside `canPick` only (+0.10/level), letting a lower-tier pick cross a Complexity threshold.
  - **Grounded** (RARE, max III) — reduces Shocking-lock damage while a pick is held in either hand (−20%/level, taking the higher level across both hands), floored at 0.
  - **Quiet Hand** (UNCOMMON, max I) — lowers the wrong-pin sound volume (1.0 → 0.25 by default); the correct-pin sound is unchanged.
  - **Last Catch** (VERY_RARE, max I) — a 20% chance to cancel a break that would otherwise occur. **Mutually incompatible with Finesse** (enforced in both classes).
- **Data-driven enchantability.** Lock picks are now enchantable at the enchanting table, with per-pick enchantability read from a new optional `enchantment_value` field in `data/locks/lockpick_types/*.json` (wood 5, copper 7, iron 10, steel 12, gold 22, diamond 10, netherite 15). The old hardcoded netherite-only enchantability constant is retired in favor of this field; picks with no entry default to 0 (not table-enchantable) and are unaffected.
- **Config:** new enable toggles (`Enable Finesse/Attunement/Grounded/Quiet Hand/Last Catch`) and a `[Enchantments.Lock Pick]` tuning subsection (`Finesse Strength Per Level`, `Attunement Strength Per Level`, `Grounded Reduction Per Level`, `Last Catch Save Chance`, `Quiet Hand Volume`). Also fixed a misleading `Enable Sturdy` comment to describe what Sturdy actually does (reduces effective pick strength).

## 1.6.5

### Carry On compatibility — locks travel with carried blocks
- Added optional, server-authoritative compatibility with [Carry On](https://www.curseforge.com/minecraft/mc-mods/carry-on). Because a Locks Reforged lock is a spatial `Lockable` (bounding box + `Lock` + transform + lock item + id) held in per-chunk `LockableStorage`, **not** data on the chest block entity, Carry On — which only copies block state + block-entity NBT — was blind to it. Two concrete failures resulted: with `Protect Lockables` **off**, Carry On removed the block but left the `Lockable` behind (a floating "ghost" lock at the old spot and an unlocked chest at the new one); with it **on**, Carry On gates pickup on a `BlockEvent.BreakEvent` that Locks already cancels for protected locked blocks, so *no* locked container could be carried, even by its owner.
- Now the existing lock is **moved** with the block (never re-created): id, `Lock` combo, locked/open state, enchantments, Awareness owner, and key / key ring / master key compatibility are all preserved, and the restored lock renders, blocks interaction, supports lockpicking, and persists across chunk reload and server restart. Transfer rides inside the block entity's Forge persistent data — which Carry On already serializes into its carried `"tile"` NBT and restores on placement — so no second storage system is introduced; the canonical store stays `LockableStorage` + `LockableHandler`, updated through the existing `remove(id)` / `add(lockable)` fan-out (all touched chunks marked unsaved, add/remove packets sent).
- Implemented as three thin mixins into Carry On (`PickupHandler`, `CarryOnData`, `PlacementHandler`) delegating to a new `common/compat/CarryOnCompat` + `CarriedLockTransfer`. Both normal placement (`tryPlaceBlock`) and forced placement on death/drop (`placeCarried`) restore the lock. Locks' `onBlockBreak` now yields to an authorized carry via a thread-scoped marker instead of vetoing it.
- **Authorization:** carrying an *unlocked* lockable is always allowed (it simply moves so it can't ghost). For *locked* blocks, the new `Require Authorization To Carry Locked Blocks` option (default **off** — anyone can carry, the lock just travels) can be enabled to require a matching key, key ring, master key (anywhere in the inventory, since Carry On needs empty hands), Awareness ownership, or creative — so Carry On can't be used to bypass a lock.
- **Safety:** a lock spanning more than the single carried block (e.g. a locked double chest) is denied pickup rather than corrupted (`Deny Partial Multi Block Lock Pickup`, default on). A lockable on a block with no block entity (only reachable via Carry On's `pickupAllBlocks`) is denied, since there is nowhere durable to carry the lock.
- **Config:** new `[Compatibility.CarryOn]` server-config section — `Enable Carry On Compatibility`, `Allow Carrying Locked Blocks`, `Require Authorization To Carry Locked Blocks`, `Deny Partial Multi Block Lock Pickup`, `Log Carry On Lock Transfers`.
- **Async-chunk safe:** restore validates target chunks are loaded and reuses the main-thread `handler.add`; no new blocking chunk fetches (consistent with the 1.6.x C2ME work).

### Build
- The Carry On compat is compiled only when `libs/carryon-forge-1.20.1-2.1.2.7.jar` is present (vendored + gitignored, like the Respawning Structures jar). Its mixins need the target classes on the compile classpath, so when the jar is absent the build automatically excludes the compat sources, its mixin config, and all extra mixin wiring — the mod still builds normally, just without Carry On support. A second, plugin-gated mixin config (`locks_carryon.mixins.json`) applies these mixins only when `carryon` is actually installed at runtime.

## 1.6.4

### C2ME / Async Chunk — the world-load HANG (re-entrant blocking chunk fetch)
- Fixed a hard hang (no crash, no exception — the game freezes during initial world generation) under C2ME. The Server thread, while blocked awaiting a spawn chunk, is made by C2ME's `beforeAwaitChunk` redirect to **drain the chunk executor** (`managedBlock`); a chunk-load completion fires `ChunkEvent.Load` **re-entrantly on that same thread**. Our `onChunkLoad` handler ran inline (it was already "on the server thread") and called a **blocking** `Level#getChunk(x, z)` to re-fetch the chunk — which re-parks on the very chunk future the thread is mid-completing. Permanent self-deadlock.
- `onChunkLoad` now uses the live `LevelChunk` the event already provides (the blocking re-fetch was redundant) and keeps only a **non-blocking** `hasChunk` staleness guard. `registerChunkStorage` is a leaf-`mutex` map put with no chunk fetch, so running it inline during the drain is safe.
- Hardened `LocksThreadUtil.runOnServerThread` with a hard contract that deferred work must never perform a blocking chunk fetch, and made the `server == null` branch degrade safely (run inline only on the owning thread, otherwise drop + warn-once) instead of mutating the global handler off-thread.
- Replaced every `hasChunk`-guarded **blocking** `getChunk`/`getChunkAt` in `LockableHandler` (`add`, `addDirect`, `getInChunk`, `markDirty`, `update`) with the non-blocking `getChunkSource().getChunkNow(x, z)`. Behaviour-preserving on the main thread; removes the same latent re-entrant-hang surface (including the path reached by `StructureTemplate#placeInWorld`'s deferred `add`).

### C2ME correctness hardening
- **Border-spanning generated locks no longer silently dropped.** When `LockChestsFeature` adds a lock to a neighbour the worldgen region returns as an already-finished `ImposterProtoChunk`, the lock previously landed in an inherited `ProtoChunk` list that nothing drains. It is now written through to the wrapped `LevelChunk`'s storage and registered with the world handler on the main thread.
- **Per-chunk `LockableStorage` is now thread-safe.** Its fastutil map is written on C2ME worker threads (`deserializeNBT`, the `LevelChunk` drain) and read on the main thread; all mutations and a new `snapshot()` copy are guarded by the storage monitor, giving an explicit happens-before edge (used by `registerChunkStorage` and `ChunkMapMixin`).
- Added a one-time diagnostic warning if `nextId()` allocates off-thread before the persisted counter is bootstrapped (`initIds`), so any future ordering regression is observable; the existing `advanceLastId` backstop still reconciles ids on chunk load.

### Build
- Fixed the recurring **mislabeled jar** bug: `processResources` did not track `mod_version` as an input, so it stayed UP-TO-DATE and baked a stale version into `mods.toml` even as the jar filename updated (e.g. a "1.6.3" jar internally reporting 1.6.2). Added `inputs.property 'mod_version'` so the embedded version always matches the release.

## 1.6.3

### C2ME / Async Chunk — the *remaining* crash (off-thread read of the handler map)
- Fixed an `ArrayIndexOutOfBoundsException` (same `Index -1` signature as the 1.6.2 crash, now on the **read** side) that could still occur under C2ME. `StructureTemplate#fillFromWorld` (our mixin) runs on a C2ME worker thread and was copying the world-global `LockableHandler.lockables` map (`new ArrayList<>(handler.getLoaded().values())`). The 1.6.x fixes serialized all *writes* to that map onto the main thread, but **building a snapshot of a fastutil open-addressing map while the main thread rehashes it still reads a torn backing array** — the copy itself crashes. A plain snapshot does not make a concurrent read safe.
- `LockableHandler` now guards every structural mutation of its map with an internal monitor and exposes `snapshotLoaded()`, a synchronized copy used by `fillFromWorld` (and the Respawning Structures compat). No behavior change on the main thread or without C2ME; we only serialize the rare worker-thread read against main-thread writes.
- Also closed a lower-probability worldgen race: a border-spanning generated lock is appended to **neighbouring** `ProtoChunk` lock lists from `LockChestsFeature` on worldgen worker threads. That list is now synchronized and is drained under its monitor when the chunk converts to a `LevelChunk`.

### Ghost-locked doors — a door could stay blocked with no visible, pickable lock
- Root cause: two stores must mirror each other — the per-chunk `LockableStorage` (read by **door-blocking** via `getInChunk`) and the world-global `LockableHandler` index (read by **rendering** and the **lock-picking minigame**, including the client). When they diverged (e.g. a missed sync under async chunk loading), a door blocked authoritatively while its lock was invisible and could not be picked — and force-loading the chunk didn't help because the chunk was already loaded.
- **Self-healing reconcile at interaction time (server-authoritative).** When a player interacts with a block that has lockables, the server now re-registers that chunk's storage into the world index (idempotent, no extra packets) so every lock that can block a door is the canonical, observed instance — guaranteeing its lock/unlock changes persist and sync. When a lock actually blocks the interaction, the server also pushes it to the interacting player so a desynced or missing client copy re-renders and becomes pickable. A door can no longer be permanently blocked by a lock the player cannot see or pick.
- **Lock-picking no longer dead-ends on a sync race.** The open-screen packet now carries the full lockable instead of just its id, so the client reconstructs it directly instead of failing with "Lockable not found" when its loaded map hasn't caught up. The pin order stays server-authoritative (the network form is lossy on it). The client still prefers its already-loaded instance when present.

### No more resurrected / duplicate locks across chunk reloads
- `LockableHandler.remove` previously skipped chunks of a multi-chunk lockable that were unloaded, leaving a stale copy on disk that `registerChunkStorage` resurrected as canonical on reload (a removed lock reappearing, or a duplicate after a structure respawn). On the server it now force-loads each chunk the lockable spans (they already exist on disk — this loads, it does not generate) and clears the lock from all of them. The client path stays best-effort and never force-loads.

### Respawning Structures — preserved and hardened
- No behavioral change to the respawn re-lock flow; it still runs on the server thread and reuses the exact world-generation rules (`LocksUtil.createChestLockable`). It now benefits directly from the fixes above: the stale-lock clear uses the thread-safe `snapshotLoaded()`, and `remove` clearing every chunk copy means repeated respawns can't accumulate duplicate locks.

### Tests
- Added a JUnit source set (`src/test`) covering the bootstrap-free pure logic: `Cuboid6i` geometry and chunk-span math (including negative coordinates and border spanning), `Lock` combo/locked NBT round-trips plus the seed-regeneration backward-compat path, and `LockableHandler`'s id-counter monotonicity (the guarantee that prevents id-reuse resurrection). Run with `./gradlew test`.

## 1.6.2

### C2ME / Async Chunk — the remaining crash (chunk capability deserialization)
- Fixed a crash (`ArrayIndexOutOfBoundsException: Index -1 out of bounds for length 33` in `LockableStorage.deserializeNBT`, e.g. `Couldn't load chunk [97, -71]`) still present in 1.6.1 under C2ME / async chunk loading. The 1.6.0 fix funneled the `LevelChunk` constructor and structure mixins onto the main thread but **missed the chunk capability deserialization path**: Forge reads each chunk's `LockableStorage` NBT on C2ME worker threads, and that code was mutating the world-global, non-thread-safe `LockableHandler` map (and registering observers) directly off-thread.
- `LockableStorage.deserializeNBT` is now **pure chunk-local NBT parsing**: it only hydrates that chunk's own storage, never touches the world handler, observers, packets, or the chunk's level, and makes no thread assumptions. Registration of a chunk's lockables into the world handler now happens on the main server thread via a single new path, `LockableHandler.registerChunkStorage`, driven by `ChunkEvent.Load` (inline without async chunk mods, deferred to the next tick under C2ME). Chunk unload bookkeeping is likewise routed onto the main thread.

### Locks no longer disappear after chunk unload/reload or server restart
- **ID collision across restarts (primary cause).** The lockable id counter (`lastId`) lives on the `LockableHandler`, which is a **Level capability** — and Forge does not persist Level capabilities, so the counter reset to `0` on every server restart. Newly placed locks then reused ids belonging to already-saved locks in unloaded chunks; when an old chunk reloaded, the by-id merge made the old lock adopt the new lock's object and position, so it rendered in the wrong place or vanished. The counter is now persisted per-level via `SavedData` (`LocksSavedData`) and is also advanced to the maximum id seen when chunks register, keeping lock ids globally unique across restarts. It is resolved early on the main thread (`LevelEvent.Load`) so ids stay correct even when structure generation allocates them off-thread under C2ME.
- **Chunk-border identity.** When a lockable spans multiple chunks, whichever chunk loads first now provides the single canonical runtime instance, and later-loading chunks are pointed at it — so a stale chunk copy can never overwrite live lock state, regardless of the order adjacent chunks load or unload.
- **Lock-state persistence.** Changing a lock's state (lock/unlock, combo reshuffle, etc.) now marks **every** loaded chunk the lockable occupies as unsaved, not just the one that triggered the change. Previously the state update only synced to clients and could fail to persist across a save/restart.
- **Client force-load.** The client handler for `AddLockableToChunkPacket` no longer calls `mc.level.getChunk(x, z)`, which force-created a client chunk if it wasn't loaded yet. It now registers the lockable into the client's world handler (the render source) and only touches chunk storage when the chunk is already loaded, via a non-forcing lookup.
- Chunk NBT loading is now defensive: a malformed lockable entry (missing/invalid bounding box, empty lock stack, or any parse error) is skipped with a warning naming the chunk and id, instead of aborting the whole chunk load.

## 1.6.1

### Respawning Structures Compatibility
- Added compatibility with the **Respawning Structures** mod (`someaddons/respawningstructures`). When that mod regenerates a structure, it re-places the structure's chests and loot by replaying its structure pieces, which does not re-run biome decoration — so our `LockChestsFeature` never fired again and respawned chests came back unlocked. Locks Reforged now re-locks the chests of a respawned structure automatically.
- Implemented as a soft dependency via Respawning Structures' public `StructureRespawnEvents.AFTER_RESPAWN_EVENT` callback (wired by reflection, so there is no hard dependency and no effect when the mod is absent). After a structure respawns, stale lockables overlapping the structure footprint are cleared and the freshly placed chests are re-locked using the **same rules as world generation** (generation chance, loot-scaled tiers, and enchant chance), so the lock distribution matches a newly generated structure. Double chests receive a single lock spanning both halves.
- Extracted the per-chest lock selection logic into a shared `LocksUtil.createChestLockable(...)` helper so world generation and the respawn path stay identical; normal world-generation behavior is unchanged.

## 1.6.0

### C2ME / Async Chunk Compatibility
- Fixed a crash (`ArrayIndexOutOfBoundsException` in `LevelChunk`) when running alongside C2ME (Concurrent Chunk Management Engine) or other mods that load/generate chunks on parallel threads (issue #10). The `LevelChunk` constructor mixin was mutating the world-global lockable handler map, registering observers, and sending packets directly from the (now off-thread) constructor, corrupting the non-thread-safe handler map.
- Lockable handler mutation and packet sync from chunk and structure code paths are now funneled onto the main server thread. Without an async chunk mod this work still runs inline on the server thread, so behavior is unchanged; under C2ME it is deferred to the next server tick. A one-time log line notes when compatibility deferral first activates.
- Hardened `LootValueCalculator`'s value cache (now a `ConcurrentHashMap`) against concurrent writes from world-generation worker threads, and snapshotted lockable collections before iterating in the chunk-watch and structure-copy paths to avoid `ConcurrentModificationException`.

### Shocking — Configurable Damage & Theft Punishments
- The Shocking enchantment's damage is no longer hardcoded. New server config (under **Enchantments > Shocking**): **Shocking Damage Base** (default 0.0), **Shocking Damage Per Level** (default 1.5), **Shocking Max Damage** (default 1024.0), **Shocking Requires Enchantment** (default true), and **Shocking Cooldown Ticks** (default 0). The default formula is unchanged: **1.5 damage per enchantment level when a lock pick breaks**.
- New opt-in theft punishments (all default **off**, preserving existing behavior): **Shocking Triggers On Wrong Pin**, **Shocking Triggers On Unauthorized Interaction** (interacting with a locked block without a key), and **Shocking Triggers On Block Break Attempt** (trying to break a protected locked block). The original pick-break shock remains **on** by default. Creative players remain exempt; raising the cooldown is recommended when enabling the interaction triggers.

### Configurable Trades
- Villager and wandering trader lock trades are now configurable (under **Trades**). Lock picks, locks, and lock mechanisms can each be toggled independently for villagers and the wandering trader, so you can disable easy lock picks while still selling locks (or vice versa).
- The lock villager profession is configurable via **Villager Profession** (default `minecraft:toolsmith`).
- Added optional, default-**off** early-game villager lock sales (wood/copper/iron locks at trade levels 1-3) via **Enable Villager Lock Trades**, so `Enable Villager Lockpick Trades = false` + `Enable Villager Lock Trades = true` removes lock picks while letting players buy locks for chest protection. All existing default trades are unchanged when the config is left at defaults.

### Loot-Scaled Locks (hardening + docs)
- Removed the unused **Loot Value Samples** config option (the loot-value estimator is deterministic, so it was never read).
- Expanded the **Loot Value Tiers** documentation with a worked example for making diamond/netherite locks exclusive to high-value chests. The existing system already supports this: chests below the lowest threshold get no lock, and higher loot values map to higher lock tiers.

### Curios Key Ring Behavior
- A key ring worn in a Curios slot now only unlocks/relocks a lock when the player is actually aiming at the lock model, instead of toggling on any right-click of the host block. This stops a worn key ring from instantly re-locking a door or chest the moment you try to open it. Held keys, held key rings, master keys, lock picks, the Awareness enchantment, and the shift-empty-hand Curios key ring screen are unaffected.

### Bug Fixes & Hardening
- Fixed a potential client `NullPointerException` when a lock-state update packet (`UpdateLockablePacket`) arrived while the client level was still null (world load/unload/disconnect); it now guards the level like the other lockable packets.
- Fixed a lock that straddles a chunk boundary disappearing from rendering and stopping its lock/unlock sync when only one of its chunks unloaded. On chunk unload, a lockable is now kept in the handler until none of the chunks it occupies remain loaded.
- Capability providers now invalidate their `LazyOptional` when detached (chunk/level unload, player logout), following the standard Forge pattern.
- Minor cleanup in `Cuboid6i.containedChunksTo` (append instead of index-insert) and an aligned fastutil default-value check in `UpdateLockablePacket`.

## 1.5.4

### Bug Fixes
- Fixed a ghost lockpick briefly appearing at the insertion depth when a pick broke at the far end of a long lock (netherite and other 13+ pin locks). `LockPickingScreen.updatePickParts()` did not clamp the right fragment's texture width, so on long locks the UV overflowed the pick atlas and the edge-clamped sample rendered as a full pick silhouette behind the breaking pieces. The right fragment now clips to the atlas and follows the pick's actual insertion position.

## 1.5.3

### Bug Fixes
- Fixed inability to place locks on containers in Adventure gamemode. Vanilla's `ItemStack.useOn()` short-circuits when `mayBuild` is false, which prevented `LockItem.useOn()` from ever firing. Lock placement now falls back to the `RightClickBlock` event handler when sneak-clicking with a lock item in Adventure mode, matching how picking, relocking, and pickup already worked.

## 1.5.2

### Bug Fixes
- Fixed keys, master keys, key rings, Awareness enchantment, and curio key rings being unable to re-lock unlocked lockables. The toggle logic only ran when at least one lockable was locked; unlocking all lockables at a position made re-locking impossible in all game modes.
- Fixed `NullPointerException` crash in `StructureTemplateMixin` when the lockable handler capability is missing during structure copy or paste operations.
- Fixed `Lock.fromBuf` creating an all-zero pin combo on the client instead of generating a proper dummy combo from the lock's ID seed.
- Fixed `KeyRingInventory.extractItem` using `getMaxStackSize()` instead of `getCount()` as the extraction limit, violating the `IItemHandler` contract.
- Fixed `Transform.fromDirectionAndFace` returning null for unmapped direction/face combinations, which could cause `NullPointerException` in lock state calculations. Now falls back to `NORTH_MID`.
- Fixed `LockItem.isOpen()` calling `getOrCreateTag()` on read, which unnecessarily created empty NBT tags on items without existing data.

### Loot-Scaled Lock Generation
- Chests whose loot value falls below all configured tier thresholds no longer receive a lock when loot-scaled locks are enabled. Previously, these low-value chests always received a wood lock despite the config description stating otherwise.

### New Config
- Added **Loot Table Injection Patterns** server config option. Controls which loot tables receive lock pick and key loot injection. Default: `minecraft:chests/`. Add entries like `some_mod:chests/` to inject into modded dungeon chests.

### Security
- Added additional server-side validation to lock picking packets: the server now re-checks that the lock is still locked and the player still holds a valid pick before processing each pin attempt.

### Misc
- Invalid entries in the `Lockable Tags` config list now log a warning instead of being silently skipped.

## 1.5.0

### Generation Chance
- Re-enabled the `Generation Chance` config setting. In 1.4.4 this was disabled and all generated chests received a lock unconditionally. It is now a functional setting again (default 1.0). Lowering it allows a percentage of generated chests to skip lock placement.

### Bug Fixes
- Fixed lock picking GUI showing garbled textures when a lockpick breaks. The broken pick halves were being rendered with the lock body texture atlas (48x80) instead of the lockpick texture atlas (160x16), causing completely wrong UV sampling.
- Fixed the left broken pick piece's fade animation targeting the wrong sprite (right piece instead of left piece).
- Fixed adjacent Lootr chests not all receiving locks. When two Lootr single chests were next to each other, Minecraft auto-connected them as a double chest (`LEFT`/`RIGHT`), and the `RIGHT` half was filtered out before lock placement could run.

## 1.4.8

### Security
- Lock pin combinations are no longer sent to clients over the network. The server now only transmits the pin count; pin validation remains fully server-authoritative. Previously, the full combo was readable from packets, trivially bypassing the lock picking minigame.
- Network version predicates now enforce strict version matching. Clients and servers with mismatched mod versions are cleanly rejected instead of silently connecting with incompatible packet formats.
- Server-to-client pin attempt packets are now range-validated, rejecting out-of-bounds pin indices.

### Bug Fixes
- Fixed locks failing to render on multiplayer clients when the server's `Max Lockable Volume` config exceeded the default value. Client-side packet handling no longer re-runs volume/intersection validation that only the server should perform.
- Fixed potential client crash (`NullPointerException`) when lock packets arrive during dimension transitions or disconnect, before the client level is initialized.
- Fixed potential server crash (`NullPointerException`) when removing a lockable whose bounding box spans a chunk that has already been unloaded. Unloaded chunks are now skipped gracefully.
- Fixed lock-close sound playing to nearby players even when lock placement fails server-side validation (e.g. overlapping an existing lock). Sound now plays only after successful placement.
- Fixed the key crafting recipe consuming all key blanks in the grid but producing only one key. The recipe now accepts exactly one blank per craft.
- Fixed worldgen lock placement only registering in the first chunk when a double chest spans a chunk boundary. All intersecting proto-chunks now receive the lockable.
- Fixed potential `ArrayIndexOutOfBoundsException` when loading lockables with corrupted or out-of-range transform data from NBT. Invalid indices now fall back to the default transform.
- Fixed lock picking GUI springs not animating when pins move (regression from 1.4.2 rendering migration).

### Textures
- Changed the Netherite Lock Pick texture.
- Fixed the unlocked Netherite Lock texture.
- Darkened the Netherite lock mechanism texture.

### Cleanup
- Removed dead code: unused `LocksCapabilities.registerCaps()`, `LocksConfig.canGen()`, `WrittenBookItem` import, and commented-out code blocks across `Lock`, `Cuboid6i`, `LockPickingContainer`, and `LocksClientUtil`.

## 1.4.4

### Guaranteed Lock Generation
- All generated chests with loot tables now receive a lock. Chests that previously fell below the lowest loot value threshold (or failed the 85% generation chance roll) now get a wooden lock instead of no lock at all.
- The `Generation Chance` config setting is no longer used — all generated chests are locked unconditionally. The setting is kept in the config file for backwards compatibility.

## 1.4.3

### Bug Fixes
- Fixed locked chest generation being restricted to overworld biomes. Structure chests can now generate locks in the nether, the end, and modded dimensions as well.

## 1.4.2

### Netherite Lock Pick
- Netherite lock picks now use durability instead of being consumed outright when a failed pin attempt triggers a break.
- Added **128 durability** to the Netherite Lock Pick.
- Netherite lock picks can now be repaired with **Netherite Ingots** in an anvil.
- Netherite lock picks can now receive **Mending**.
- **Netherite Lockpick Unbreakable** now prevents durability loss entirely instead of only preventing the item from being deleted.

### Bug Fixes
- Fixed loot-scaled lock generation causing massive startup logspam from sampled loot functions such as invalid `SetItemDamageFunction` rolls on non-damageable items.
- Fixed loot-scaled lock generation crashing some modpacks by invoking loot-table behavior that performed structure lookups, world generation, or block-state access during startup/off-thread precomputation.
- Reworked loot value calculation to estimate chest value directly from loot table JSON data instead of executing live loot generation.
- When a chest loot table cannot be estimated safely, lock generation now falls back to the old random weighted system instead of failing or crashing world load.

## 1.4.1

### Bug Fixes
- Fixed locks not generating on chests during initial world creation. The async loot value pre-computation introduced in v1.4.0 left the cache empty during spawn area generation, causing all chests to receive no locks. Now falls back to random weighted lock selection while pre-computation runs in the background.

## 1.4.0

### Netherite Lock & Lock Pick
- Added **Netherite Lock** — the strongest lock tier with 14 pins, 200 explosion resistance, and 8 enchantability. Crafted at a smithing table from a Diamond Lock + Netherite Ingot + Netherite Upgrade Template.
- Added **Netherite Lock Pick** — strength 0.95, making it nearly unbreakable. Crafted at a smithing table from a Diamond Lock Pick + Netherite Ingot + Netherite Upgrade Template.
- Both netherite items are **fire-resistant** and survive in lava, like vanilla netherite gear.
- Added **Netherite Lockpick Unbreakable** server config option (off by default). When enabled, netherite lock picks never break during lock picking.
- Netherite lock picks are sold by level 5 toolsmith villagers (16 emeralds). Enchanted netherite locks are offered by wandering traders (40 emeralds).
- Added to loot-scaled lock generation with a value threshold of 60.0 (the highest tier).

### Awareness Enchantment
- Added **Awareness** enchantment (max level I, very rare). When an Awareness-enchanted lock is placed, it remembers who placed it. That player can open and re-lock it with a bare hand — no key needed.
- Works with overlapping locks: each lock independently tracks its owner, so multiple players' Awareness locks at the same position each work correctly.
- Configurable via **Enable Awareness** toggle in the server config (on by default).
- Shows "Aware (Owner-Bound)" tooltip on locks that have an owner.

### New Config
- Added **Netherite Lock** stat overrides (Length, Enchantment Value, Resistance) in the common config.
- Added **Netherite Lockpick Strength** override in the common config.
- Added **Netherite Lockpick Unbreakable** toggle in the server config.
- Added **Enable Awareness** enchantment toggle in the server config.

### Bug Fixes
- Fixed world loading hang in modpacks caused by synchronous loot table pre-computation blocking the server thread. Loot values are now computed asynchronously on a background thread. Chests generated before pre-computation finishes gracefully fall back to no lock.
- Fixed lockpicking GUI rendering corruption (textures smeared/repeated vertically) when using rendering optimization mods like **ImmediatelyFast** or **Embeddium**. Migrated all lockpicking screen rendering from raw Tesselator calls to `GuiGraphics.blit()`, which optimization mods handle correctly.
- Fixed potential `IndexOutOfBoundsException` crash in lock generation if the "Generated Lock Chances" config list was shorter than the "Generated Locks" list (e.g. from manual config editing). Now uses safe bounds checking with a warning log.
- Fixed potential crash in random lock generation if the weighted lock map was empty (e.g. all weights set to 0).

## 1.3.3

### New Config
- Added **Hide HUD Tooltip** server config option under Display. When enabled, the floating tooltip that appears in the world when looking at a lock while holding a lockpick is completely hidden (item name, enchantments, and all other info). Off by default.

### Bug Fixes
- Fixed lockpick controls remaining active after a lockpick breaks — holding left/right during a break would cause the new lockpick to slide on its own and break the break animation.

## 1.3.2

### Loot-Scaled Lock Generation
- Lock tier is now determined by the **value of a chest's loot table contents** instead of random weighted selection. Village chests get wood/copper locks, while end city chests get gold/diamond locks. Chests with loot below a configurable minimum threshold get no lock at all.
- **Multi-sample averaging**: each loot table is sampled 32 times (configurable) and averaged, producing consistent tier assignments across server restarts instead of relying on a single random roll.
- **Sub-linear stack count scaling**: item value now scales with `sqrt(count)` instead of linearly, so 64 cobblestone no longer outranks a diamond sword.
- **Item value overrides**: configurable per-item base values for materials that are valuable but have COMMON rarity (diamonds, emeralds, netherite, etc.). 15 vanilla items have sensible defaults out of the box.
- Fully configurable: item base value, rarity multipliers (Common/Uncommon/Rare/Epic), enchantment value bonus, per-tier loot value thresholds, sample count, and item overrides.
- Enabled by default. Set `Enable Loot-Scaled Locks = false` in `locks-common.toml` to revert to the old random weighted system.

### Per-Enchantment Config Toggles
- Each of the 6 enchantments can now be individually enabled or disabled in `locks-server.toml` under the new **Enchantments** section.
- Disabled enchantments won't appear in enchanting tables, villager trades, or loot, and their effects are ignored on existing items.
- Disabled enchantments are also stripped from locks generated during world generation.

### Item Renames & Textures
- Renamed **Copper Lock Pick** → **Bobby Pin Lock Pick** to better reflect its bent-wire design.
- Renamed **Bobby Pin Lock Pick** (wood) → **Wood Lock Pick**.
- Redesigned the Wood Lock Pick texture as a whittled wooden stick with a flat chisel tip, visually distinct from the wire-shaped bobby pin picks.

### Bug Fixes
- Fixed lockpicking GUI rendering corruption (textures smeared/repeated vertically) caused by unflushed `GuiGraphics` buffers conflicting with raw Tesselator draw calls, and blend state leaking into other mods' rendering.
- Fixed world generation deadlock (freeze at ~50% "Preparing spawn area") caused by loot-scaled lock generation calling `getRandomItems()` during worldgen feature placement. Loot table values are now pre-computed at server start.

## 1.3.0

### New Enchantments
- **Silent**: Suppresses the lock rattle sound when access is denied. Useful for hidden locks on secret bases. Incompatible with Shocking.
- **Auto-Pick**: Gives lock picks a 10%/20%/30% chance (per level) to instantly open the lock, bypassing the minigame entirely. Represents a faulty lock mechanism. Incompatible with Complexity.
- **Reinforced**: Increases the lock's explosion resistance by 50%/100%/150% per level. Protects against TNT and creeper griefing.

### Bug Fixes
- Fixed multiplayer packet duplication in `ChunkMapMixin` — lock data was being sent to ALL players tracking a chunk instead of only the player who just loaded it. Reduces unnecessary network traffic in multiplayer.

### Misc
- Resolved FIXME comment on offhand interaction handling with a clear explanation of the correct behavior.
- Added GitHub Actions CI workflow for automated builds.

## 1.2.4

### Bug Fixes
- Fixed pervasive null-pointer crashes caused by unsafe `.orElse(null)` capability chains across 12 files — affects lock placement, lock picking, key ring usage, chunk loading, packet handling, and client rendering.
- Fixed chunk iteration bug in `Cuboid6i.getContainedChunks()` where X/Z axes were swapped, causing incorrect chunk lookups for locks spanning non-square chunk areas.
- Fixed hopper lock bypass at negative coordinates — `(int)` truncation replaced with `Mth.floor()` for correct block position calculation.
- Fixed `BreakSpeed` event defaulting to `BlockPos.ZERO` when position is absent, which could falsely block mining at world origin.

### Resources
- Added missing `shock2.ogg` to the shock sound event in `sounds.json`.
- Removed empty `forge:ingots/steel` tag file.

## 1.2.1

### Bug Fixes
- Fixed startup crash (`UnsupportedOperationException`) caused by `Files.newDirectoryStream()` on Forge's `UnionFileSystem` when loading lock/lockpick type definitions from the mod JAR.

### Curios API Integration
- Added optional integration with [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) (v5.14.0+).
- The **Key Ring** can now be equipped in the **Charm** curio slot.
- Locks automatically check curio-equipped key rings when no matching key or key ring is found in hand.
- Right-clicking with an empty main hand opens the curio key ring's inventory GUI.
- Hand-held key rings are still checked first, preserving existing priority.
- Fully optional — the mod works normally without Curios installed.

## 1.2.0

### Tag-Based Lockable Blocks
- Blocks can now be marked as lockable using **block tags** in addition to the existing regex system.
- Added `locks:lockable` block tag, which includes `forge:chests`, `forge:barrels`, `c:chests`, and `c:barrels` out of the box.
- Modded chests and barrels that use community convention tags are now automatically lockable without needing custom regex patterns.
- Added `Lockable Tags` server config option to specify additional block tags whose members can be locked.
- The tag check runs before the regex fallback for better performance.

### Data-Driven Item Recognition
- Custom lock, lock pick, and key items registered via JSON configs are now **automatically recognized** without manually editing item tag JSONs.
- Items extending `LockItem`, `LockPickItem`, or `KeyItem` are detected via `instanceof` first, with the existing tag system preserved as a fallback for third-party mods.

### Misc
- Removed resolved FIXME on the lock enchantment category.
