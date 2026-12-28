# Bots for modpack authors

You can turn zombies, skeletons, piglins and other mobs of a person's size into soldiers that fight
with NTM's guns, sort them into groups and tiers, set who fights whom, and have them raid players
under the conditions you choose. Mobs that come into the world by themselves can become such soldiers
too. It is all done with JSON files; no other mod is needed.

Nothing changes until you add files of your own: the mod's examples are switched off.

- [Quick start](#quick-start)
- [Where the files go](#where-the-files-go)
- [Which mobs can be bots](#which-mobs-can-be-bots)
- [Tiers](#tiers-bot_tier), [groups](#groups-bot_group), [factions](#factions-bot_faction), [raids](#raids-bot_raid)
- [Mobs that come by themselves](#mobs-that-come-by-themselves-bot_takeover), such as NTM's own FBI raid
- [Conditions](#conditions-when), [events](#events-on), [what follows](#what-follows-then)
- [Commands](#commands): starting a raid from a function, a quest or a command block
- [When a raid does not come](#when-a-raid-does-not-come)
- [Limits of the server](#limits-of-the-server)

## Quick start

1. Run `/armsai pack example`. It writes the examples to `config/ntmgunfeel/pack`.
2. Open `config/ntmgunfeel/pack/data/example/ntmgunfeel/bot_raid/steel_hunters.json` and change
   `"enabled": false` to `true`.
3. Run `/reload`.

Now three zombies and a skeleton commander come at night to a player in a full set of steel armour,
once in three days. To see them at once, whatever the hour: `/armsai raid start example:steel_hunters`.

These are the four files behind it. A tier for the zombies:

`data/example/ntmgunfeel/bot_tier/conscript.json`
```json
{
  "danger": 1,
  "skill": "recruit",
  "weapons": [
    { "item": "hbm:gun_g3", "weight": 1 }
  ],
  "magazines": 3,
  "grenades": 0
}
```

A tier for their commander:

`data/example/ntmgunfeel/bot_tier/veteran.json`
```json
{
  "danger": 3,
  "skill": "veteran",
  "weapons": [
    { "item": "hbm:gun_g3", "weight": 3 },
    { "item": "hbm:gun_stg77", "weight": 1 }
  ],
  "armor": "steel",
  "magazines": 5,
  "grenades": 2,
  "health_multiplier": 1.5
}
```

The group:

`data/example/ntmgunfeel/bot_group/night_patrol.json`
```json
{
  "faction": "example:undead",
  "tier": "example:conscript",
  "members": [
    { "entity": "minecraft:zombie", "count": 3 },
    { "entity": "minecraft:skeleton", "count": 1, "tier": "example:veteran", "leader": true, "name": "Commander" }
  ]
}
```

And the raid:

`data/example/ntmgunfeel/bot_raid/steel_hunters.json`
```json
{
  "enabled": true,
  "groups": [
    { "group": "example:night_patrol" }
  ],
  "when": {
    "dimension": "minecraft:overworld",
    "time": "night",
    "wears": ["hbm:steel_helmet", "hbm:steel_plate", "hbm:steel_legs", "hbm:steel_boots"]
  },
  "cooldown": { "days": 3, "per": "player" },
  "spawn": { "distance": { "min": 48, "max": 80 }, "hidden": true },
  "limit": { "alive": 1 },
  "end": { "after_minutes": 20 }
}
```

The faction, `example:undead`, is [further down](#factions-bot_faction).

### The same mob in two groups, two groups in one raid

A zombie is a conscript in `night_patrol`. In another group it can be a veteran:

`data/example/ntmgunfeel/bot_group/zombie_guard.json`
```json
{
  "faction": "example:undead",
  "tier": "example:veteran",
  "members": [
    { "entity": "minecraft:zombie", "count": { "min": 4, "max": 6 } }
  ]
}
```

A raid may bring several groups, and a group may be in several raids. Here the guard always comes,
twice over, and the patrol joins it half of the time:

`data/example/ntmgunfeel/bot_raid/fallout_siege.json`
```json
{
  "enabled": true,
  "groups": [
    { "group": "example:zombie_guard", "times": 2 },
    { "group": "example:night_patrol", "chance": 0.5 }
  ],
  "when": {
    "day": { "min": 20 },
    "radiation": { "min": 200 },
    "any_of": [
      { "thundering": true },
      { "time": "night" }
    ]
  },
  "chance": 0.25,
  "cooldown": { "days": 7, "per": "world" },
  "spawn": { "distance": { "min": 64, "max": 96 }, "hidden": true },
  "limit": { "alive": 1, "bots": 24 },
  "end": { "after_minutes": 30 }
}
```

## Where the files go

`data/<namespace>/ntmgunfeel/<kind>/<name>.json`, where the kind is `bot_tier`, `bot_group`,
`bot_faction`, `bot_raid` or `bot_takeover`. The file above is called `example:night_patrol` everywhere else.

The `data` folder can be in any of these:

- `config/ntmgunfeel/pack/data`: the simplest for a modpack, nothing else is needed;
- a data pack, or a mod's jar;
- `kubejs/data`, if the pack has KubeJS.

When two of them have a file of the same name, the one in `config/ntmgunfeel/pack` counts.

`/reload` reads the files again. A mistake is told in the game's log and to operators in chat, with
the file, the place in it and what was expected; `/armsai pack check` shows them all again. A file
with a mistake is left out, the others work. A field the mod does not know is only a warning.

Within a namespace the namespace may be left out: in `data/mypack/…`, `"tier": "guard"` is
`mypack:guard`. Mobs, items and blocks without one are Minecraft's, guns are NTM's. A name that
starts with `_`, such as `"_comment"`, is yours: the mod skips it. `neoforge:conditions` work as in
any other data file, for example to load a file only with some mod installed.

## Which mobs can be bots

Any mob that walks on the ground, is grown up, 1.5 to 2 blocks tall and at most 0.9 of a block wide:
zombies, husks, drowned, skeletons, strays, piglins, zombified piglins, NTM's FBI agents and undead
soldiers, and other mods' mobs of that size. Pick those with a person's body: a creeper is of the
right size and would be taken, but it has no hands to show the gun in.

The AI goes through doors, hides behind walls and looks over them as a person does, so others are
refused, with the reason in the log:

- **anything taller than 2 blocks, with no exceptions. The wither skeleton is 2.4 blocks tall and
  cannot be a bot;** nor can the enderman or the iron golem;
- spiders, slimes, most animals: too low or too wide;
- babies; whatever flies or swims.

Good to know:

- Undead bots burn in daylight like any others. Give them a helmet if they are to come by day.
- While the AI has a mob, its own habits are off: a skeleton does not run from wolves, a piglin does
  not care for gold and does not turn into a zombified one, a zombie does not turn into a drowned.
  `/armsai release` gives the mob all of it back, with the things it carried.
- A bot stays in the world as long as it lives, like a named mob. Its group, tier, gun, rounds and
  health are kept when its chunk is unloaded and when the server restarts.
- What a bot was given does not drop when it dies, unless `drop_chance` says so.

## Tiers: `bot_tier`

How well a bot is armed and how well it fights. Every field may be left out; what no file says is as
the server's settings have it.

| Field | Example | |
|---|---|---|
| `danger` | `3` | a number for your own order of the tiers; it changes nothing in the fight |
| `mobs` | `["minecraft:husk"]` | mobs that are of this tier when their group names none |
| `skill` | `"veteran"` | `recruit`, `regular`, `veteran`: how fast and how straight it shoots |
| `weapons` | `[{ "item": "hbm:gun_g3", "weight": 3, "ammo": "r762_ap" }]` | one of these guns, the heavier the weight the oftener; `ammo` may be left out |
| `armor` | `"steel"` | a set by its name, `"none"`, or `{ "head": "minecraft:iron_helmet", "chest": "steel", "legs": "none" }` |
| `magazines` | `5` | spare magazines, or `"infinite"` |
| `grenades`, `smokes` | `2` | how many it carries |
| `health_multiplier` | `1.5` | times the mob's own health |
| `drop_chance` | `0.05` | the chance, for each thing it was given, that it drops |
| `role` | `"medic"` | `rifle`, `base`, `supplier`, `marksman`, `grenadier`, `medic`; without it, by the gun |
| `senses` | `{ "view_range": 64, "fov": 120, "hearing": 1, "reaction_ticks": 10, "wait_seconds": 5, "search_seconds": 30 }` | how far and how wide it sees, how well it hears, how soon it reacts, how long it waits for and looks for someone out of sight |

A bot needs a gun: either its tier names one or the mob already holds one of NTM's.

## Groups: `bot_group`

Who comes together.

| Field | |
|---|---|
| `faction` | whose side they are on; without it the group is a side of its own that fights players |
| `tier` | the tier of the members that name none |
| `members` | a list: `entity`, `count` (a number or `{ "min": 4, "max": 6 }`), and if you like `tier`, `name`, `leader` |

A member can also have any field of a tier (`"weapons"`, `"armor"`, `"health_multiplier"`…): it
counts over the tier's.

The tier of a bot is the first of these that is there: its member's, its group's, the one whose
`mobs` names it.

## Factions: `bot_faction`

Whom a side fights: `ally`, `neutral` or `hostile`.

`data/example/ntmgunfeel/bot_faction/undead.json`
```json
{
  "name": "Undead Army",
  "relations": {
    "players": "hostile"
  },
  "default_relation": "neutral"
}
```

In `relations` you can name `players`, another faction, or a team of the game's own as `team:red`.
`default_relation` is for everyone else. A faction's own are always allies.

`data/mypack/ntmgunfeel/bot_faction/guards.json`
```json
{
  "name": "Town Guards",
  "relations": {
    "players": "ally",
    "team:bandits": "hostile",
    "example:undead": "hostile"
  }
}
```

When two sides say different things of each other, the worse one counts. A neutral side fights back
for a minute when it is hurt. Relations are between bots and players, and between bots; ordinary
mobs and villagers are not part of them. Bots brought in with `/armsai spawn fbi` have no faction and
take sides by the game's teams, as before.

## Raids: `bot_raid`

| Field | Without it | |
|---|---|---|
| `enabled` | `true` | |
| `groups` | needed | a list of `{ "group": …, "times": 1, "chance": 1 }`, or simply of names |
| `on` | `"interval"` | the [events](#events-on) that have the raid looked at |
| `when` | always | the [conditions](#conditions-when) |
| `chance` | `1` | with `interval`, thrown once a day while the conditions hold; with an event, each time |
| `cooldown` | 1 day, `player` | `{ "days": 3, "per": "player" }` or `"world"`: Minecraft's days, 20 minutes each; a night slept through counts |
| `spawn` | 48 to 80, hidden | `{ "distance": { "min": 48, "max": 80 }, "hidden": true }` |
| `limit` | 1 | `{ "alive": 1, "bots": 24 }`: raids of this kind at once in the world, mobs in one raid |
| `end` | 20 minutes, 192 blocks | `{ "after_minutes": 20, "distance": 192 }` |
| `then` | nothing | [what follows](#what-follows-then) |

A raid comes to one player. Hidden means that no player sees the place: there is something in
between, or, in the open, nobody is looking that way. If there is no such place, the raid is tried
again a little later. It never comes to a player who is dead, in creative or spectator mode, nor in
a peaceful world.

A raid is **won** when all of its mobs are down. It is **lost** when its time is up or the player has
been far away for half a minute; then the mobs leave as soon as nobody sees them. Leaving the game
does not reset anything: cooldowns and raids that are on are saved with the world.

## Mobs that come by themselves: `bot_takeover`

A raid brings mobs of its own. A takeover changes those that come anyway: a mob that the game, a
spawner, a structure or another mod puts into the world becomes one of your group as it appears.

The example gives the mod's AI to the agents of **NTM's own FBI raid**. Without it they fight as NTM
has them. The raid itself is turned on and set in NTM's settings (its `mob_config`, the part `raids`):
when it comes, to whom and with how many agents stays NTM's. This file only changes who comes. Set
`enabled` to `true` to have it so:

`data/example/ntmgunfeel/bot_takeover/ntm_fbi_raid.json`
```json
{
  "enabled": false,
  "mobs": "hbm:entity_fbi",
  "spawned": "event",
  "group": "example:fbi_agents",
  "hunt": true
}
```

`data/example/ntmgunfeel/bot_group/fbi_agents.json`
```json
{
  "faction": "example:fbi",
  "members": [
    { "entity": "hbm:entity_fbi" }
  ]
}
```

`data/example/ntmgunfeel/bot_faction/fbi.json`
```json
{
  "name": "FBI",
  "relations": {
    "players": "hostile"
  },
  "default_relation": "neutral"
}
```

The agents keep the guns and the armour NTM gave them, because the group names none. Give the group a
`tier`, or its member `weapons` and `armor`, and they come with those instead. NTM's FBI drones fly,
so they stay NTM's; the agents still smash machines as NTM has it.

| Field | Without it | |
|---|---|---|
| `enabled` | `true` | |
| `mobs` | needed | which mobs: an id, a `#tag`, or a list of them |
| `group` | needed | the group they join: its faction, its tier, and the member line for this mob if it has one |
| `spawned` | any way | how they appeared, one word or a list, see below |
| `when` | always | the [conditions](#conditions-when) |
| `chance` | `1` | the share of them that is taken |
| `hunt` | `false` | they know from the start where the nearest player is, as the mobs of a raid do |

Another one, for husks of the desert at night:

`data/mypack/ntmgunfeel/bot_takeover/desert_bandits.json`
```json
{
  "mobs": ["minecraft:husk"],
  "spawned": ["natural", "reinforcement"],
  "group": "desert_bandits",
  "when": {
    "day": { "min": 10 },
    "biomes": "desert"
  },
  "chance": 0.2
}
```

`data/mypack/ntmgunfeel/bot_group/desert_bandits.json`
```json
{
  "tier": "example:conscript",
  "members": [
    { "entity": "minecraft:husk" }
  ]
}
```

- **It is decided once**, as the mob first appears, and never again: not when its chunk is loaded, not
  when you change the files, not in another dimension. Mobs that were there before stay as they are;
  `/armsai take` is for those.
- The conditions are asked of the nearest player in the mob's dimension; those of the place (`y`,
  `light`, `can_see_sky`, `biomes`, `structures`, `blocks_near`, `distance_to`, `chunk_radiation`,
  `pollution`) and the place of a `predicate` and a `function` are the mob's. With no player in the
  dimension, only a takeover without `when` works.
- If several takeovers are about the same mob, the first by name whose rules all hold has it.
- What the mob has stays its own unless the group gives something in its place. It needs one of NTM's
  guns from either. Unlike the mobs of a raid it disappears far from players, if its kind does.
- The [limit on living bots](#limits-of-the-server) counts these too. A mob over the limit stays an
  ordinary one.
- `/armsai takeover list` tells how many mobs each takeover took, how many it left, and why;
  `/armsai takeover check <takeover> <mob>` tells it of one mob.

The ways a mob appears, in the game's own words: `natural`, `chunk_generation` (with new land),
`structure`, `spawner`, `trial_spawner`, `patrol`, `reinforcement`, `jockey`, `breeding`,
`conversion` (it turned from another mob), `mob_summoned` (by another mob), `triggered`, `event` (NTM's
raids), `command` (`/summon` without data), `spawn_egg`, `dispenser`, `bucket`. Not every mod says how
it made a mob: such a one is `unknown`, and so is one of `/summon` with data. If `spawned` does not let
through a mob you expected, `/armsai takeover check` shows its word.

## Conditions: `when`

All of them must hold. Conditions can be joined with `any_of`, `all_of` and `not`:

`data/mypack/ntmgunfeel/bot_raid/ambush.json`
```json
{
  "groups": ["example:night_patrol"],
  "when": {
    "dimension": "overworld",
    "any_of": [
      { "time": "night" },
      { "thundering": true, "not": { "biomes": "#minecraft:is_ocean" } }
    ],
    "has": [
      "hbm:ingot_uranium",
      { "item": "#c:ingots/steel", "count": 32 }
    ],
    "raids_won": { "example:steel_hunters": 1 }
  }
}
```

Where a number is expected you can write `5` or a range: `{ "min": 5 }`, `{ "max": 9 }`,
`{ "min": 5, "max": 9 }`. Where the table says "count", a plain number means that many or more. A
name with `#` is a tag.

**The world**

| Condition | Example | Holds when |
|---|---|---|
| `dimension` | `"the_nether"` | the player is in it (or in one of a list) |
| `time` | `"night"`, `"day"`, `{ "min": 13000, "max": 18000 }` | it is that time; a range may go over midnight |
| `day` | `{ "min": 20 }` | the world is that many days old |
| `moon_phase` | `0` | 0 is the full moon, 4 the new moon |
| `raining`, `thundering` | `true` | |
| `difficulty` | `["normal", "hard"]` | it is one of these |
| `players_online` | `{ "min": 2 }` | |

**The place**

| Condition | Example | Holds when |
|---|---|---|
| `y` | `{ "max": 40 }` | the player is at this height |
| `light` | `{ "max": 7 }` | the light at the player's feet |
| `can_see_sky` | `true` | nothing is over the player's head |
| `biomes` | `["desert", "#minecraft:is_forest"]` | the player is in one of these |
| `structures` | `"#minecraft:village"` | the player is inside one of these |
| `blocks_near` | `{ "block": "hbm:machine_press", "radius": 16, "count": 2 }` | count; that many of the blocks are this near (radius up to 32) |
| `bed_distance` | `{ "max": 100 }` | blocks to the player's own respawn point; with none in this dimension it never holds |
| `distance_to` | `{ "x": 0, "z": 0, "blocks": { "max": 500 }, "dimension": "overworld" }` | the player is this near to the place; `y` and `dimension` may be left out |
| `chunk_radiation` | `{ "min": 10 }` | NTM's radiation of the chunk |
| `pollution` | `{ "soot": 50 }` | count; NTM's pollution there: `soot`, `poison`, `heavy_metal`, `fallout` |

**The player**

| Condition | Example | Holds when |
|---|---|---|
| `wears` | `["hbm:steel_helmet", "hbm:steel_plate"]` | all of these are worn |
| `holds` | `["hbm:gun_g3", "#minecraft:swords"]` | one of these is in either hand |
| `has` | `{ "item": "hbm:ingot_uranium", "count": 8 }` | count; all of these are in the inventory |
| `health`, `food`, `level` | `{ "min": 10 }` | health points, food points, experience level |
| `effects` | `"minecraft:poison"` | all of these are on the player |
| `gamemode` | `"survival"` | `survival` or `adventure` |
| `team` | `"red"` | the player is in this team, or in one of a list |
| `radiation` | `{ "min": 200 }` | the player's own dose, in RAD |

**How far the player has come**

| Condition | Example | Holds when |
|---|---|---|
| `advancements` | `["story/mine_stone", "story/smelt_iron"]` | all of these are done |
| `quests` | `"0A1B2C3D4E5F6071"` | all of these quests or chapters are done by the player's team; needs FTB Quests, the id is as its editor copies it |
| `stage` | `"steel_age"` | the player has this stage, or one of a list; the stages of KubeJS are the player's tags |
| `tag` | `"hunted"` | the player has this tag of `/tag`, or one of a list |
| `scores` | `{ "fame": { "min": 10 } }` | count; the player's scores in these objectives of `/scoreboard` |
| `recipes` | `"minecraft:clock"` | all of these are in the recipe book |
| `stats` | `{ "minecraft.crafted:minecraft.clock": 2 }` | count; statistics, named as `/scoreboard objectives add` names them |
| `kills` | `50`, `{ "zombie": 10, "#minecraft:raiders": 1 }` | count; mobs killed, in all or by kind |
| `deaths` | `{ "max": 3 }` | |
| `play_hours` | `{ "min": 5 }` | real hours in this world |

**The raids before**

| Condition | Example | Holds when |
|---|---|---|
| `raids_came`, `raids_won`, `raids_lost` | `2`, `{ "example:steel_hunters": 1 }` | count; that many of them came to this player, were won or lost |
| `days_since_raid` | `{ "example:steel_hunters": 5 }` | count; days since it came to this player; if it never came, this never holds |
| `raid_active` | `"example:steel_hunters"` | it, or one of a list, is on somewhere now |

**Your own**

| Condition | Example | Holds when |
|---|---|---|
| `predicate` | `"mypack:stormy"` | all of these predicates of a data pack pass, asked at the player |
| `function` | `"mypack:is_due"` | all of these functions return something other than 0; run as the player |

The mod asks the cheap ones first and stops at the first that does not hold, so a slow `function`,
`structures` or `blocks_near` costs little next to a `time` or a `dimension`.

Another mod can add its own with `Conditions.register("othermod:thing", …)`; so can it with events
(`Trigger.register`) and actions (`Action.register`).

## Events: `on`

By default the raid is looked at every few seconds for every player. With `on` it is looked at when
something happens to the player; the conditions, the cooldown and the limits are asked then too. One
event, or a list of them; each a name, or an object that narrows it down.

`data/mypack/ntmgunfeel/bot_raid/revenge.json`
```json
{
  "groups": ["example:zombie_guard"],
  "on": [
    { "event": "kill", "entity": "#minecraft:raiders" },
    { "event": "raid_won", "raid": "example:steel_hunters" }
  ],
  "chance": 0.3
}
```

| Event | Narrowed by | When |
|---|---|---|
| `interval` | | from time to time; what you get without `on` |
| `command` | | never by itself, only by a command or another raid |
| `advancement` | `advancement` | the player got it |
| `quest` | `quest` (needed) | a quest or a chapter of FTB Quests is done; noticed within five seconds |
| `craft` | `item` | the player crafted it |
| `place` | `block` | the player placed it; NTM's machines too |
| `kill` | `entity`, `faction` | the player killed such a mob, a bot of this side |
| `enter_dimension` | `dimension` | |
| `enter_biome` | `biome` | noticed within five seconds |
| `enter_structure` | `structure` | noticed within five seconds |
| `wake` | | the player got out of bed |
| `death` | | the player died; the raid waits up to a minute for the player to be back |
| `raid_won`, `raid_lost` | `raid` | a raid on this player is over |

## What follows: `then`

Lists of actions for when the raid comes (`start`), is won (`win`) or lost (`lose`). They are done
for the raid's player.

`data/mypack/ntmgunfeel/bot_raid/first_wave.json`
```json
{
  "groups": ["example:night_patrol"],
  "then": {
    "start": { "message": { "text": "Something moves in the dark…", "color": "red" } },
    "win": [
      { "loot": "minecraft:chests/simple_dungeon" },
      { "add_tag": "beat_first_wave" },
      { "raid": "second_wave", "after_seconds": 60 }
    ],
    "lose": { "command": "say @s got away" }
  }
}
```

`data/mypack/ntmgunfeel/bot_raid/second_wave.json`
```json
{
  "groups": ["example:zombie_guard"],
  "on": "command"
}
```

| Action | |
|---|---|
| `command` | a command, run as the player with an operator's rights (level 2) and no answer in chat |
| `function` | a data pack's function, run the same way |
| `message` | a text or a text component, to the player's chat |
| `loot` | a loot table's items, into the inventory |
| `add_tag`, `remove_tag` | the player's tag, which is a stage of KubeJS too |
| `raid` | another raid, `after_seconds` later; `"check": true` asks its own conditions and cooldown, otherwise it simply comes |

## Commands

They need permission level 2 and work from anywhere a command does: the chat, a command block, a
function, a quest's reward, `server.runCommand` in KubeJS. Each answers with a number for
`execute store result`.

| Command | Answers with |
|---|---|
| `/armsai raid start <raid> [<players>] [at <pos>]` | how many mobs came, 0 if none. **Asks nothing**: not `enabled`, not the conditions, not the cooldown. At a place out of every player's simulation distance it does not come |
| `/armsai raid try <raid> [<players>]` | the same, but the raid comes only if its conditions, chance, cooldown and limits let it |
| `/armsai raid check <raid> [<player>]` | 1 if it may come now; shows every rule and what is so |
| `/armsai raid stop [<raid>]` | how many raids were ended |
| `/armsai raid list` | how many raids are on |
| `/armsai spawn group <group> [at <pos>]`, `… <group> <players>` | how many mobs came |
| `/armsai take <targets> [<group>]` | how many mobs that are already there became bots |
| `/armsai release <targets>` | how many bots became ordinary mobs again |
| `/armsai takeover check <takeover> <mob>` | 1 if a mob like this one would be taken now; shows every rule and what was decided of it |
| `/armsai takeover list` | how many mobs were taken since the server started |
| `/armsai pack list`, `check`, `example`, `balance` | records read; mistakes; files written; items of [the balance](balance-tuning.md) changed |

With no player named, a raid comes to the one who runs the command, else to the nearest player.
The server's limit on living bots holds for all of them.

A function that starts a raid and tells everyone if it came:

`data/mypack/function/alarm.mcfunction`
```mcfunction
execute store result score #came raids run armsai raid start example:steel_hunters @p
execute if score #came raids matches 1.. run say They are coming!
```

A quest of FTB Quests: add a reward of the type Command, turn its elevated permissions on and give it

```
/armsai raid start example:steel_hunters {p}
```

To have the quest itself bring the raid with its conditions asked, leave the reward out and write
`"on": { "event": "quest", "quest": "<id>" }` in the raid.

In a KubeJS server script:

```js
BlockEvents.broken('minecraft:spawner', event => {
  event.server.runCommandSilent(`armsai raid try mypack:revenge ${event.player.username}`)
})
```

## When a raid does not come

`/armsai raid check <raid> <player>` lists every rule, green or red, with what you asked for and what
is so now:

```
example:steel_hunters and Steve, looked at interval:
  yes  enabled: true  (now: true)
  yes  a player a raid may come to  (now: yes)
  yes  limit: at most 1 of it at once  (now: 0 on now)
  NO   cooldown: 3 days for each player  (now: it came 1.2 days ago)
  …
  NO   time: night  (now: 6000 (day))
```

If the raid is not in the list at all, `/armsai pack check` tells what is wrong with its file.

## Limits of the server

In `config/ntmgunfeel/server.properties` (not on the settings screen):

| Key | Default | |
|---|---|---|
| `aiRaidBots` | `48` | the most bots of your groups alive at once in the whole world |
| `aiRaidBotsPlayer` | `24` | the most of them in the raids on one player |

A raid that does not fit waits until there is room for all of it; a mob that comes by itself and does
not fit stays an ordinary one. Each bot costs the server more than
an ordinary mob, so raise these with care.
