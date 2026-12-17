# Changes to port from 1.12.2 to 1.20.1

Everything changed in the 1.12.2 build (Forge, `com.matoon.eternity`) since the "Death" commit (1fa9fec), for porting
to the 1.20.1 build. That covers commit 6d0cf97 ("Guide, Synths, Bug Fixes") and the uncommitted work after it.

**Version:** with these changes the mod is **2.3.0** (it was 2.0.0). Bump the 1.20.1 build to 2.3.0 as well:
the mod version (`build.gradle`, mods.toml, any `VERSION` constant) and the guide's `edition:` line in `index.txt`.

**Out of scope, do not port:**
- The Eternity logo PNG (an outside renderer; nothing in the repo).
- The synthezoid backport. That is everything in `soul/`, the cradle, chips, glasses and neural device, `SynthHud`,
  `RenderSynthezoid`, `SynthAbilities`, and the `synthezoids` config section. It came *from* 1.20.1.
- Anything else to do with Synthezoids, including the `synth.guide` pages and the Synthezoids guide category.
- The dev harness (`dev/ProjectShots.java`, `dev/guide_book.py`).

The 1.12.2 source is the reference for every item: file paths below are relative to `src/main/java/com/matoon/eternity/`
unless they start with `src/` or `docs/`. **Tested** means it was checked in game on 1.12.2. **Compiled only** means it
was not played.

---

## 1. Story and gameplay fixes (player reports)

### 1.1 Oath (chapter 1): soft-lock after an accidental double click. Compiled only
**Report:**
- The player double-clicked. The first click lifted the Tesseract and the second used it, which teleported them away.
- Hrafn died while they were gone.
- The journal stayed on "The Dead are up. Get the cube out of the barrow" forever.

**Cause:** the chapter only advanced (BROKEN → SEALED) if the lead player walked out through the barrow door in the
overworld. Leaving any other way left it stuck.

**Fixes, all in `story/Oath.java` unless noted:**
- **Use guard on the cube.** A new `Map<UUID, Long> liftedAt` is stamped when the player lifts the cube
  (`d.oath = BROKEN`). In `useItem`, a Tesseract use within 60 ticks (3 s) of lifting is swallowed: it returns true
  and does nothing, so a second click doesn't teleport.
- **Leaving by any means seals the barrow.** In `fight(...)` the seal condition is now
  `lead.dimension != overworld || (walked out of the door) || (not inside the barrow && more than 48 blocks from b.origin)`,
  still only when nobody else is inside. Previously it required the door exit and the overworld.
- **Hrafn's fight only advances while he's loaded.** `fight++` happens only when `h != null`, so he doesn't "fall"
  offscreen in an unloaded barrow.
- **Self-repair for saves that are already stuck.** A new `fellUnwatched(now)` is called in the BROKEN case of the tick:
  - It applies when `oath == BROKEN && seen("hrafn_fell") && !seen("mourned")`.
  - It sets `oath = SEALED`, `reopenAt = now`, sees the beat `never_sealed`, marks dirty and sends state to all.
  - The mourner (Death) then waits by him, and the scene plays when someone next goes down.
- **Journal** (`story/Journal.java`, SEALED case): if `seen("never_sealed") || seen("reopened")`, the goal is
  "Go back down into the barrow's hall." with the note "The fight below is over." The goal is no longer
  "opens again at dawn".

### 1.2 In-Betweener (Soul Stone riddles): feedback only, no logic change. Compiled only
The riddles were never meant to give the Soul Gem; the prize is 30 levels plus buffs. His last line, "Take it…",
read as the gem. Two files change:
- **`world/InBetweenerDialogue.java`, the BOON ending.** The last lines are now:
  - "Not the gem. Never the gem. But here: more than anyone's walked away with."
  - "Take it and go, before I change my mind."
- **`world/InBetweenerDirector.java`, after the boon is given.** A gold status (action bar) message: "His gift pours
  into you: thirty levels, and his strength for a while. The Soul Gem stays on his brow."
- **`world/InBetweenerDirector.touched`.** While he's behind unbroken glass, a right-click now shows the grey status
  "He's behind the glass. Step back, then come close, and he'll speak." and returns false. Clicking used to do
  nothing visible.

### 1.3 Grandmaster (chapter 6, Mind Stone): "he always cheats", "the Rule Book does nothing". Compiled only
The cheating is intended: the board can't be won, it has to be broken. The fixes make that discoverable and make the
reward visible. All in `world/GrandmasterDirector.java`:
- **Rule Book page 6, "RULE TWELVE":** "The board is mine, and so is everything on it. It may shift. Pieces may come and
  go.\n\nNothing on my board is sacred.\n\n...Except the board itself. Please don't hit the board."
- **The Rule Book can be read on the board.** The right-click-item cancel for the mover standing on the board now
  exempts `Items.WRITTEN_BOOK`.
