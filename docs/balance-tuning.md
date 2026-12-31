# Tuning the balance

Every gun, round, blade, grenade, mine, turret, suit of armour, medicine and mob in the mod's balance
can be changed on its own with a small JSON file. No other mod is needed.

- [Quick start](#quick-start)
- [Where the files go](#where-the-files-go)
- [What can be changed](#what-can-be-changed)
- [Damage to mobs](#damage-to-mobs)
- [Names](#names)
- [Good to know](#good-to-know)

## Quick start

1. Make the file `config/ntmarms/pack/data/mypack/ntmarms/balance/my_changes.json`:

```json
{
  "guns": {
    "hbm:gun_g3": { "damage": 1.2 }
  }
}
```

2. Run `/reload`.

The G3 now takes a fifth more health off players with every round. The gun's tooltip and the `T-51`
number of the ammo menu show it to everyone on the server at once; players do not need the file.

`/armsai pack example` writes a longer example, switched off, to
`config/ntmarms/pack/data/example/ntmarms/balance/tuning.json`.

## Where the files go

`data/<namespace>/ntmarms/balance/<name>.json`, in the same places as
[the bots' files](modpack-bots.md#where-the-files-go): `config/ntmarms/pack`, a data pack, a mod's
jar or `kubejs/data`. There can be several: they count one after another by name, so if two of them
change the damage of one gun, both changes apply.

`/reload` reads them again. A mistake is told in the game's log and to operators in chat, with the
file, the place and what was expected; `/armsai pack check` shows them all again. Only the wrong
number is left out, the rest of the file works.

## What can be changed

Numbers are "times what the mod has": `1.2` is a fifth more, `0.5` is half. Only `hp` and what is
marked below say the value itself.

```json
{
  "guns": {
    "hbm:gun_g3": {
      "damage": 1.1,
      "rounds": {
        "hbm:ammo_standard_r556_ap": { "piercing": 1.2 },
        "hbm:ammo_standard_r556_sp": { "hp": 6 }
      }
    },
    "hbm:gun_carbine": {
      "rounds": { "hbm:ammo_standard_r762_he": { "hp": 5, "radius": 1.5 } }
    },
    "hbm:gun_heavy_revolver": { "range": 0.8 }
  },
  "turrets": {
    "hbm:turret_chekhov": { "damage": 0.8, "health": 1.5 }
  },
  "melee": {
    "minecraft:diamond_sword": { "damage": 1.2 }
  },
  "thrown": {
    "grenade_he": { "damage": 0.9, "radius": 1.1 }
  },
  "effects": {
    "syringe_poison": { "hp": 10 }
  },
  "fires": {
    "balefire": { "damage": 0.5 }
  },
  "armor": {
    "hbm:t51_plate": {
      "protection": 1.2,
      "protection_from": { "fire": 1.5 },
      "durability": 2
    }
  },
  "inserts": {
    "hbm:insert_kevlar": { "protection": 1.5 }
  },
  "medicines": {
    "hbm:med_bag": { "hp": 10, "seconds": 5, "pause": 20 }
  },
  "mobs": {
    "minecraft:zombie": { "damage": 1.5, "health": 2 }
  },
  "rules": {
    "head": 2,
    "legs": 0.6
  }
}
```

| Part | Fields |
|---|---|
| `guns` | `damage`, `piercing`, `range`, `radius` (of the blast) for all rounds of the gun; the same and `hp` for one round in `rounds` |
| `turrets` | as `guns`, and `health` |
| `melee` | `damage` or `hp`, `piercing` |
| `thrown` | grenades, mines and charges: `damage` or `hp`, `piercing`, `radius` |
| `effects` | syringes, harming, poison, arrows of a bow: `damage` or `hp`, `piercing` |
| `fires` | `fire`, `phosphorus`, `balefire`, `black`: `damage` or `hp` (a second), `piercing` |
| `armor` | the whole set, named by any of its pieces: `protection` against everything; `protection_from` with `bullet`, `beam`, `blast`, `fire`, `shock`, `melee`; `durability`; `regen`, health a second (the value itself) |
| `inserts` | `protection`: the share an insert takes off |
| `medicines` | the values themselves: `hp`, over how many `seconds`, the `pause` before the next one |
| `mobs` | `damage`, `health`; any mob of any mod may be named |
| `rules` | the values themselves: `most_hp_per_second` (17: nobody loses more in a second, however many shoot), `most_hp_of_a_strong_hit` (20) and `overkill_hp` (40): a hit of more than the first takes more, evenly up to the second for one of the third, and that one and any stronger takes all it has, `corrosion` (0.4) and `corrosion_apex` (0.1): the most of its protection a set loses to acid, and the most FAU and DNS do; and what a hit in the `head` (1.5), `body` (1), `arms` (0.85) and `legs` (0.7) counts for |

What a gun's change on all rounds and a round's own say are multiplied together.

`hp` is the health a hit takes off a player without armour; a player has 20. `piercing` is how well
the weapon goes through armour that is harder to get than the weapon itself: it changes nothing
against a player without armour.

## Damage to mobs

These files change what players lose. Mobs lose what NTM's own damage says. On Minecraft 26.2 NTM lets
you change that for each gun in its own data file, `data/hbm/hbm/item_config/gun_damage.json`; the
mod follows it, so a gun made twice as strong there is twice as strong against players too. The
`Unarmored` number of the ammo menu is this damage, what a mob without armour loses.

With `balance = ntm` in `config/ntmarms/server.properties` NTM's own rules hold and these files do
nothing.

## Names

`/armsai pack balance` writes every item with its present numbers to `config/ntmarms/balance-list.txt`;
what your files have changed is marked with `*`. Item ids work as names (`hbm:gun_g3`,
`hbm:ammo_standard_r556_ap`, `hbm:t51_plate`), and so do the short names of the list (`g3`, `r556_ap`,
`t51`). A name the balance does not have is told of, with the nearest one it does have.

## Good to know

- The most a player can lose in a second is 17 health, whoever shoots. A single hit stronger than that lifts the limit
  evenly, up to 20 for one of 40, and one of 40 or more has none: it kills. All the pellets and rockets of one press are one
  hit. What counts is the damage after armour. A player's shot in the head, Folly's Silver Bullet, a rocket with a shaped
  charge and the middle of a nuclear blast are free of the limit. Rubber never goes over its own, 12.75.
  The server setting `damageCap` switches the limit off.
- A blast cannot be made wider than NTM's own; the mod says so and takes the most there is.
- `enabled`: `false` switches a whole file off. A name that starts with `_` is a note of your own.
- `neoforge:conditions` work as in any other data file.