- **Showing him the book.** If he has cheated (`cheats > 0`), it's not the Magus road, and the player holds a written
  book while clicking him in WAIT:
  - He says "Rule twelve. My board, my rules. If you don't like the board..."
  - Hint: "His eyes flick to the board under his pieces."
  - This replaces "Your move." in that case.
- **Strike hint.** In `beginCheat`, on every third cheat, when not on the Magus road and the board is still at full
  `integrity >= boardStrength` (nobody has struck it), the mover gets the hint "He'll never let you win on it. The
  board is only stone, cracked under his pieces: strike it."
- **Mind Stone reward (`stoneFalls`).**
  - **True stone already claimed** (e.g. pulled from creative): no silent nothing. The hint says "The stone on his
    board goes dark: the true Mind Stone is already held by <claimant>."
  - **Otherwise, with the player in the same world within 48 blocks:** the claimed stone goes straight into their
    inventory, or drops at their feet if it's full. The OMEN_SHIMMER sound plays and a light-purple broadcast reads
    "<name> now holds the Mind Stone."
  - **Otherwise:** it's dropped as before, plus a broadcast with coordinates: "The Mind Stone lies where the
    Grandmaster's board stood, at X Y Z." It used to fall silently, sometimes into a pit.
  - New helper `announce(text)`: a light-purple server-wide chat message.
- **Guide text updated to match:** `beings.guide` (Grandmaster story role) and `story.guide` (ch.6 step 9).

### 1.4 Journal after Tamarata (chapter 3). Compiled only
In `story/Journal.java`: if the player holds the Power Stone but the Champion is still `Phase.STRANDED`, the goal is
now "The Power Stone is yours, but the Champion is still adrift on Tamarata. Bring him a rocket (right-click him with
it): he owes you a word." It used to be "hear his word", which nothing triggers on its own.

### 1.5 Odin's Vault: a Tesseract dropped on death comes back. Tested
**Problem:** without keepInventory, dying in the vault (where you can't respawn) left the Tesseract, the only way back
in, on the vault floor.

**Fix, in `world/VaultDirector.java`:**
- **`onDrops(PlayerDropsEvent)` at LOW priority**, so anything else that claims a corpse's items runs first. If the
  player died in the vault dimension and isn't being snap-dusted (`SnapPowers.dusting(uuid)`), every drop whose item
  is the Tesseract is removed from the drops. Its NBT is appended to a list `eternityVaultCubes` in the player's
  persisted data (`PlayerPersisted` on 1.12).
- **`onRespawn(PlayerRespawnEvent)`:** if that list exists it's removed, and each stack goes back into the inventory,
  or drops at the player's feet if it's full. Plays a portal-travel sound (0.3, pitch 1.8) and sends the aqua chat
  line "The Tesseract did not stay in the vault. It has found you again."
- Only the Tesseract comes back. Everything else stays in the vault.
- **On 1.20.1:** use `LivingDropsEvent` and persisted data copied over in `PlayerEvent.Clone`, or a capability. The
  data must survive logging out on the death screen.
- **Supporting helper:** `stones/SnapPowers.java` gains `public static boolean dusting(UUID)`, true while a player is
  mid-dusting. Their items go into the dust and come back with them anyway.

### 1.6 Power Stone: a stale "last seen" sighting emptied the Champion's brow. Tested
**Report:**
- The player held a Power Stone, so the Champion correctly wore none.
- They deleted their copy, and the Champion then wore it.
- When the planet broke, Warlock still got the "his brow is empty" scene and never took the stone.

**Cause:**
- `RelicTracker` keeps `RelicLedger.lastSeen` (relic id → dimension, position, holder) so it can track relics in
  unloaded places.
- When the scanned spot is loaded and the relic isn't there, the sighting was skipped but **not removed**.
- After the player left for Tamarata, the old overworld spot unloaded and the sighting came back as a candidate.
- `powerElsewhere()` (it sets `powerSeen`) flipped to true. `ChampionDirector.wearsStone()` and `Arena.takeable()`
  went false while the Champion's model still showed the stone.

**Fix, in `world/RelicTracker.rescan()`:**
- **Iterate `lastSeen` with an iterator.** For each sighting whose relic wasn't found this scan:
  - **Holder is set and that player is offline:** keep it as a candidate, even if the spot is loaded. They're
    carrying it.
  - **Holder is set and online, or the spot is loaded:** the relic is gone (destroyed or deleted). Remove the
    sighting and mark the ledger dirty.
  - **Otherwise** (spot unloaded, no online holder): keep it as a candidate.
- **Relics in the snap's dust now count as found.** Before the ledger step, every item in dust records is scanned:
  - The records are `TheDusted`'s, plus the in-flight `DUSTING` and `RETURNING` maps.
  - Each counts as found at the record's `Dim/X/Y/Z`, via the new
    `SnapPowers.forEachDustedItem(server, BiConsumer<NBTTagCompound record, ItemStack>)`.
  - `stones/TheDusted.java` gains a package-private `records()` accessor.
  - Without this, a dusted player's stone would be forgotten and the Champion would grow a duplicate.
- This also fixes the same stale-sighting problem for the Soul Gem (`soulElsewhere` / In-Betweener) and every other
  relic.

### 1.7 The Champion talks on a loop during the Warlock fight. Compiled only
**Cause:**
- `Arena.stranded(...)` silenced the stranded Champion only while `fighting()`, which requires Warlock to be *armed*
  (holding the stone).
- In the stoneless variant of the fight, the Champion alternated his last two lines every 8–12 s.

**Fixes:**
- **`story/Arena.java` `stranded`:** it also returns true (silent) while `warlock` is non-null, not dead, in the
  Champion's world, and not in `State.RETREAT`, armed or not.
- **`world/ChampionDirector.java` `stranded`:** after he has said the last line of his set, the next line waits
  2400–3600 ticks (2–3 min), not 160–240. So after the first pass he repeats only now and then.

---

## 2. Server-authoritative config and feature switches. Mostly compiled only

### 2.1 Config sync (`ConfigSync.java`, `network/MsgConfig.java`)
- **On login**, the server reflects every `EternityConfig` field except the `client` section into NBT and sends it
  (`MsgConfig`).
- **On a remote server**, the received values replace the player's own while connected. A snapshot of the player's
  own values is restored on disconnect.
- **The integrated server or LAN host** shares one set, so nothing is swapped there.
- **Trap:** Forge's `ConfigManager.sync` writes the current field values to the file. `ConfigSync.synced(Runnable)`
  swaps the player's own values back in around every GUI-driven sync (EternityConfig's `onConfigChanged` now calls
  `ConfigSync.synced(() -> ConfigManager.sync(...))`), so the server's values never get saved into the player's file.
  On 1.20.1 the ForgeConfigSpec SERVER/COMMON split plus syncing may make most of this native: keep the *behaviour*
  (server decides everything except client presentation).
- **`/eternity config reload`** (op): re-reads `config/eternity.cfg` and re-sends it to everyone. On 1.12 this reflects
  into ConfigManager's private `CONFIGS` map. Dimension ids still need a restart.
- The `client` section's comment now says each player keeps their own values on a server, and every other section is
  the server's.

### 2.2 New switches (all server-side unless marked client)
| Key | Gate |
|---|---|
| `relicTracker` (top level) | `RelicTracker.point`: when off, every needle that was pointing is sent an empty target once, then nothing is pointed |
| `guideBook` (top level) | the Eternity Guide handout on first join (see 3.2) |
| `roaming.enabled` | **Eternity master switch.** `Director` tick returns early when off. `Reckoning` won't call him. One already here vanishes. An end of the world already under way runs its course |
| `story.enabled` (comment widened) | stops the story even mid-way. `Oath` tick returns whenever off, not only while DORMANT. Also gated: `Arena` (Warlock heist/arrival), `MagusFight`, `VaultStory` tick, and `Sovereign` (station lights, doors and sleepers still run; nobody speaks or rises) |
| `stones.scars` | `SnapScars`: no snap scar |
| `stones.gauntletWear` | `GauntletWear`: no wear |
| `stones.timeStone` | `AbilityBendTime` / `AbilityResetTime` do nothing |
| `stones.mindControl` | `AbilityMindControl` does nothing |
| `vault.destroyer` | no Destroyer spawned in the niche. A dormant one is removed. `wake()` refuses. One already awake fights on |
| `vault.einherjar` | guards not posted |
| `vault.destroyerArmor` | the fallen Destroyer can't be claimed ("It is only metal now.") or entered ("It won't open for you.", `EntityDestroyerArmor`) |
| `vault.fimbulwinter` | `Fimbulwinter`: the Casket can't release the full winter (it still breathes frost) |
| `client.fightMusic` (client) | `FightMusic`: the wanted track is null when off |
| `client.ambientSounds` (client) | Mod sounds in the AMBIENT category: Eternity's drone/wind/whispers, Nexus and Star Chamber hum, vault groans. `ClientSettings` drops them in `PlaySoundEvent`. `LoopSound` stops already-playing ones. `VaultClient` skips groans. Volume already follows the Ambient/Environment slider |

Every key is documented on the config page in `reference.guide`.

---

## 3. The Eternity Guide (in-game wiki plus HTML)

### 3.1 The guide itself. Tested
- **Source:**
  - Markup pages live in `src/main/resources/assets/eternity/guide/*.guide`, listed in `guide/index.txt`.
  - The format is documented in `docs/GUIDE_FORMAT.md`: pages, links `[[id]]`, folds `+++`, tips `?>`, tables,
    spoilers `||…||`, commands with Copy/Chat buttons, icons, models and photographs.
  - About 111 pages in categories: Start Here, Eternity, Relics, Infinity Stones, The Story › Book I, Cosmic Beings,
    Places (with an Odin's Vault group), Synthezoids (out of scope), Multiplayer, Reference.
  - A category with " / " is a group inside the previous category. Book II pages will go in `The Story / Book II`.
- **Edition line:** `index.txt` `edition:` currently reads "Eternity 2.3.0 for Minecraft 1.12.2 (Forge)". On 1.20.1,
  change this line (and the version tag it feeds). Content needs reviewing for 1.20.1 differences.
- **`guide/Guide.java`:** the parser, shared by game and HTML.
- **`client/gui/GuiGuide.java`:** the in-game screen.
  - **Look:** Bedrock Edition UI style themed to the mod. Chunky dark panels with black edges, buttons with a lip that
    press down, pixel font at whole scales only. The mod's gold border with corner diamonds goes round the modal,
    with two lights chasing round it and pulsing violet corner gems.
  - **Layout:** a compact accordion sidebar (one category open at a time, groups as sub-dropdowns). A version tag in
    the top bar.
  - **Navigation:** back/forward (buttons, mouse side buttons, Alt+Left/Right), search (Ctrl+F or just type; Enter
    opens the top result), hover previews on links.
  - **Spoilers:** scrambled until clicked. Story pages sit behind a "Story spoilers ahead" gate.
  - **Editing:** F5 reloads pages.
  - **Pause:** pauses single player. Animations are timed by its own ticks, because the partial tick freezes while
    paused.
  - **Backdrop:** a plain dim behind the modal. The user found galaxies behind it "too much".
- **`client/gui/GuideModels.java`:** live 3D renders of beings and items in banners and tiles. They turn, and spin a
  full circle on hover. Wrap each draw in a GL state snapshot/restore, because some renderers leak state (Eternity's
  turned everything after it black). Order and Chaos can't render in a GUI, so their pages use item icons.
- **`client/gui/CosmicSky.java`:** the creative tab's nebula, twinkling stars and four-point sparks as a seamless
  tile, plus the turning galaxy sprite. Used inside banners and tiles. Extracted from `EternityTabArt`, whose two
  noise helpers became non-private. Keep galaxies beside models and logos, not behind them.
- **`guide/GuideHtml.java`:** exports everything to one self-contained HTML file, `docs/eternity-guide.html`.
  - Same look and sidebar, with model photographs from `assets/eternity/guide/art/*.png`.
  - Gradle task `guideHtml` builds it and reports broken links.
  - In game, the Save button or `/eternity guide save` writes the file to the game folder and opens it.
- **Command:** `/eternity guide [page|save]` opens the guide (`network/MsgOpenGuide`). It is the **only** `/eternity`
  subcommand that doesn't need op. `checkPermission` allows everyone, `execute` checks op for everything else, and
  tab completion shows only `guide` to non-ops.
- **Open question for the user:** command blocks in the guide have a "Chat" button that pre-fills the command. Test
  commands such as `/eternity tribunal summon` are among them. A player in single player with cheats on sent
  themselves to the Living Tribunal this way. Hiding Chat on op-only commands, or asking for confirmation, was
  suggested and not yet decided.

### 3.2 The Eternity Guide book item. Tested
- **`item/ItemGuideBook.java`:**
  - Registry name `eternity:guide_book`, translation key `item.eternity.guide_book.name=Eternity Guide`.
  - Stack size 1, UNCOMMON rarity, in the Eternity creative tab (first item).
  - Tooltip: light purple "Everything the mod holds, and how to find it." and grey "Use: read".
- **Right-click** (server side) sends `MsgOpenGuide`, which opens the guide where it was last left.
- **Handout:** on `PlayerLoggedInEvent`, if `EternityConfig.guideBook` is on and the persisted flag
  `eternity.guideGiven` isn't set, the flag is set and the book is given (dropped if the inventory is full).
  - It's given once per player, ever: death or throwing it away doesn't give another.
  - Existing players get one on their first login after updating.
- **Assets:** `models/item/guide_book.json` and `textures/items/guide_book.png`, a purple tome with a gold border and
  a star, painted by `dev/guide_book.py`. Reuse the PNG.
- **Registered** first in `item/EternityItems.java`.
- **Guide text:** `home.guide` (how to open it) and `reference.guide` (the `guideBook` key).

---

## 4. Not changed, but answered (for context)
- "Players come back as zombies or skeletons": nothing in the 1.12 mod or its dependencies does that. It was probably
  another mod in their pack.
- "How does Eternity die": already covered in the guide.
