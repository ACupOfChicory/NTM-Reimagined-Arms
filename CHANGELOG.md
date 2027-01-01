# Changelog

## Unreleased

- ⚠ Breaks compatibility: the mod's id is `ntmarms` now, in place of `ntmgunfeel`. Your settings, chosen keys, worlds and
  servers are carried over by themselves at the first start: `config/ntmgunfeel/` becomes `config/ntmarms/`, the files
  `ntm-gunfeel-*` become `ntmarms-*`, and the mod's items, effects and gun parts in a world stay what they were. Data
  packs with bots, raids and block tags in a `ntmgunfeel` folder are still read. After that an older build does not know
  the settings or the items any more, so keep a copy if you may go back. Resource packs with files in
  `assets/ntmgunfeel` and mods or packs that ask for the mod by its id have to be changed to `ntmarms`, and the command
  `/gunfeel shapes` is `/ntmarms shapes`. Minecraft 26.2 and 1.21.1.
- The GL-54 has a new model and texture, made from nothing in the style of NTM's guns, with a fifth of the old one's
  polygons. It is reloaded low: the gun is laid on its side and the magazine behind the grip comes into view, in place of the
  whole gun being lifted to the middle of the screen. It is held higher and farther from the eye, as NTM holds its rifles,
  with the right hand at the trigger. Minecraft 26.2 and 1.21.1.
- ⚠ Breaks compatibility: the GL-54 is loaded with the grenades themselves, twelve at a time, as the other guns with their
  rounds. Its magazines, their window and their layouts in the ammo press are gone. Grenades go into NTM's ammo bags too, and the
  ammo menu lists them by kind. A magazine left in a world turns into its grenades in your inventory; what was loaded in the
  gun itself is lost, so fire it or take it out before you update. Minecraft 26.2 and 1.21.1.
- A shot on a gas mask, goggles or another of NTM's own pieces of head gear is a shot in the head: on 1.21.1 it counted as the
  body. The head's box in F3+B is no wider than what is drawn. Minecraft 26.2 and 1.21.1.
- Long guns held close to the eye (the carbine, the Fat Man, the G3, the Tesla Cannon, the Folly and others) no longer
  swing off to the left of the screen on the run, and the Stinger and the Fliegerfaust no longer leave it.
- The GL-54's right hand is as big on the screen as its left. Minecraft 26.2 and 1.21.1.
- The GL-54's magazine is a new one, longer and slimmer, and its twelve grenades really lie in it: when it is out of the gun, as
  many are seen as there are left. Minecraft 26.2 and 1.21.1.
- NTM's fire burns as cubes under an Iris shader pack too, in place of NTM's own flames, which BSL drew as solid yellow
  squares on 26.2. The light it throws is still the pack's. Minecraft 26.2 and 1.21.1.
- The GL-54's model and texture are calmer: fewer bolts, seams, frames and stripes, the same shape. Minecraft 26.2 and 1.21.1.
- The GL-54 can be looked over: its bolt, the grenades in its magazine, the handle. Minecraft 26.2 and 1.21.1.
- On a 1.21.1 server with the guard against cheaters on, a player whom no other client has drawn lately is hit by the shape of
  the body, as on 26.2, and not by the larger plain box. The shapes a client sends are taken in a few at a time, and a
  client cannot change its chosen ammo without end. Minecraft 1.21.1.
- The GL-54's rangefinder can be switched off: the key that measures in the sight does it from the hip (the middle button by
  default), with a click. Off, the sight has only its dot, the screen on the gun's side is dark and a grenade goes off where it
  hits; airburst and incendiary ones still go off by an enemy. Measuring switches it on again. The lever on the gun's right
  side is turned down while it is off. Minecraft 26.2 and 1.21.1.
- The little screen on the GL-54's side shows the distance the sight shows, in place of a painted 128. Minecraft 26.2 and 1.21.1.
- The GL-54's rangefinder laser is always on while the gun is in hand, not only when it aims; others see it too.
- The GL-54 fires on the run: a shot no longer stops the sprint, so the view does not jump with each click. Aiming stops it as before.
- Each of the GL-54's nine grenades has an item picture of its own.
- Fixed: the GL-54's grenades were not seen in flight. Each kind has a model in the colours of its picture. Minecraft 26.2 and 1.21.1.
- The GL-54's spent case has a model of its own, a short black 20 mm one, twice as big as it was, and is thrown up over the
  gun: it used to go aside, off the screen.
- The GL-54 fires a shot every 0.4 seconds in place of 0.7, still one for each click, and kicks the view half as much.
  Minecraft 26.2 and 1.21.1.
- The GL-54's fragment grenades hit. The airburst and the incendiary throw their fragments every way, thicker ahead,
  with no empty side, and go off by themselves within 2.5 blocks of an enemy they fly past: never at you, your team or
  your pets, and nearer than 6 blocks to you with all the fragments in a cone ahead. Two blocks from the burst a player
  takes nearly all of its damage, at three half, behind a wall none. The armour-piercing airburst is a narrow sheaf that
  kills to 8 blocks ahead: aim it at the target, it bursts two blocks short of the point you measured. The most one
  grenade takes off a player without armour is what it was. The high-explosive one does a quarter more to the one it
  strikes. Against power armour the airburst and the incendiary are weaker than the high-explosive one now, and the
  armour-piercing one is the strongest. A burst has a flash, dark smoke, glowing fragments that fly straight and fast
  till a block stops them, and sparks where they strike. Minecraft 26.2 and 1.21.1.
- Scopes are to be looked through. The gun stays before the eye, the world is seen in the glass,
  enlarged, in place of a picture over the whole screen. The gun comes up, the view is enlarged and the mouse slows down
  smoothly, by TaCZ's code. The glass bends and darkens at its edge; a shot only pushes the scope back a little, and what
  is seen in it with it. It works with shader packs. All scoped guns have it, each with a reticle of its own that stays
  where the bullet goes: the G3 and the Zebra, the AMAT, Subtlety and Penance (a cold picture, its heat sight as before),
  the Laser Rifle, the StG 77, the Little Macintosh, the heavy revolver, the carbine, the MAS-36 and the Charge Thrower
  with a scope on, the Mandrake and the Self-Charger with theirs. They enlarge as much as NTM's did. Minecraft 26.2 and
  1.21.1.
- NTM's models cost far fewer frames: the graphics card moves them, in place of the processor turning every point of
  every model each frame. Twenty soldiers in NTM suits with the Photon shader pack: 88 frames a second in place of 28 on
  Minecraft 1.21.1, 81 in place of 43 on 26.2. On 1.21.1 it covers NTM's items in windows, on the ground and in hands
  too (an inventory of 36 machines without a pack: 182 in place of 58), and with shader packs its machines and mobs. On
  26.2 it is for shader packs alone: without one NTM does it itself. The picture is the same.
  It needs OpenGL 4.3; on an older card, and on a Mac, the models are drawn as before.
- The damage cap of the mod's balance grows with the hit. A single shot, blast or blow of up to 17 HP takes all of it, one of
  17 to 40 at most 17 to 20, and one of 40 or more has no cap: it kills. All the pellets and rockets of one press count as
  one hit, armour counts before the cap, and many weak hits within a second still take 17 at most. It was 17 for whatever
  hit the body. The server setting `damageCap` switches it off now; with `balance = ntm` it does nothing. Data packs have
  two rules more for it, `most_hp_of_a_strong_hit` and `overkill_hp`. Minecraft 26.2 and 1.21.1.
- Fixed: with a shader pack the smoke of a black powder shot was a solid grey blob (26.2: Photon, BSL), black or not
  there at all (1.21.1); it can be seen through again, as without a pack.
- Fixed: smoke behind glass covered the small bullet holes in it, and the edge of smoke lay over a tracer or a splinter in
  front of it. Minecraft 26.2 and 1.21.1.
- Fixed: a bullet hole on the far side of plain glass was not seen through water, a portal, ice or coloured glass before it.
  Minecraft 1.21.1, without a shader pack.
- Fixed: a pistol with a scope on (the Heavy Revolver, called Scoped .44 Magnum then) was held far to the right and too
  close; it is held as without the scope. A pistol no longer shows in another place for a second when it is drawn:
  each kind has one place in the hand, whatever is put on the gun. Minecraft 26.2 and 1.21.1.
- Three new guns, Minecraft 26.2 and 1.21.1. They are off: the server setting `moreGuns` (Three more guns) puts them in
  the game, and so does the mod MechHBM by being installed. The Mandrake: a submachine gun with a drum of 28 .44 rounds, wide of the
  mark, less so with a laser; it strikes with its butt. The Self-Charger: plasma that needs no ammunition and wears
  the gun out instead, with a plasma bayonet. The Nauseator: throws lumps of compressed biomass in an arc, which burst,
  hurt and sicken all near, break no blocks and eat armor away (see corrosion below). The blow is on the middle mouse button. Attachments: a 2x scope, a laser,
  a gravity unit and a shocker for the Mandrake, a 4x scope and a compressor for the Self-Charger.
- Explosive cartridges (12 and 10 gauge explosive, .50 HE, 7.62 HE, .75 bolts), 40 mm shells, rockets and the GL-54's
  high-explosive grenade hurt mobs near the blast by its whole damage, less with the distance. Before, only a direct hit
  had it all, and a blast beside a mob had 40% of it. Players are hurt as before.
- Fixed: the descriptions of the Shredder's 12 gauge explosive round, the gun's and the ammo menu's, promised 2.5 times the
  damage a drop does to a player in armor. Minecraft 26.2 and 1.21.1.
- A gun's description tells its own damage first, then what it does to a player's body: before, every strong gun said
  17 HP, the most one hit takes off a player.
- Corrosion: the acid of the Nauseator and of the GL-54's acid grenade takes away the protection of the armor it
  gets on, power armor too, so everyone's hits on its wearer hurt more. A lump of the Nauseator takes 5%, the
  cloud up to 10% a second, 40% at most; FAU and DNS lose 10% at most. The armor mends once no acid has touched it for
  10 seconds; water washes the acid off in two. Before, the grenade's acid did nothing to players under the mod's own
  balance. The corner of the screen shows how much your armor has lost.
- Laser guns (the laser pistols, the Laser Rifle, the Lacunae, the Laser Gun and the Self-Charger) hardly kick any more: the
  view stays still and the gun only twitches.
- Soldiers of the mob AI are hurt as players are: by the same formula, with the same armour, head hits and
  limits. Before, those in full DNS or FAU armour took no damage from bullets, beams and blasts at all.
  Minecraft 26.2 and 1.21.1.
- Fixed: Minecraft 1.21.1 with a shader pack: spent casings were not seen at all, the end of a gun in hand
  was always in shadow, and the cracks of a block being broken showed through it.
- Fixed: Minecraft 1.21.1: with Iris installed (shaders on or off), or with an armour trim, the exact hitbox of
  vanilla armour was bigger than the armour, by up to 4 pixels: the helmet, the sleeves, the leggings and the boots.
  It is what is drawn again, on players, mobs and armour stands.
- Bullets fly wherever a block of any mod shows a gap, and hit only what is drawn: Create Deco's iron
  bars, NTM's caged pipes and the like no longer stop them with an invisible box, and holes stay on
  their bars. A window painted on such a block (its texture is named glass or window, or is tinted) is
  pierced as glass. The wire of other mods' mesh fences (Create Deco's) costs a bullet as little as that of
  NTM's chain-link fence, and so does the mesh round NTM's caged pipes: the bullet goes on to the pipe.
  Single player and LAN games; a dedicated server has no block models, so write them
  down once in the game with /ntmarms shapes and put the file into the server's config folder.
  Minecraft 26.2 and 1.21.1.
- A copycat (Create, Copycats+) is pierced, marked and heard as the block it is clad in, each part of it
  as its own. Clad in bars or a grate, it lets bullets through their gaps (not on a dedicated server, where
  its hitbox stops them). Bullets never break it.
- Fixed: Minecraft 1.21.1: bullets left no holes on some blocks of Create with a connected texture, its
  metal girders among them.
- Guns can be fired while crawling again, by players and by the armed mobs alike. A server that
  wants the ban back sets proneCrawlNoFire = true in ntmarms-server.properties.
  Minecraft 26.2 and 1.21.1.
- The ammo menu has two numbers: the damage to a mob without armour, and the health a player in T-51
  armour loses. The second is by the mod's balance now, not by NTM's old formula: what a real hit takes,
  with the gun's mods and wear counted. It follows the server's changes. Minecraft 26.2 and 1.21.1.
- Server owners and modpack authors can change every gun, round, blade, grenade, turret, armour set,
  medicine and mob of the balance on its own with JSON files: see `docs/balance-tuning.md`.
  `/armsai pack balance` lists all names and numbers. Minecraft 26.2 and 1.21.1.
- The gun in the hands is no longer frozen while you stand: it sways slowly, as if breathing, and
  every few seconds the hands shift their hold. Almost nothing of it is left while aiming. The motion
  is modelled on TaCZ's. Minecraft 26.2 and 1.21.1.
- Minecraft 1.21.1: with an NTM DE newer than the one the mod was tested with, the parts that do not
  fit it are turned off with a warning and the game goes on, as on 26.2; before, it could crash at
  launch. `/ntmarms status` lists them. Their items stay in the world, doing nothing.
- ⚠ Breaks compatibility: Minecraft 1.21.1 now needs NTM DE 1.0.0-beta.16 or newer. With an older one
  NeoForge says so at launch; before, the game crashed.
- A shot in the head has no damage limit any more. A player still loses no more than 17 health a second from
  hits in the body, however many shoot, but a player's bullet or beam in the head takes all it is worth, from FAU and
  DNS too. Blasts, turrets, mines and mobs stay under the limit. Minecraft 26.2 and 1.21.1.
- Folly's Silver Bullet kills any player with one hit, in any armour and wherever it hits. Minecraft 26.2 and 1.21.1.
- Explosive rounds are dangerous to players again. A mini nuke from the Fat Man kills in the middle of its blast in any armour but
  FAU and DNS, which take one and no more; Lunar Cybernetics needs a full set of hearts to outlive the plain one. A
  shaped-charge rocket kills a player in T-51 with a direct hit. High-explosive rockets take 12 to 16 health from T-51
  (8 each from the Quad Rocket Launcher), 40mm grenades 3 to 10. The GL-54, the Charge Thrower, the Liberator, the Auto
  Shotgun and the Flamethrower are stronger against armour; an airdrop flare hits no harder than a plain one.
  Minecraft 26.2 and 1.21.1.
- Hearts and shields are worth having: a player may have up to 50 health instead of 24. A Heart Piece gives 5, a Heart Container 20,
  a Heart Booster 25, a Fab Heart 30; NTM's shield, Health Boost and golden hearts fill what is left of the 30.
  Minecraft 26.2 and 1.21.1.
- A shaped charge's direct hit counted as a second small blast and hurt half as much as it should (rockets, 40mm). Fixed.
  Minecraft 26.2 and 1.21.1.
- Legendary and secret guns are worth their search. Stronger against players: Day And Night, Little Macintosh, Broken,
  Daybreaker, Sexy, Morning Glory, Lacunae, and the ones made of ten legendary guns, Henry Counter and
  Minigun Hell. Minecraft 26.2 and 1.21.1.
- The 12 Gauge Rubber Slug hits harder and still kills no one. A quarter less than the same gun's
  black powder buckshot (was 6 from any gun), never below 4 health. The push is about 5 blocks (2.5 from afar), the slowing
  lasts 2.5 seconds. A hit breaks off the aim and the reload; no round is lost. A hit in the
  leg throws a player or an AI soldier down for a second, then not again for 4 seconds. An undead
  mob runs from the shooter for 30 seconds (was 4), then forgets them. Any other mob but a
  boss stands dazed for 1.5 seconds. Minecraft 26.2 and 1.21.1.
- Lever Action Shotgun: the reloading hand holds the shell in its palm and pushes it into the gun; before, it hung in the air
  behind it, and the shell came out of nowhere. Minecraft 26.2 and 1.21.1.
- Item descriptions are written the way NTM writes its own: a name and a number to a line. An armour set lists its protection
  by the kind of damage, the best in green and the worst in red. Minecraft 26.2 and 1.21.1.
- South Star: the reloading hand lies on the top cartridge, pushes them down out of the clip and knocks the
  empty clip away; the clip and the cartridges in it are seen. Minecraft 26.2 and 1.21.1.
- Fixed: Minecraft 1.21.1: bullets left no holes on the blocks of Create: Copycats+, and on
  Create's own copycats a hole could be missing or cut by the bare frame's see-through pixels.
- Fixed: with an Iris shader pack on, pistols and revolvers were drawn out of place, huge or off the
  screen. Minecraft 26.2 and 1.21.1.
- Fixed: Minecraft 1.21.1: with an Iris shader pack on, the smoke from the held gun's muzzle was solid
  and vanished in front of water, and the muzzle flash was drawn in black boxes. Both look as they do
  without a pack now.
- Fixed: Minecraft 1.21.1: no bullet holes were seen with the Photon shader pack.
- Smoke and gas under an Iris shader pack look as they do without one and hide just as much:
  some packs threw away their pale parts, others made them a blinding white. Tracers, beams and
  the gun's own flash in front of a cloud are seen over it. Glass in front of a cloud is seen
  under the smoke there. Minecraft 26.2 and 1.21.1.
- The simplest smoke (far clouds) has the lighter and darker spots and
  the shadows of the full one, and a man behind several clouds of gas no longer shows through it.
  Minecraft 26.2 and 1.21.1.
- Minecraft 1.21.1 with "Fabulous!" graphics: smoke and gas clouds cover the dropped items, the
  particles, the rain and the sky's clouds behind them. They were drawn over the smoke.
  Dropped items in front of a cloud no longer vanish behind it.
- With "Fabulous!" graphics the simplest smoke (far clouds) covers them too on 26.2, and on 1.21.1
  its thin edge no longer cuts them out.
- Fixed: Minecraft 26.2: with an Iris shader pack the tracers, the laser beam and the GL-54's
  fragments, and the streak of a bullet in water, were not drawn at all, nor were the
  bullet holes and the dot of the GL-54's sight.
- Fixed: 1.21.1: with an Iris shader pack bullet holes were not drawn, and tracers, the laser
  beam and the GL-54's fragments could be bright at the wrong end (BSL).
- A tracer that cannot be drawn is left out and named once in the log, the game goes on.
- Fixed: Minecraft 26.2: with an Iris shader pack smoke and gas clouds were not drawn at all, and
  one could see right through a smoke grenade.
- Fixed: Minecraft 1.21.1: a shot at a cargo elevator two sections high or more could hang the
  server or the game for good.
- Chlorine in the lungs no longer ends a fast swim: whoever swims fast goes on. On land
  it stops a run, and it keeps a new sprint from starting, as before.
- Fixed: where the shapes of blocks were renewed at the very moment a bullet met a block, that block
  could keep its old shape for bullets until the next change.
- A shot at the outer layer of a skin counts as the part of the body under it: the hat and
  hair are the head, a sleeve the arm, a trouser leg the leg. A player or an FBI agent with
  a second skin layer used to take a shot in the forehead as one in the body.
- One quality setting for weak PCs, `quality`, now has five steps: `minimal`, `low`,
  `medium`, `high` (the default, looks as before) and `realism`. Lower steps draw fewer
  and shorter-lived holes, hit particles, casings, water splashes, phosphorus sparks and
  fragment holes. No step gives an advantage: smoke hides the same at every step.
  It changes in game, at once: `/ntmarms quality <step>`. Minecraft 26.2 and 1.21.1.
- Minecraft 1.21.1: the radial menu's text no longer flashes as the menu opens and closes.
- Minecraft 1.21.1: the crumbs a bullet knocks out of a block take the picture of the block at
  that very place, as on 26.2: a block that wears another one's look used to give its own.
- NTM's turrets no longer hurt a mob more or less for the part of its body they hit: their
  bullets, beams, flames, shells and rockets, and the blasts of these, take off a mob just
  what they take without the mod. Players, and players' own guns, are as before.
- Minecraft 1.21.1: NTM's MASS, which vanishes at the first hit, now gives its shooter the
  hit marker of a kill.
- Minecraft 1.21.1: the heads of the FBI agents and of other mobs with the mod's AI no longer
  fly off as they are shot. One mob hit was enough for all of its kind to lose the head till
  the game was restarted, and the part of the body a bullet hit was judged by that model.
- The view of a player hit by an NTM gun tilts again, as with any other hit and by the
  Damage Tilt slider; bullets still do not throw the player back. A shot's pellets tilt it
  once, a burst no more often than Minecraft's own hits would, and a flamethrower's
  burning no more often than ordinary fire. The tilt now goes from the turret when a
  turret shoots. `hitTilt = off` among the server's settings takes the tilt away.
- Minecraft 26.2: this build is made for NTM NEXT 1.1.0 and tested with it, so update NTM
  together with the mod. NTM 1.1.0 needs NeoForge 26.2.0.90 and CrankShaft 1.7.2 or newer,
  and newer Sodium, Iris and Sophisticated mods if you have them: the README lists the
  versions. With another NTM the mod warns, and what does not fit is turned off.
- Modpack authors can make their own bots with JSON files, in a data pack or in
  `config/ntmarms/pack`: any mob of a person's size (zombies, skeletons, piglins, other
  mods' mobs) in groups, with tiers of gear and skill, factions that fight or help each
  other, and raids that come to a player under the conditions you choose: armour, time,
  place, radiation, advancements, FTB Quests, scores, functions and more. Mobs that come
  by themselves can join a group as they appear: an example, switched off, gives the mod's
  AI to the agents of NTM's FBI raid. Commands start a raid, tell why one does not come
  and turn mobs into bots and back. Nothing changes until such files are added. How to:
  `docs/modpack-bots.md`. Minecraft 26.2 and 1.21.1.
- Laser and tau beams, Tesla arcs, the flare gun's glow and the muzzle flashes of others in
  front of smoke are no longer dimmed by the smoke behind them. Minecraft 26.2 and 1.21.1.
- The glowing cubes now take the place of NTM's own fire only. A mob, an arrow or an item
  that burns from the sun, lava or any other ordinary fire has Minecraft's own flames
  again; one that burns from both shows both. Minecraft 26.2 and 1.21.1.
- A gun whose ammo was chosen in the ammo wheel can be reloaded when empty after an NTM
  update that adds or moves ammo: the game crashed if the kept choice had come to mean
  something that is no ammo. A choice the gun does not take now counts as none.
- Fixed: 26.2: the guns of others no longer flash under water, as yours does not.
- A mob in a whole set of armour takes from NTM's turrets just what it takes without the
  mod: its armour used to stop some five sixths of a cannon shell. Bullets, beams,
  blasts, fire and artillery alike; players are hurt by the balance's tables as before.
  A soldier in DNS, FAU or Euphemium is not saved from a turret by its set's pool either.
- The second trigger of the double barrels, the SPAS-12 and the Fliegerfaust now waits
  out the short delay after a sprint like the first one, and the Fliegerfaust's volley
  can no longer be fired while crawling. Minecraft 26.2 and 1.21.1.
- The GL-54's spent case comes out of the gun's ejection port again, from the hip, aimed and
  seen from the side; it used to appear behind the gun. Minecraft 26.2 and 1.21.1.
- What pierces armour does so to a whole combat set again, as in NTM, where the balance leaves
  a hit to it: the bullets of NTM's mobs and the blows of power armour and the drill.
- Many guns needed one shot more to kill than the balance's tables say: three hits of a
  third of the health left a sliver of it by rounding. Now they kill with
  the table's number of shots, never with fewer. Flamethrowers are unchanged.
- Fixed: a bullet that struck a sloping part of a machine at a shallow angle, such as those
  of the chemical plant and the oil refinery, bounced on into it and flew through it. It now
  stops there or bounces back. Minecraft 26.2 and 1.21.1.
- The left hand folds the barrel of the Break-Action Revolver and the Atlas down as they are opened, in a
  reload, a look over and a jam, and spins the Pepperbox's barrels as it is looked over: they
  used to move by themselves.
- A hand loads the Quad Rocket Launcher, the Lasrifle and the Missile Launcher, whose
  rockets and battery used to go in by themselves: the right hand brings the four rockets
  down to the tubes, the left hand opens the Lasrifle's lever, changes the battery and
  closes the lever, and the left hand holds the missile by its body and lets go before
  it slides into the tube. Looking the Missile Launcher over or clearing a jam,
  the hand no longer has the edge of the opened front sticking out through it.
- The left hand keeps hold of Folly's shell until it is in the barrel and of the South
  Star's empty clip until the clip is thrown off. The end of the arm is lower on the
  screen as the Flare Gun is loaded, and the hand no longer goes through the gun.
- The left hand draws the Target Pistol's slide, which used to move by itself: after the
  new magazine in a reload, and to look into the chamber in the inspection. Inspecting
  the Fat Man, the left hand works the handle; An Old Classic and the Sacred Dragon are
  opened by the right hand on their lever, and the Lasrifle's lever and battery go with
  the left hand, also as a jam is cleared. Minecraft 26.2 and 1.21.1.
- The right hand holds the Target Pistol around the grip, up under the hammer; it held it
  by the grip's lower end.
- The Laser Pistol, the Pew Pew, the Morning Glory, the Flare Gun, the N I 4 N I and the
  Aberrator are held from the hip as the Target Pistol is: both hands are seen, around the
  whole grip. The gun and its sights are where they were when aimed; the hands of the Pew
  Pew, the Morning Glory, the N I 4 N I and the Flare Gun are a little higher there, with
  their new hold. Minecraft 26.2 and 1.21.1.
- The left hand closes the Flare Gun's barrel once the flare is in: it used to close by
  itself.
- The Little Macintosh, the Protège, the Heavy Revolver, the Break-Action Revolver, the
  Atlas, the Pepperbox and the Comically Long Pistol are held from the hip as the Target
  Pistol is: at its place on the screen, both hands seen, around the whole grip. The Little
  Macintosh no longer fills the lower right of the screen. The guns and their sights are
  where they were when aimed. Minecraft 26.2 and 1.21.1.
- The hands on the N I 4 N I, on the Laser Pistol and on the aimed Protège no longer go
  through one another: they meet at the grip.
- The right arm no longer rises beside the grip as a new cylinder goes into the Light
  Revolver and the Atlas: the hand is seen on the grip and the arm goes down from it.
- The right hand works the lever of the Henry rifles and of the Lever Action Shotgun
  after every shot and after a dry one: it swings down with the lever, back up, and is
  at the grip before the next shot. It works the lever when a round jams too, as it
  does the bolt of the anti-materiel rifles.
- A hand cocks the gun after a dry shot: the left hand on the Assault Rifle, the Zebra
  Rifle, the StG 77, the .22 Submachine Gun, the Uzi and the Aberrator, the right hand on
  the Carbine and the Grease Gun. When a round jams, the same hand works the same handle
  on the Assault Rifle, the Zebra Rifle, the .22 Submachine Gun, the Uzi and the Grease
  Gun. Aimed with the Assault Rifle or the Uzi the left hand stays where it holds the
  gun, off the sights.
- When a round jams, the left hand does what it does in a reload: it opens the lid of the
  Hangman and of the MK108, takes out the Auto Shotgun's and the Shredder's magazine and
  the Hangman's, swings out the Heavy Revolver's cylinder, closes the Break-Action
  Revolver and the Atlas, pulls the Fat Man's handle, works the Lasrifle's battery and
  lever and the latch of the Laser Pistol, the Pew Pew and the Morning Glory, holds the
  Comically Long Pistol's magazine, and draws the slide of the Target Pistol, after a dry
  shot too.
- The left hand unfolds what used to unfold by itself as the gun is drawn: the bipod of the
  anti-materiel rifles (Anti-Materiel Rifle, Subtlety, Penance) and the stock of the South
  Star. Minecraft 26.2 and 1.21.1.
- The right hand works the bolt of the South Star and of the anti-materiel rifles
  (Anti-Materiel Rifle, Subtlety, Penance) after every shot, also the last one and a dry
  one. Aimed with the South Star it stays at the trigger: the bolt comes back to the
  eye, and the hand on it covered the sights. In the anti-materiel rifles' reload it
  works the bolt too, once the magazine is in.
- The South Star, the Subtlety and the Penance work their bolts as fast as they fire.
  The balance lets them fire sooner than NTM does, and a held trigger cut the bolt off
  on its way: the hand jumped back to the grip, and the Penance's bolt was never heard
  to close. The bolt, its sounds, the case and the hand now go as much faster as the gun
  fires.
- The right hand holds the Lever Action Shotgun as it used to: it no longer sits to the
  side of the stock. It still brings each shell in a reload. The left arm's
  shoulder end is no longer seen as the gun is fired again and again in the sights.
- The right hand no longer twitches on the grip as the Break-Action Revolver, the Atlas, the
  Flare Gun and the Comically Long Pistol are fired: it stays where it holds the gun and goes
  with the kick. Nor does it jump off the grip as they are reloaded or looked over.
- The hand that loads the Congo Lake no longer follows the grenade into the gun: it lets go at
  the opening, the grenade goes on in by itself, and the hand comes back to the pump around the
  gun without a jerk.
- The hands no longer jump as a reload ends. On the StG 77, the Fat Man, the
  Panzerschreck, the .22 Submachine Gun and other guns the game was done with the reload a little
  before the gun was: the rest of the movement was played without the hands' own,
  and they were at the grip in a single frame.
- Where an animation is cut off, by a shot in the middle of a reload or by a jam, the
  hands go to their new place in a fifth of a second instead of being there at once. The right hand
  is on the trigger at once as the gun fires.
- A settings file changed while the game runs, or a setting changed by a command, takes
  effect with empty hands too: it used to wait until a gun was taken in hand.
- The right arm's cut-off shoulder end is no longer seen on the pistols and the
  revolvers, held or aimed. It filled the lower middle of the screen in the
  sights. The forearm now comes from the lower right corner with the elbow below
  the hand: on the Heavy Revolver, the Protège, the Break-Action Revolver, the
  Atlas, the Target Pistol, the Comically Long Pistol, the Laser Pistol, the Pew
  Pew, the Morning Glory, the Pepperbox, the Flare Gun and the N I 4 N I. The guns
  and their sights are where they were.
- The left arm's cut-off shoulder end is no longer seen either, held, aimed or
  fired, on the Assault Rifle, the Zebra Rifle, the Flamethrower, Mister Topaz, Folly
  and the Quad Rocket Launcher: the forearm comes steeply from below. On Folly and
  the Zebra Rifle the left hand holds the same part nearer to you. The right one is
  not seen in a quick turn with the Quad Rocket Launcher and the MK108 or as the
  Little Macintosh is drawn, and is seen for less of the time as the Protège is drawn.
- The left arm's cut-off shoulder end no longer shows under long fire from the hip on
  Sexy, The Heretic and the Tesla Cannon: the forearm comes more steeply from below.
- The left arm's cut-off shoulder end no longer shows as the SPAS-12 clicks on an empty
  magazine or jams: for that moment the forearm turns about the hand, which stays on
  the pump.
- The left hand holds the .22 Submachine Gun's drum by its edge, from below, for the whole
  reload and the whole inspection. The forearm no longer swings out ahead of the hand, the
  drum no longer passes through the hand, and the hand no longer slides along it. In the
  inspection the hand tosses the drum, waits under it and catches it from below.
- The left hand changes the Grease Gun's magazine: it pulls the old one down out of sight,
  brings the new one up into the gun and goes back to its grip before the right hand cocks
  the gun. It used to stay at the grip while the magazine moved by itself.
- The left arm no longer jerks at the bottom of the screen as a reload of the Henry rifles
  begins: it was drawn upside down for a tenth of a second on its way to the first round.
- The left hand of the Anti-Materiel Rifle, Subtlety and Penance goes below the folded bipod,
  not through it, in the reload and as the gun is looked over.
- The left hand takes hold of what it carries in a reload, and no longer jumps on
  its way there and back: the magazine of the Target Pistol, the drum of the
  Break-Action Revolver, the Pepperbox's speedloader, the flare of the Flare Gun
  and the Flamethrower's tank. The Flare Gun twirls beside the right hand in its
  inspection, and the arm is not drawn out there any more.
- The left hand no longer shrinks in a reload of the Assault Rifle, the Zebra Rifle,
  the Flamethrower and Mister Topaz.
- The arms are no longer drawn out by a tenth on the Break-Action Revolver, the
  Atlas, the Comically Long Pistol, the Laser Pistol, the Pew Pew and the Morning
  Glory, and on the last three the hands no longer slip along the gun in a reload
  or an inspection.
- Anti-cheat: servers check the hits players' clients report, on by default
  (`anticheat = off` among the server's settings turns it off): a hit counts only at a point of
  the way the server's own bullet flew, not beside it or behind a wall, and a
  bullet that does not go through mobs hits one. The mob or player hit must have
  been there when the shooter could see it, up to a second back for a slow
  connection. A refused hit does not take the shot away: the server decides it.
  A hit reported on the head that was not on it on the server stays a hit, on the
  part the server finds.
  A client that floods the server with reports, models, ammo choices or lying down
  and getting up has what is over dropped.
  A bullet waits for its shooter's reports no longer than a second and a half in all;
  from there the server flies it.
  The body poses clients send, by which the server decides its own hits (bots,
  turrets, lasers), must be the size and shape of the mob they are of, and stand
  where it was; a player's own client no longer tells how that player stands: while
  no other client draws them, the server builds their body itself (standing,
  crouching, crawling, swimming, gliding, riding, asleep). The host of a world
  opened to the network, and a single player, are believed of themselves.
- Fixed: a player who runs on while a bullet fired point-blank waits for its hit no
  longer has it start from where they are by then.
- Fixed: a bullet that goes through a player or a mob and enters another part of the
  same one no longer loses its shooter's own hits on the ones behind.
- The arm on the MK108, the light revolver and the flamethrower has the length of
  any other arm again. It was drawn out, most of all on the MK108.
- The arms are no longer drawn out by a tenth to reach a far part of the gun on the
  .22 Submachine Gun, the Anti-Materiel Rifle, the Auto Shotgun, the Shredder, the
  Congo Lake, the Assault Rifle, the Zebra Rifle, the Lever Action Rifle, Lincoln's
  Repeater, the Liberator, the SPAS-12, the Fat Man, the Grease Gun, the Little
  Macintosh, the Protège, the Powered Drill, the Pepperbox, An Old Classic, the
  Sacred Dragon, the Lever Action Shotgun, Broken, the Target Pistol, the Quad
  Rocket Launcher, Sexy, the Heretic, the N I 4 N I and the Panzerschreck, nor by a
  third on the Missile Launcher.
- A player who runs sideways, aslant or backwards is hit where they are drawn: the
  server turned their model by up to 50 degrees, and the bullets of bots, turrets
  and other weapons the server decides could miss a limb they went through.
- The GL-54 is reloaded before your eyes: the gun comes up, the left hand takes the
  old magazine out and brings the new one with its grenades in, an empty gun is
  cocked by the handle at the end. It takes as long as it did. The magazine out,
  the magazine in and the handle each have their sound, in place of one for all.
- The left hand on the Auto Shotgun and the Shredder lets go of the new magazine
  smoothly at the end of a reload, no longer with a jump.
- The Panzerschreck's left hand slides back along the tube as it tips down, and no
  longer shrinks to half its size on the way.
- The Little Macintosh and the Protège are reloaded by hand like the heavy
  revolver: the left hand swings the cylinder out, brings the rounds and shuts it.
- The right hand brings every shell to the Lever Action Shotgun and to Broken; only
  the first one was carried, the others flew in by themselves.
- The right hand no longer jumps at the end of the Lever Action Shotgun's reload, nor
  the left one as the Anti-Materiel Rifle is inspected.
- The right hand on the Grease Gun's cocking handle is no longer half its size, and
  lets go of the handle before the reload ends.
- 1.21.1: B█ll3t H3LL, Laser█Gun and `gun_henry_counter` have the hands, the reload,
  the recoil and the camera of the Minigun, the Missile Launcher and the Lever Action
  Rifle, whose models they are. Their damage stays as it was.
- The left hand brings each grenade to the Congo Lake; they flew in by themselves
  while it stayed on the pump.
- 1.21.1: the left hand takes the empty drum off the HIMRAAL and brings the full one;
  the drum flew out and in by itself, and the arms were drawn out along the tube.
- The left hand on the Lever Action Rifle and Lincoln's Repeater goes down for the
  next round and comes back with it in one smooth move, no longer with a jerk
  halfway.
- The left hand brings the Missile Launcher's new missile itself: it holds the
  missile from below the screen on, slides it into the open tube and pushes it
  home. The missile no longer flies in alone with the hand in a corner. Looking the
  launcher over or clearing a jam, the hand opens its front and shuts it.
- The laser pistols and the Comically Long Pistol are reloaded by the left hand:
  it takes the battery out of sight, holds it all the way in and shuts the latch;
  on the long pistol it brings the magazine and pulls the slide. On the Atlas it
  brings the new drum and seats it.
- The right hand no longer grows small as the Laser Pistol is held away from you in its
  reload.
- New arm setting `armPathOwnSize` ("Size as on the grip" in the arm editor): on
  its way through a reload the arm stays as big as the one holding the gun. Off
  by default; on for the pistols above.
- AI soldiers can step aside, back and crouched each way like people, in place of
  the short quick steps they slid over the ground with: `/ntmarms botstrafe turned`
  (the legs run the way they go, the gun stays on the target) or `aside` (the legs
  step aside and back). `old`, as before, is the default.
- The GL-54 has no blinking LOW AMMO any more, and its durability bar stays in a
  reload, in place of the reload's own.
- Fixed: in a small window or at a large GUI scale the ammo menu's caption no longer
  lies on the hotbar, the hearts and the food: the menu stands higher there.
- The GL-54's crosshair is not drawn while its ammo menu is open. It is back as soon as
  the menu closes; the other guns keep theirs.
- Fixed: a GL-54 with no magazine in it no longer looks as if it had one.
- Fixed: 26.2: the camera kicks with the shot, no longer one frame after it.
- Fixed: 1.21.1: NTM's explosion clouds, gas and casing smoke no longer cut out the
  water, glass and tracers behind them, and water and glass behind them no longer lie
  over them. The reinforced laminate and its pane are see-through again
  (`ntmRenderFixes`). Not yet while there is fire in view: then they look as before.
- Fixed: 1.21.1: tracers, the GL-54's laser and its fragments no longer cut a line
  out of the water, glass and clouds behind them, nor the fragments and the bullets'
  trails under water out of the smoke. In front of water, glass, clouds and fire they
  are seen whole. Known: over water, ice, stained glass and slime a tracer's faint
  tail is a little brighter than in the open.
- Fixed: 1.21.1: a bullet hole in a window no longer vanishes when there is smoke behind
  the window. In front of the window or around it the smoke covers it as before.
- Known: 1.21.1: fire in front of water, ice, slime or stained glass still cuts them
  out behind its half gone cubes.
- Fixed: 1.21.1: spent casings are seen under water and behind glass
  (`ntmRenderFixes`).
- Fixed: the game no longer crashes with a mod that puts its own hunger in place of
  the game's. The mustard gas still shuts the healing of a full hunger bar there.
- Fixed: 1.21.1: the game no longer crashes by NTM's big Soyuz launch pad as the ground
  around it is drawn. NTM looked for the pad's middle in chunks that were not there.
- Fixed: 26.2: an electric shock turns the view without a frame's delay.
- Fixed: a dedicated server no longer crashes when napalm or balefire from a
  flamethrower drips or falls.
- Fixed: grenades taken out of a GL-54 magazine or put into it in its window by a
  plain click, a drag, a number key or Q are neither doubled nor lost.
- Fixed: an AI soldier killed in the middle of a burst stops firing at once. Its
  gun fired on by itself for up to a second, till the body was gone.
- Fixed: an AI soldier saved in the middle of a burst no longer fires by itself
  as its world or its chunk loads again, a whole magazine at no one, or on and on
  with a belt-fed gun.
- Fixed: 1.21.1: AI soldiers fire and reload their guns. Nothing there ran the gun
  in a mob's hands, so they took aim and never fired a shot.
- Fixed: a spectator or a player in creative standing by you no longer hushes you:
  AI soldiers hear your steps and shots as with no one there.
- Fixed: what is left of a broken AI squad no longer falls back for the rest of
  the battle. After a minute it fights again, or waits in reserve.
- Fixed: AI soldiers keep off a shaft that cost one of them his life for the full
  five minutes, unless they drop smoke down it first. Once their way down was
  broken off they were back on the ladder in a minute, and with smoke in hand
  sooner still, without throwing it.
- Fixed: two AI soldiers who lost sight of you in different places no longer
  start their assault on your room over again every five seconds, or walk in
  alone: they line up once and go in together.
- Fixed: an AI soldier sent elsewhere while it was still looking for its way no
  longer stands still for five seconds now and then.
- Fixed: an AI soldier that lost its enemy while swimming makes for the nearest
  bank. It floated where it was till a noise or an order came.
- AI soldiers fighting in caves and woods take less of the server's time: a place
  found to be no building is remembered for the ground about it too, not read
  again at every step of their enemy. They do the same as before.
- Fixed: the pictures of `/armsai debug` no longer stay on in the next world you
  join.
- Fixed: a bullet that ricochets, or breaks the reinforced glass it hits and flies
  on, now goes where its tracer goes. For the rest of that tick it used to fly on
  the old way, up to 16 blocks: into the floor it had bounced off, or past the
  walls and mobs right behind the glass. Turret and mob bullets hurt whoever is
  in the way after a bounce.
- Fixed: on a server that falls behind (fewer than 20 ticks a second) tracers,
  bullet holes and hits on what you aimed at no longer freeze for up to three
  seconds and then come all at once.
- Fixed: the game no longer crashes when you shoot at a foundry mould after
  changing the language or a resource pack.
- Fixed: bullets no longer stop in the air at a block of one of NTM's big machines until
  a restart, when the first of them came just as the machine's shape was being read.
- Fixed: 1.21.1: bullets, beams, tracers, shrapnel and flames stop at the blocks
  of Sable's moving builds (Aeronautics' ships); they flew through the hull and
  hurt those behind it. Shots do not pierce a build or leave holes on it, and its
  glass and bars stop them too; lasers go through its glass.
- Fixed: a beam or a bullet that flew through 16 grates, bars or other see-through
  blocks in a row went through every wall behind them.
- Fixed: on a dedicated server a bullet you saw fly through a metal fence, steel poles, a
  steel scaffold or a grate could be stopped there by the server. It now meets these
  blocks as they look, and so it does bars, ladders, lanterns, doors and trapdoors;
  1.21.1 goes by the looks of its own blocks, not by those of 26.2.
- Fixed: explosive rounds no longer break glass, beacons and sea lanterns where
  their shooter may not break blocks: in adventure mode, on a claim, in the
  spawn's protected area; nor do those of mobs and turrets with mobGriefing off.
- Fixed: slow shots that go through their target (the bolts and lasers of BOT Prime
  and the UFO, the bullets of the cyber crab and the hunter chopper) and turrets'
  armour-piercing rounds hit the same target up to four times. Now it is one hit.
- Fixed: switching `balance` in a running game changes the armour points of worn
  sets at once. A player who put a combat set on before the switch and took it off
  after it kept its 20 points on a bare body.
- Fixed: a nuclear creeper no longer kills the grass, leaves and crops around it, nor
  turns uranium ore, where the `mobGriefing` rule is off. Its cloud and its harm are
  as they were, and so are the Fat Man and every other weapon.
- Fixed: a player who died with chlorine in the lungs can sprint again after the
  respawn, and the gas mark no longer stays on the screen. Before, it took a new
  login.
- Fixed: mustard on the floor dries in three minutes, as it should, also when no gas
  or smoke is left in the world. Before, it lay there until the server restarted.
- Mustard gas on the floor now harms anyone who steps on it, not only those who
  already had gas in them. Running across does no damage; a player who stays on a
  fresh spot with no protection is hurt after about 7 seconds and dead in about 50.
  A mask and a hazmat suit protect as they do in the cloud, and a chemical thrower's
  own cloud spares its owner's feet as long as it spares the owner.
- Fixed: a strong small nuclear blast (the Fat Man's strong shell, a charged nuclear
  creeper) no longer loads or creates chunks far past the ground it lays waste: its
  rays end at the edge, and chunks that are not loaded are left alone. The dead
  ground itself is the same.
- Fixed: a hit taken while gas is hurting you no longer slips past the short
  protection after the hit before it. A crowd of mobs hurts a gassed player no more
  often than any other.
- Fixed: gas poisoning no longer works twice as fast after a trip through a portal.
- Fixed: after dying from or in an electroshock, a player who respawns at once no
  longer shoots with the shock's wide spread, and a new shock takes on them.
- Fixed: gas poisons the ground of a cave, a cellar or an upper floor also where the
  ground above or below it is poisoned already, and poisons again ground that an
  admin cured with `/fillbiome`. Before, each spot could turn once until the server
  restarted.
- Fixed: a floor of farmland, dirt path, soul sand or mud holds gas and smoke now;
  they used to sink straight through it into the room below. Mustard on such a floor
  harms the one who stands there as on any other.
- A strong mustard dose now stops only natural healing (from food, or of a peaceful
  world) and holds the regeneration effect to the pace of its first level, 0.4 HP a
  second, however strong it is and whatever gave it. Healing potions, stimpaks,
  medkits and other healing done at once work as usual; before, they were used up
  for nothing.
- Fixed: 26.2: a dedicated server with a version of NTM the mod was not tested with
  no longer turns off the weapon balance and the soldiers' AI for no reason. It
  now keeps the same systems as single player with that NTM; what really does not
  fit still goes off, with a line in the log.
- Fixed: a server's `ntmarms-bullets.txt` saved in an old Windows encoding
  (Windows-1251, say) no longer keeps every setting of the server from its
  players. A comment in it does no harm; a rule that cannot be read is left out
  and its line named in the log. A settings file the server cannot read at all no
  longer holds up the others, and is read again until it can be.
- Fixed: 26.2: with a version of NTM one of the mod's systems does not fit, that
  system's items no longer vanish from the world: the GL-54, its magazines and
  grenades, the shock, rubber, Duplex and nuclear rounds and the five gun
  mechanisms. They stay in chests and inventories with what they hold, say in
  their tooltip that they do nothing, cannot be made meanwhile, and work again
  once the system is back. The warning on the title screen says so too.
- Fixed: a version of CrankShaft (Flywheel), Sodium, Punchy Moves or Alex's Caves
  that changed something the mod relies on no longer crashes the game. Only the
  one thing the mod did there is off, say the exact hitboxes of mobs Flywheel
  draws, and a line in the log names it.
- 1.21.1: fire and smoke look as on 26.2: the light of fires is smooth over blocks
  instead of in steps; fire inside smoke leaves no holes in it; tracers, bullet
  holes, banners, shields and enchanted things show behind fire; smoke is right
  behind rain and behind particles over glass, and so is the HUD in shock.
- Fixed: 1.21.1: the foot of a wall by a fire no longer goes black in daylight.
- Fixed: 1.21.1: the hands on a gun are as bright as on 26.2, not a third darker.
- Fixed: 1.21.1: the mobs it draws otherwise than 26.2 have their heads and limbs where
  they are seen: shots in the head and in the legs count as on 26.2.
- Fixed: 1.21.1: a grenade or a rocket shot under water shows its bubble of gas.
- Fixed: 1.21.1: armour on a slim arm sits on the arm, not half a pixel below it.
- Fixed: 1.21.1: F3+B shows the hitboxes of glyphids and the other mobs Flywheel draws.
- Fixed: 1.21.1: on a dedicated server bullets meet NTM's big machines as they look, as
  in single player and on 26.2: they fly through the gaps of a chemical plant or an
  assembly machine instead of stopping in the air at the edge of a block.
- Fixed: 1.21.1: firing or aiming under water no longer stops the fast swim. As on
  26.2, a gun does not fire during it.
- Fixed: when a lagging server corrects the time, fires on the ground no longer all
  flare up at once, the fire on burning mobs no longer blinks and the Daybreaker's
  fireball no longer jumps.
- Fixed: with a flamethrower's stream and bullets hitting blocks in view at once,
  the game's particles could go missing, at worst all new ones until the world was
  changed.
- Fixed: in a small window the ammo menu's last line no longer runs off the bottom
  of the screen: the menu stands a little higher there.
- Fixed: cover that weakens a shot protects you again. With the mod's balance, a
  bullet, a pellet or a beam that had gone through glass, thin wood, water or
  another body still took the full health off a player and off anyone in combat
  armour. The hit is now weaker by what the shot lost on its way, and drains the
  FAU, DNS and euphemium pools by as much less.
- Fixed: the burning a bot's or a mob's flamethrower leaves on someone in combat
  armour no longer meets that armour twice. It did about a fifth of the damage the
  same flamethrower's burning does in a player's hands.
- NTM's turrets follow the balance when they shoot at a player. They are weaker
  than before, most of all with cheap ammo against good armour: a turret takes
  twice as long to kill as a gun with ammo of the same step. Better ammo and the
  dearer turrets still get through. The beams of the Tauon and the Maxwell no
  longer ignore armour, and the Fritz's flame now burns through heavy sets too,
  slowly. Mobs take turret fire as before; the artillery, the HIMARS, Jeremy's
  nuclear shell and the Maxwell's 5G upgrade are NTM's. With `balance = ntm` every
  turret is NTM's.
- A flamethrower's puddles burn now. Standing in burning fuel, or carrying a lump
  of it, hurts by the flamethrower, the fuel and your armour: ten times slower than
  the stream itself, where before it did next to nothing. The same goes for the
  fire a burning mob passes on with a blow, the fire a burning body leaves where it
  died, the Daybreaker's fire at its target's feet, and the fires of flamethrowers
  in the hands of mobs and bots; each remembers who lit it. Several fires do not
  add up, the strongest burns. While a stream hits you only the stream counts, the
  puddle a second after it, so the flamethrowers' own time to kill is as it was.
  Balefire's radiation is unchanged. With `balance = ntm` the fires are NTM's.
- Fixed: fire cubes no longer land out of place on the frame right after a long
  teleport.
- Fixed: the cloud of a small nuclear blast no longer grows upside down in a flat
  world, under a roof or under trees.
- Fixed: server settings changed while the game runs reach every player, also when
  someone joins right after the change.
- Fixed: a player killed by a flamethrower and respawned at once no longer burns
  on with the dead body's fire.
- Fixed: an incendiary GL-54 grenade that bursts over water or lava no longer
  lights a fire on the bottom under it.
- Fixed: GL-54 grenades go off on the surface of water and lava, as NTM's 40 mm
  grenades do, instead of sinking and vanishing.
- Fixed: a GL-54 grenade set to a range bursts there also when a wall or a
  creature stands just behind that point; it used to fly on and go off against
  it.
- Fixed: when `config/ntmarms.properties` is deleted while the game runs,
  the new file has the mod's own values, not those of the gun in hand.
- Fixed: a settings file whose write breaks off (a full disk, the game closed in
  the middle) keeps the settings it had: the mod's settings, the guns' own, the
  recoil presets and the version warning.
- Fixed: a pistol drawn for the first time in a session comes up at its own
  place at once; it used to jump there when the draw ended.
- Fixed: the GL-54's rangefinder no longer makes the server load or generate
  chunks, and stand still meanwhile: where the loaded world ends it finds
  nothing.
- Fixed: back in first person (or with the interface shown again, F1) the gun no
  longer kicks for a shot fired some time ago; right after a shot the rest of
  its kick plays.
- Fixed: a gun taken in hand right after a shot no longer jerks with the rest of
  the last gun's kick.
- Fixed: with the main hand set to left the gun lags behind a turn of the
  camera, as it does in the right hand; it used to run ahead.
- 1.21.1: crumbs of NTM's machines have the machine's colours, not purple and
  black; heavy guns and shock follow the "FOV Effects" setting; bots see through
  crops, flowers and saplings again; NTM's big blasts break the blocks of Sable's
  moving builds; Punchy leaves NTM's guns alone; a hit that golden hearts took
  whole draws its hit marker, and one a totem saved the target from is no kill.
- 1.21.1: four guns only that NTM has now have a kind and a weight: the Bullet Hell
  minigun is super-heavy, the laser gun and the Fliegerfaust are heavy, the
  Henry (counter) is medium. The heavy ones slow their carrier as the others do,
  the tooltip names both, and the four have the mod's crosshair.
- Fixed: 1.21.1 and 1.7.10: anthrax buckshot leaves bullet holes, not the scorch
  marks of an explosive round.
- The flamethrower's diesel, gas and napalm streams now look the way the mod's
  author tuned them: diesel opens from the nozzle in a thin flame that fades
  along its length, the gas stream is a little wider and has no flame shell
  around it, and napalm burns in a thin shell of small cubes. Balefire and the
  far fire's detail are as they were. A `config/ntmarms-fire-tune.txt` kept
  before still overrides these values.
- Flamethrowers join the balance scheme. The hand flamethrower and the Topaz, each
  with diesel, gas, napalm and balefire, now kill in the same time as other guns
  of their step against the armour of that step. The stream hurts only where it
  is seen, blocks stop it, and its centre burns harder than its edge, so good aim
  pays: a head hit counts ×1.75 for the hand flamethrowers. Burning set by a
  flamer follows the same scheme; the HEV suit protects a lot, but not fully.
  Full euphemium, DNS and FAU no longer shrug off a flamer: its stream and its
  burning drain their pool like any other gun's hits.
  Daybreaker's blast on the body it struck counts as its flamer pair's hit;
  anything else in the blast takes NTM's explosion through its armour, as with any
  explosive round. The flame's look settings (F10, the fire-tune file) no longer
  move the damage.
- Hands, hip positions and recoil by Nuclear Grand Father, the rest of the set:
  the AM180, AMAT, FatMan, flamethrower (and Mister Topaz with it), flare gun, G3,
  grease gun, heavy revolver, laser pistol, laser rifle, light revolver, Mare's
  Leg, missile launcher, N I 4 N I, Panzerschreck, pepperbox, Quadro, Star F, tau
  and tesla cannons and the GL-54. The hands now follow the reload and the
  inspection of the AM180, AMAT, flamethrower, Mare's Leg, missile launcher,
  Quadro and Star F. Your own settings per gun still win.
- Seven pistols now stand from the hip where Nuclear Grand Father put them: the
  Star F, heavy revolver, laser pistol, light revolver, flare gun, pepperbox and
  N I 4 N I. The mod had his `hipX`, `hipY` and `hipZ` for them, but measured
  each number against itself, so none of them moved the gun. The other pistols
  stay exactly where they were.
- ⚠ Breaks compatibility: your own `hipX`, `hipY` and `hipZ` for a pistol are
  measured from the place the hold was made for (0.6, 1 and 0.75; the laser
  pistol's `hipZ` 1), as they were before X2705. If you set your own for the
  light revolver, flare gun, pepperbox or N I 4 N I in X2705 or X2775, that gun
  now stands elsewhere: set it anew. For the other pistols nothing changes.
- Smoke and gas clouds draw a little faster: the volume's march passes the
  empty parts of a cloud without reading its texture. The picture is the same.
- New hand movements for three guns whose hands stood still. Uzi: the left hand
  changes the magazine, goes round the gun and works the bolt; on inspecting,
  both hands let go of the thrown gun, wait and catch it. Heavy revolver: the
  left hand steadies the open cylinder, strikes the ejector rod and brings the
  rounds. Stinger: the right hand lowers the rocket into the tube and pushes it
  home with the palm. The hands of these three no longer slide along the gun when
  it tilts far.
- Hands that move for more guns. Carbine: the left hand changes the magazine
  and works the bolt, also when clearing a jam and on inspecting. Bolter: the left
  hand takes the magazine out, brings a new one and pushes it in; it holds the
  magazine when clearing a jam. StG 77: the left hand locks the charging handle
  back, throws the magazine away, puts in a new one and lets the handle go; on
  inspecting it takes the barrel out by the barrel's own grip and puts it back.
  Anti-materiel rifle and its two versions, MAS-36, Aberrator: the left hand loads
  them, on the MAS-36 the right hand works the bolt. On inspecting the two versions
  of the anti-materiel rifle the left hand takes the scope off, tosses it, catches it
  and puts it back.
- .44 heavy revolver: the left hand no longer grows while loading and inspecting.
- The hand editor (O): the hand's thickness while loading can be set up to 5, not 2.5.
- Hand paths (`armLeftPath`, `armRightPath`) have two new things: a key ending in
  `*` is passed through without stopping, and the part `Rest` is the gun's place
  with no animation, for a hand that waits in the air.
- Minecraft 26.2: water, ice, slime, glass and clouds behind a tracer, a laser beam,
  the streaks of GL-54 fragments or a bullet's trail in water no longer cover it.
  Seen through water or glass they look as before. With a shader pack or Fabulous
  graphics nothing changes.
- The Shredder's beam goes through glass with anthrax shells too, as it does with
  every other shell.
- Players on a server get the bullet shapes of machines the server has beyond the mod's
  own again: it no longer sends those every player has, which could make all of them too
  many to send. If they still are, the server's log says at which blocks the players'
  bullets will differ and what to do.
- Bots see the crater of a big nuke (the fallout's changes, too) as it is, instead of
  walking and hiding by the blocks that stood there, and fire no longer hangs in the air
  where such a blast took the ground away.
- Fixed: Minecraft 26.2: smoke no longer lies over the tracers, the laser beam and the GL-54's
  fragments that are in front of it, and a bullet hole in a window no longer vanishes when there
  is smoke behind the window. What is inside the smoke or behind it is hidden as before.
- Smoke and gas clouds far away, or past the most drawn at once, are drawn in a
  simpler way instead of not at all, and with an Iris shader pack a cloud seen at a slant
  no longer hides less than it should.
- The lower steps of `quality` draw voxel fire far away with fewer, bigger cubes and fewer
  sparks. The fire covers as much of the screen as before, and `high` looks as it did.
- New item for creative mode, next to NTM's ammo bags: the Universal Ammo Bag. While it
  lies in the inventory, every gun has all the ammo it takes without end, the mod's own
  rounds, the secret ones and full GL-54 magazines too: the ammo wheel shows them all, a
  reload takes the chosen one and nothing is used up. Nothing has to be put into it. It has
  no recipe. Minecraft 26.2 and 1.21.1.
- New settings, few and plain, in the game: Mods, NTM Reimagined Arms, Config. One tab has the
  player's own settings, the other the server's, for your worlds and for a server's operators
  (other players see them there). Each has a line on what it does, in English and Russian. The
  same settings are in `config/ntmarms/player.properties` and `server.properties`, which the
  mod makes by itself. `on`, `true`, `yes` and `1` mean the same everywhere, and a value that
  does not fit is named in the log and in the chat with what was expected.
- New switches. The player's: the voxel fire (off: NTM's own flames) and the particles of
  hits (the sounds stay). The server's: one multiplier for the spread, sticky napalm, gas
  clouds and smoke clouds, each by itself, and NTM's water for shots.
- ⚠ Breaks compatibility: `ntmarms.properties`, `ntmarms-guns.properties`,
  `ntmarms-recoil.properties`, `ntmarms-server.properties` and
  `ntmarms-fire-tune.txt` are not read any more. The values of the settings that are left
  are carried over at the first start, and a copy of the old files is kept in
  `config/ntmarms/old/` with a list of the values that do not count any more. The hands,
  the hold, the recoil, the keys of single guns, the limits of holes, casings, smoke and
  water effects and the numbers behind the server's switches are fixed in the mod.
- ⚠ Breaks compatibility: `/ntmarms botrungait` and `/ntmarms botstrafe` count until the game
  ends, and `smokeQuality` is gone: smoke goes by the one quality setting.
- Minecraft 26.2: while the mod's one balance is on, tooltips speak of health instead of
  NTM's damage and thresholds. A gun tells what a shot takes off a bare player and off you
  in what you wear now, its role and the distance it is whole to. The Shredder's beam hurts
  nobody it strikes, its drops of plasma do: they are told one by one, with the beam's flash
  beside a block. A blade tells the same of a whole blow, the pause a heavy hammer needs
  before the next one, its stun and the health it gives back. Armour tells how many times
  weaker it makes each kind of damage, its strong and weak side and how much health you can
  still lose before it is spent. Medicines tell the pause they share. With NTM's balance the
  tooltips are as they were.

## X2775

- Fixed: the client now asks the server again for a smoke cloud whose copy drifted.
- The gun editor (key O) and the `/gunfeel set`, `/gunfeel unset` and
  `/gunfeel settings` commands are no longer in the release: they were tools
  for tuning the mod. A gun's settings and its recoil preset are still set in
  `config/ntm-gunfeel-guns.properties`, as
  `hbm\:gun_g3.kickPreset = shotgun`, or for every gun in
  `config/ntm-gunfeel.properties`. What the editor wrote there, and the presets
  it saved in `config/ntm-gunfeel-recoil.properties`, stay in effect. The
  fire's tuning keys left with them: F9 (NTM's old fire and the new one in
  turn) and F10 (the fire's settings); what F10 saved in
  `config/ntmgunfeel-fire-tune.txt` stays in effect.
- An NTM suit (T-51, HEV and the rest) on an AI soldier's bent knee or elbow is
  drawn as two pieces, the part above the joint and the part below it, with
  nothing joining them; the band that stretched across the joint is gone.
  Both pieces are drawn by the GPU. With a hundred soldiers in T-51 this
  takes several milliseconds off each frame.
- The mod's own checks, test stands and benchmarks are no longer in the
  release jar, which is about 14 % smaller.

## X2705

- The hands now follow the gun's moving parts through more reloads and
  inspections: the FatMan (handle, then the mini nuke), the flare gun (flare and
  hammer), the grease gun's handle, the laser rifle's battery, the light
  revolver's barrel, the Panzerschreck rocket and the pepperbox cylinder. These
  guns and the chemical thrower, G3, laser pistol, Mare's Leg, missile launcher,
  MK108, N I 4 N I and Tau also get new hip, grip, arm and recoil settings.
- Fixed the dedicated server crashing when an AI mob with an NTM gun picks its
  role.
- NTM's fire has a new look. Lingering fires (napalm, phosphorus, balefire and
  the rest), burning mobs and players, and the flamethrowers' stream are drawn
  as small glowing cubes that rise, swirl and fade from white through yellow and
  orange to red and soot. The more fuel lands on a spot, the bigger its fire; it
  burns down as the fuel burns off. A burning body burns over its model, not its
  box. By day the stream is white-hot for its first few blocks out of the
  nozzle. Vanilla's fire on burning entities is drawn the same way. Smoke and an
  explosion's flash in front of a fire are drawn over it. With an Iris shader
  pack on, NTM's own look is kept.
- NTM's fire costs less frame time with many flamethrowers firing at once and
  many mobs around: the stream's flames, its hits on mobs and the burning fuel
  lying on the ground are cheaper to work out and to draw, and the stream is
  worked out on the fire's own thread while the world is drawn. All of NTM's
  fire far off (on mobs, on the ground, the stream and its drops, the lumps,
  the shell round the stream, what flies off it and its sparks) is drawn in
  fewer, bigger cubes, growing smoothly with the distance, with no step to
  jump; the fire settings (F10) set where and how much for each kind of fire,
  and how big the shell's cubes are for each fuel. Flames off the screen are
  not drawn. Through LambDynamicLights the fire's light costs
  particles and mobs less, and it follows the flames at most once a second.
- NTM's fire lights the world around it on the GPU when the game runs on
  OpenGL 4.2 or newer without a shader pack: blocks, mobs, particles and items
  near the flames take its light smoothly, with no chunk rebuilt and no steps by
  blocks. Otherwise it lights through LambDynamicLights when it is installed,
  otherwise through the blocks' own light. The light holds steady
  with many fires on screen, also while a flamethrower's stream sweeps over them.
  With CrankShaft (Flywheel) installed it lights items lying on the ground and
  in item frames too, as it lights mobs.
- NTM's power armour (T51 and the other suits drawn from NTM's 3D models) costs
  less frame time: each suit piece's model is sent to the GPU once, and every
  suit of a kind is drawn in one go from there. It looks as before. With an
  Iris shader pack on, in the inventory screen and where another mod changes
  how the suits are drawn, NTM draws them as before. Switch it off with
  `armorInstances` (on by default). Ejected casings now take the fire's GPU
  light too.
- The small nuclear blasts (the Fat Mine, the Fat Man's shells, the Tiny Tot
  and the rest) lay their wasteland faster: the server stalls about half as
  long after the blast, and the same blocks die as before.
- NTM's own big blasts (the Fat Mine, the Fat Man's shells, the artillery,
  HIMARS and grenade mini nukes, the det charge and the shuttle missile) work
  out which blocks they reach faster: the server stalls about 40 % less, and the
  same blocks go as before. Where another mod changes how NTM's blasts reach
  blocks, NTM works them out as before.
- A small nuke's wasteland pass no longer counts as a second, bigger blast: it
  set off the suppression, the water's plume and the gas and smoke blown away
  once more, wider than the blast itself.
- Joining a world is close to a second quicker from the second start on: the
  shapes bullets meet in block models are kept in `cache/ntmgunfeel/` in the
  game's folder and made again only when the mod, NTM, the models or their
  textures change.
- The flamethrowers' stream is a rope of burning fuel that flies the same arc
  as its bullets: it leaves the gun at the muzzle the moment you fire, follows
  your aim smoothly as you swing, sheds flames right from the nozzle, hugging
  the jet there and spreading out over the first few blocks, widens into its fuel's cone, and
  ends where the bullets hit, on blocks of any shape and on a mob's or player's
  model. It no longer jitters or jumps, and it reaches a wall or a mob right in
  front of you. Diesel burns out in puffs in the air; burning pieces of napalm
  and balefire drip from the stream as it flies and fall to the ground, even
  when you lob it high.
- The flamethrowers' gas no longer falls: past its first few blocks it curls
  upwards like a hot gas, a round torch that opens wide, and its damage follows
  the same rising path.
- Napalm dripping off a wall falls to the floor and keeps burning there.
- Napalm and balefire from a flamethrower stick to what they hit and keep it
  burning: 10 s for napalm, 15 s for balefire. Water and rain put napalm out.
  Each piece that hits a wall or the ground leaves a burning lump there, which
  burns whoever stands in it and goes out with its fire. A mob that dies with
  napalm or balefire on it leaves that fuel burning where it lay. A Daybreaker
  shell that hits a mob leaves its fire at the mob's feet, and it bursts into
  fire once, where it hits.
- New fire now starts over ground that is already burning: fire of another kind
  (balefire on ordinary fire, or the other way round) always starts its own, and
  a Daybreaker shell hitting ground burning with its own fire flares the fire
  there up, to as much as twice its size, for about three seconds.
- NTM's lingering fire goes out when the block it burns on, or the wall it hangs
  on, is broken.
- The ashes and skeleton a mob leaves when it burns to death lie for 10 s
  instead of a minute.

## X2159

- Fixed a possible game crash (JVM) while smoke is being drawn.

## X2082

- Fixed the dedicated server failing to start with the mod.

## X2015

- Leaving a world to the menu no longer keeps it in memory until the game is
  closed (the AI's squads and voices or the hit boxes could hold on to it).

## X1732

- Mister Topaz now takes every arm and recoil setting of the hand flamethrower,
  the mod's and your own (including its hands without the heat shield), wherever
  Topaz has no setting of its own: change the flamethrower and Topaz changes with
  it. What you set on Topaz stays Topaz's own and wins; the Daybreaker keeps its
  own settings. In the gun editor a value Topaz takes from the flamethrower is
  marked ○, its own ones ●.

## X1730

- With "Fabulous!" graphics and Flywheel's translucent terrain off, smoke and
  gas clouds now cover what is behind them. Until now the sky's clouds, rain,
  particles and items lying on the ground were drawn over the smoke even when
  they were behind it, so that the sky's clouds showed through smoke seen
  against the sky. Glass and water lie in front of the smoke or behind it as
  before. With Flywheel's translucent terrain on (the default with NTM), and
  with the other graphics settings, smoke looks as before. If a resource pack or
  another mod's resources replace the shader "Fabulous!" lays the translucent
  things with, smoke is drawn the old way.

## X1727

- Mister Topaz and the Fritz turret: the flame now falls, with the same gravity
  as the hand flamer's, instead of flying in a straight line (60 blocks for
  Topaz, 100 for the Fritz). The jet is a little faster than the hand flamer's,
  so it reaches further: about 17 blocks shot level from the shoulder, 48 at
  15° up and 87 at 45° (the hand flamer: 13, 31 and 52). The Fritz lifts its
  barrel to drop the flame on its target. Topaz's gas, the hand flamer and the
  Daybreaker are as before.

## X1725

- The white phosphorus haze is a little thicker: looking across the whole of it
  now hides about three quarters of what is behind (it was about half). Players
  and mobs still see through it.

## X1723

- White phosphorus now lets out a low, thin white haze instead of a dense
  smoke screen: about 17 blocks across and 3 high (it was 21 and 8), lying on
  the ground as the heavy gases do and running down slopes and into trenches.
  Players and mobs see through it: looking across the whole of it hides about
  half of what is behind. It no longer stands against an invisible box at its
  sides or top, next to walls, in streets or in the wind. A second grenade's
  haze lies in the first one's and makes it thicker, where it used to push the
  first one out wider; a third burst where two hazes already lie adds nothing,
  so a grenade launcher's magazine or a cluster shell at one spot no longer
  makes a wall. This holds for every white phosphorus munition: the hand
  grenade, the 40 mm round (a smaller haze), the rocket, the artillery shell
  and the HIMARS rocket. It still stays while the phosphorus burns.
- Smoke and gas clouds in the wind no longer have their upwind end cut off flat
  for a few seconds as they drift, and the wind takes less of them away.

## X1716

- Smoke and gas clouds cost less to draw. At the high and ultra smoke quality,
  with the camera inside a cloud the smoke is drawn coarser and laid over the
  walls by their depth. Smoke far off is sampled in longer steps, and its grain
  has one layer of noise instead of two, so it looks a little softer. The F7
  key that switched between these looks is gone, as is the look's name in the
  top left corner.

## X1713

- With the OpenGL renderer a smoke or gas cloud no longer shows a picture of the
  world from an earlier moment where it should be, with no smoke in it. Since
  X1699 the part of the screen around a cloud was left as an earlier frame had
  it, often the one from when the grenade was thrown, so that turning the head
  showed pieces of that old view there.

## X1711

- The sparks off burning white phosphorus no longer leave a trail of grey
  smoke behind them. Each spark let out about fifteen little puffs of smoke as
  it flew, nine in ten of all the particles a phosphorus grenade made, and
  every one of them had to be moved and drawn. The sparks themselves fly, glow
  and fade as before, and the white cloud and NTM's flames on the ground are
  unchanged. Sparks off lava still smoke.

## X1709

- For now, F7 (Controls, "Smoke look (temporary)") steps smoke and gas clouds
  through three ways of drawing them for less, to try in the game before one is
  kept, and all three together. In look a, inside a cloud the smoke is drawn
  coarser and laid over the walls by their depth. In look b, the smoke far off
  is gone through in longer steps. In look c, the smoke's grain has one layer of
  noise instead of two. Looks a and c change nothing below the high smoke
  quality. Once pressed, the top left corner shows the look and the GPU's time
  on the smoke. Leaving the world goes back to the look as now. The key and the
  looks not kept will go again.

## X1707

- F3+B no longer slows the game to a crawl near mobs in NTM's power armour and
  suits. Each piece of the armour now has its outline worked out once and
  carried along with the piece, where before the whole mob's outline was worked
  out again for every pose. Where a piece lies flush against another piece or
  against the mob, the line between them is now drawn. Other mobs are outlined
  as before.

## X1699

- Smoke and gas clouds cost less to draw. A cloud that fills only part of the
  screen no longer costs as much as one that fills all of it. Smoke in front of
  the sky's clouds or of glass far behind it is no longer drawn twice. A ray
  through dense smoke stops when 3% of the light is left (was 1%), too little
  to see. Each step of a cloud takes about a tenth less time on both the
  client and the server.
- Dense smoke in front of glass or the sky's clouds no longer has holes a pixel
  or two wide in it.
- With the Vulkan renderer the game no longer stops at an error while loading
  its resources: three of the smoke's shaders did not load there.

## X1690

- A block of NTM's C4 or semtex going off no longer stutters the game for the
  next two or three seconds. NTM's blast threw a puff and a smoke at every
  block it reached, tens of thousands of particles for one block of C4. It now
  puffs and smokes at no more than 1,500 of those blocks, spread evenly over
  the blast: the flash is the same, the white puffs it leaves behind are
  sparser. NTM's torpedo, crashing plane, volatile and gold creepers,
  discharge beam and bursting boilers use the same effect and get the same
  limit. The blast itself, the blocks it breaks and its damage are as before.
- NTM's spent casings lying still on the ground cost the game next to nothing
  while they lie. NTM worked out every casing's fall against the blocks around
  it every tick, lying ones too, which in a long firefight added up with the
  number of casings on the ground. A casing that has come to rest now sleeps
  until the block under it changes; it looks and lies exactly as before, and
  still falls if the ground under it is blown away.

## X1687

- Mobs in NTM's power armour and suits, and NTM's own mobs, no longer slow
  the game down near the player: taking their hitboxes made NTM draw their
  models a vertex at a time instead of its fast way, which a handful of AI
  bots in power armour made plain. They are drawn NTM's fast way again. The
  hitboxes are the same as before.

## X1679

- NTM's white phosphorus now lets out this mod's smoke: a dense white cloud
  about 20 blocks across that hides what is behind it as a smoke grenade does
  and stays while the phosphorus burns (about half a minute). The hand grenade
  gets it in place of NTM's faint white haze, which is much lighter on the
  frame rate, inside the cloud above all. The rocket, the artillery shell (the
  cluster shell's too) and the HIMARS rocket get the same cloud, the 40 mm
  round a smaller one (about 16 blocks); the artillery and HIMARS get it in
  place of their short mushroom puff, keeping the flash of the blast. The
  blasts, the fire on the ground with its flames, the hand grenade's sparks,
  the burning and the blocks set alight are NTM's as before. With smoke turned
  off on the server all of them stay as NTM had them.

## X1676

- The cloud NTM's chemical thrower leaves no longer hurts the one who fired it
  until 3 seconds after the last of their gas has come out into it, as the
  stream itself never does, so spraying a wall at point-blank range no longer
  kills the shooter at once. After that it hurts them like anyone else.

## X1674

- NTM's phosgene creeper now leaves a phosgene cloud of this mod's gas (doses,
  gas mask) where it blows up, as big as NTM's mist was, in place of the mist.
- NTM's chemical thrower now leaves its gas behind where the stream ends: half
  a gas grenade's worth for every second of stream. Chlorine, phosgene and
  mustard are this mod's gases. Steam, hot air, cold oxygen, UF6, PuF6 and
  waste gas become clouds in the fluid's colour that do what NTM's mist of that
  fluid does: steam scalds, the hotter the worse, cold oxygen freezes and
  slows, the fluorides burn and contaminate, waste gas contaminates. Burning
  gases still burn in the stream and leave nothing, as before. With smoke
  turned off on the server both stay as NTM had them.

## X1671

- The gun at a wall: drawing a gun in the open no longer sometimes turns it up
  as if at a wall, and running or walking up stairs, over slabs or past a low
  ledge no longer raises it (a ledge no higher than a step is not a wall). A
  reload, an inspection, a jam or drawing the gun now plays in full: the gun
  comes out of its pose at the wall while the animation runs and goes back
  after (firing keeps the gun drawn back as before). Closer to a wall the
  run's and the walk's swing give way to the wall's pose instead of adding to
  it, and pressed against the wall only the wall's pose is left.

## X1665

- Smoke and gas now drift with the wind. The wind is the same over the whole
  world, turns slowly over 10 to 20 minutes and blows by the weather: half a
  block a second in clear weather, a block in the rain, two in a thunderstorm,
  so a smoke screen moves about 10 blocks in the clear before it thins. It
  blows only where nothing is overhead and is weaker for a few blocks behind a
  wall. Under a roof the air stirs only near an open door or window: a room
  with one airs out, faster the stronger the wind, and a shut room keeps its
  gas as before. There is no wind in the Nether or the End.
- Heavy gases (chlorine, phosgene, mustard) can now run 8 blocks down from
  where they burst, twice as far as before, so they flow into cellars and deep
  trenches, and they hug the ground harder in the wind.

## X1663

- Smoke and gas no longer leak through a shut NTM door. Before, they went
  through the secure access, sliding (QE), cargo, water and sliding seal doors,
  the metal, office, bunker and red doors and the steel trapdoor as if they were
  open. Every NTM door, the silo hatches and the blast door included, now holds
  them while shut and lets them through once open, as vanilla doors and
  trapdoors do.

## X1660

- Close to a wall, the gun in your hands (first person) is drawn back and its
  muzzle raised instead of reaching into the block, the more the closer you
  stand. How far a gun reaches is taken from its own model, at the size NTM
  draws it in other players' hands. Blocks you can walk through, like grass, do
  not count. You can still fire: holding the fire key brings the muzzle back
  level while the gun stays drawn back, and aiming brings the gun back to your
  eye. `gun_fireext` and `gun_pa_ranged`, which have no NTM gun model, are left
  as they are.

## X1656

- ⚠ Breaks compatibility: the dynamicCrosshair config key is gone. The dynamic
  crosshair is always on; an old config's line is left unread.

## X1654

- ⚠ Breaks compatibility: the botMoves config key is gone, and with it
  `/gunfeel botmoves` and its `old` mode. AI soldiers always turn, start, stop,
  throw and roll as recorded from people; a script, a command block or a
  datapack function that calls the command no longer works.

## X1649

- A dynamic crosshair replaces NTM's while you hold an NTM gun: it opens with
  your shot's spread (crouched tighter, moving and in the air wider) and jumps
  out with each shot's kick. The style goes by the gun: pistols and revolvers a
  corner, SMGs brackets, shotguns a square, launchers and the heaviest guns a
  ruler, the rest a cross. It hides while aiming down the sights where NTM
  hides its own; the Stinger keeps NTM's. Setting `dynamicCrosshair`.

## X1645

- AI soldiers roll forward the way a person does: a dive out of the run, over
  the back and up again.

## X1643

- AI soldiers running into cover drop into a crouch the way a person does,
  their legs slowing into a squat, and get up out of it into a run (or, aiming,
  into a walk) with a person's first steps.

## X1640

- A hit marker round the crosshair when your shot hurts someone: white strokes
  on the body, red on the head, a quiet tick or ding, and a bell on a kill.
  It covers NTM's bullets, beams and blasts, and replaces the electroshock
  shell's own mark. Setting `hitMarker`.
- A red arc round the crosshair shows where damage you take came from and stays
  pointing there as you turn. Setting `damageIndicator`.

## X1637

- The M2 and the AM-180 overheat. About 180 rounds of the M2 in one burst, or
  three magazines of the AM-180 one after another, take the barrel to its
  hottest; it cools in about a minute, four times as fast in water or rain.
  Hot, the barrel smokes at the muzzle and hisses, the shot spreads up to four
  times the gun's own and the barrel wears up to five times as fast. The
  AM-180 jams in the burst; the M2's round left in a hot chamber can go off on
  its own a moment after the trigger is let go. The heat shows as a bar under
  the gun's condition in the HUD. AI soldiers fire shorter bursts as their
  barrel warms and wait for it to cool near the top. The minigun's turning
  barrels do not overheat. The server key `gunOverheat` scales the heat, `0`
  turns it off.

## X1633

- AI soldiers creeping along with their gun up, aiming or shooting, walk as a
  soldier does, ahead, aside and back, easing into it as the gun comes up.

## X1631

- An AI soldier that is walked back or aside as it pulls up from a run no
  longer flings a leg out and snaps it back.

## X1629

- AI soldiers walk, run and sprint with legs recorded from people, each soldier
  in a stride of their own: one of ten runs (nine of them for the walk), one of
  three sprints, and one of two walks when creeping along slower. Their legs
  stay apart, and each foot stays where it comes down. `/gunfeel botmoves old`
  brings back the previous legs.
- An AI soldier setting off at a run no longer snaps a knee as both feet leave
  the ground.

## X1627

- AI soldiers throw a grenade the way a person does: a short overarm swing
  recorded from a person, their eyes kept on the target, the rifle held in the
  left hand at their side with its muzzle down, then back in both hands.
  Crouched, the shoulders stay down through the throw.
  `/gunfeel botmoves old` brings back the old throw.

## X1624

- AI soldiers' legs no longer pass through each other as they turn on the spot,
  set off or pull up, and a soldier going straight back from a run no longer
  starts to pull up on the way (its legs jolted).

## X1622

- AI soldiers set off from standing and pull up from a walk or a run the way
  people do: their legs play a recorded start and the last steps of a recorded
  stop, each foot staying where it comes down instead of sliding under them.
  `/gunfeel botmoves old` brings back the previous steps.

## X1620

- AI soldiers turning slowly on the spot step round the way people do: their
  legs follow a soldier's turn recorded from a person, each foot staying put
  until it steps, the hips turning ahead of the feet and settling as the turn
  ends. `/gunfeel botmoves old` brings back the previous steps.

## X1617

- An AI soldier reloads with the rifle brought up close in front of its chest,
  muzzle up, and puts the new magazine in just under its line of sight,
  instead of working low at its hips where it could not see the magazine.

## X1613

- An AI soldier reloading keeps its eyes and head on the threat instead of
  looking down at the magazine, so its head stays where it sees and is shot
  from.

## X1609

- An AI soldier hit nods its head again as much as the flinch has it, up to
  all of it, still with the head where the soldier sees and shoots from. Before,
  most of the nod was cut so the head would stay put when looking up, down or
  aside.

## X1606

- An AI soldier that comes into sight already running, or is put back on its
  way, is drawn at its own pace at once instead of walking slowly with its
  feet sliding for half a second.

## X1600

- AI soldiers going into a room keep their guns on the dead corner of their
  side for the first second through the doorway, whatever they hear or are
  hit by from where they cannot see, and notice whoever stands in there
  sooner on every entry, not only after their own grenade. When one of them
  is killed inside, the others no longer walk in after him one by one: those
  still outside hold the doorway and those inside turn to where the shot
  came from.

## X1596

- AI soldiers carry their weight: they lean into a start and back as they
  pull up, lean into a turn, and settle after stopping, their head staying
  where they look from. Raising and lowering the gun and setting the feet
  down ease in and out instead of starting and stopping with a jolt.

## X1592

- A hit no longer throws an AI soldier's head about: its flinch folds the
  trunk at the hips and turns it about the neck while the head stays where
  the soldier sees and shoots from, so a shot at the head drawn is a shot at
  the head it has. The head itself nods less in a flinch.

## X1589

- AI soldiers going into a room after their own grenade are ready for
  whoever it left alive: one still standing in there, even off to the side
  where they are not looking, is noticed sooner and shot, though not in
  under a quarter of a second. Before, a wounded enemy thrown into a corner
  by the blast often fired first at the man in the doorway.

## X1580

- AI soldiers who find no way to the ladder up a shaft after a lost enemy
  try again a moment later instead of standing at its foot searching for
  good, and while they are stuck one of their squad waiting its turn goes
  up in their place.

## X1575

- AI soldiers break into a run and slow from it smoothly, without a jolt
  of the legs as they go from a jog to a sprint and back, and a hit pushes
  their body away from the shot for a moment: hit from the side they sway
  aside, their head still where they look from.

## X1567

- The AI soldier sent to throw a grenade into a room before the squad goes
  in no longer forgets it the moment it fires at something or hears a
  noise: with no foe in sight and no one shooting at it, it steps to the
  doorway and throws, and one handed the grenade does too. Before, the
  squad often went in without one.

## X1563

- AI soldiers waiting their turn while two of their squad go after a lost
  enemy a long way, such as up a deep shaft, no longer forget that enemy
  and stay behind for good: they keep it in mind while the others are still
  searching, and follow when their turn comes.

## X1557

- AI soldiers turn smoothly: their body comes round after the head and the
  gun in an easy sweep instead of snapping a quarter turn at a time, and
  standing still their feet stay planted while they turn and step round
  one at a time rather than sliding over the ground.

## X1552

- AI soldiers keep clear of the whole blast of a grenade one of their squad
  throws in through a bunker's slit or drops down a shaft, not just its
  nearest part. Squad mates behind a wall from the slit's grenade wait
  there until it goes off instead of walking on into the open.

## X1547

- An AI squad gathering beside a doorway no longer stands where a foe inside
  the room can see it: a spot in view through the doorway is traded for one
  further along the wall, out of sight, and the squad comes up to its spots
  round the ground the room overlooks rather than across it.
- An AI squad looking into a room from round its doorway now starts from the
  spots furthest from it and closes in, the spot right by the doorway last,
  instead of starting at the doorway's edge.

## X1538

- AI soldiers no longer walk into the blast of their own squad's grenade
  thrown into a room before an entry. Squad mates who are not part of that
  entry and stand behind a wall from it wait there until it goes off,
  instead of searching on along the wall into the line of the doorway. A
  squad mate in the open now keeps clear of all of the blast's reach.

## X1532

- AI soldiers no longer now and then shoot one of their own who runs across
  in front of the gun a few blocks off: before each shot they check where
  that one will be when the bullet gets there, along the line the bullet
  really takes from the gun's muzzle rather than from the eye.

## X1525

- An AI squad about to go into a room first looks into it from round the
  doorway, where there is room to: the ones beside it step out wide and
  close in bit by bit, guns on the edge of what comes into view by the
  doorway's wall, so a foe waiting by a side wall is found before anyone
  walks in. A foe seen this way is fought or gets a grenade first; one
  still there after the grenade gets another, or they hold beside the
  doorway while it is in sight. A foe already known inside gets its grenade
  before the look. Going in, the first two each take their own side, guns
  on the corners beside the doorway (server key `aiEntrySlice`).

## X1514

- The two bullets of a Duplex round now spread six times as wide: the
  second goes about 20 milliradians off the first one's line instead of 3,
  so at 50 blocks they land about a block apart.

## X1512

- An AI soldier sent to stand near a spot, such as a squad gathering at a
  hatch, no longer freezes a step short of it with the whole squad waiting
  on it: it takes that last step.
- An AI squad going a long way round, such as down a long tunnel, no longer
  turns back halfway because the ground it was walking over was forgotten
  under it.

## X1510

- An AI squad moving up in bounds keeps its covering half in place: a soldier
  holding its spot facing the enemy is no longer shoved off it by its own
  squad mates running past. They step around it instead. Players and other
  mobs push it as before.

## X1505

- AI soldiers looking through an area inside a house with a single doorway
  no longer wander out of it round the corner and off across the field;
  they look through the room the area is in.

## X1502

- AI soldiers who see or hear one of their own shot down nearby now know
  roughly where the shot came from and keep their guns on that spot, so a
  squad going into a room is far less likely to walk in one after another
  to a foe waiting by the doorway. With no grenade to throw in first, they
  hold beside the doorway while that foe is about.

## X1494

- The small nuclear blasts' shock ring now leaves the old smoke lying over
  the ground behind it, and dies out where their waste ends; that waste now
  reaches about three times the blast's radius, whole to about twice it and
  thinning out in patches beyond, the nuclear .50 round's the same way.

## X1490

- An AI squad clearing the building where it shot down a foe no longer
  drops the job when every room left already has two of its own in it for a
  moment. It goes on until the building is checked or the time runs out.
- An AI squad no longer throws a grenade into a room before going in when a
  villager, a trader, a tamed pet or a named creature is in it or close
  enough to be caught by the blast. It goes in without one. A wild animal
  doesn't stop the grenade.
- A squad that goes in after a foe it still knows is alive throws its grenade
  as usual, even if that room was turned down for a grenade after an earlier
  fight.
- Two of a squad going through the same narrow doorway into a building no
  longer push at each other in front of it for good. One steps back and lets
  the other through.
- A new order from the side's commander now calls a squad off clearing such a
  building. An order it already had before the fight doesn't.

## X1484

- An AI soldier's armour now keeps radiation out as a player's does. NTM let
  all of it through to a soldier, as to any mob, so one in a full DNS set died
  within seconds by a nuclear .50's blast. Other mobs are as before.
- The nuclear .50's blast now lays the ground waste as a nuke does, still
  breaking no blocks: grass, podzol and mycelium in its reach die, leaves
  turn dead, flowers, tall grass, saplings, crops, mushrooms and snow are
  gone, and uranium ore turns to schrabidium or scorched uranium ore. Wood is
  left unburnt.
- NTM's ammo bags, the plain one and the infinite one, now take the mod's
  rounds (the rubber slug, the electroshock shell, the Duplex rounds and the
  nuclear .50), and guns reload them from the bag.

## X1476

- The small nuclear blasts' shock wave now shows as a ring rolling out over
  the ground as a bomb's does, at a bomb's pace, out to about five times the
  blast's radius, instead of specks of smoke where it struck.
- The small nuclear blasts (the Fat Mine, the Fat Man's standard shells, the
  artillery mini nuke and the rest) now lay the ground round them waste out to
  about twice the blast's radius as a nuke does: grass and leaves dead, plants
  and mushrooms gone, now and then uranium ore turned to schrabidium. Logs,
  planks and coal stay as they are. Server key `miniNukeWaste` (`false`: no
  waste, as NTM's own).

## X1468

- AI soldiers spawned with /armsai in a full DNS, FAU or euphemium set now
  have the same invulnerability pool as a player in it: hits are called off
  while it lasts, then a vulnerability window opens and the pool recovers.
  Other mobs are unchanged.

## X1466

- The 5.56mm and 7.62mm Duplex Rounds now take small weapon steel casings in
  the ammo press instead of small gunmetal casings. The rest of the recipe is
  the same.
- The 12 gauge electroshock shell now takes three tantalum capacitors and a
  gold coil in the ammo press instead of a capacitor and a copper coil.

## X1463

- An AI soldier at the foot or top of a shaft its side climbs no longer goes
  off to other cover while one of its own on the ladder is in its line: it
  waits its turn and comes up with the rest.

## X1459

- AI squads change their orders less often for nothing. A squad flanking an
  enemy whose way round is lost keeps its place while the enemy stays near;
  a squad scouting for an enemy it then finds pushes on under the same order
  instead of starting over; and a squad with a soldier down to his last
  magazine is not sent forward again just before it falls back for rounds.

## X1456

- An AI squad now falls back for rounds a magazine sooner: once most of its
  soldiers have one magazine or none left besides the one in the gun, not
  only once they are empty. Squads running dry one soldier after another are
  no longer sent forward just before they turn back. Its supplier now tops up
  a soldier with one magazine left too, and the squad goes back into the
  fight once none of it is short. A soldier left short with no rounds brought
  for about a minute fights with what it has, so a squad without a supplier
  does not stand back for good.

## X1448

- The small nuclear blasts' mushroom cloud now starts hot, fiery orange (green
  for balefire) and greys as it cools, as a bomb's does, instead of grey from
  the start.

## X1442

- The new rounds now have tracers. Both bullets of a Duplex round draw the
  tracer of their calibre's SP round and leave its bullet holes. The nuclear
  .50 draws the .50 SP's tracer, and the rubber slug draws the 12 gauge
  slug's. Neither leaves a hole. In water a Duplex bullet acts like its SP
  round, and the rubber slug like the slug.
- The 12 gauge electroshock shell now draws the slug's tracer too. It
  leaves no bullet holes.

## X1437

- An AI soldier now notices an enemy right at its back, within about a block
  and a half, even one standing silent: a little slower than one in front of
  it, and a player crouching still there much slower, so one can still lie
  low behind it a while. A block between them hides as before. Two foes no
  longer stand a block apart for good with nobody firing.
- An AI soldier on its way to cover that gets nowhere while one of its own
  keeps it from firing now looks for other cover instead of standing there.

## X1434

- Three new rounds for NTM's guns, made in NTM's ammo press:
  - **12 Gauge Rubber Slug** for NTM's 12 gauge shotguns (all but the
    Shredder): latex, smokeless powder and a shotshell casing give six, rubber
    in place of the latex twelve. A hit does 6 damage to one with no armour,
    less through armour as any bullet, and never takes anyone below 4 health:
    it cannot kill. It pushes the one hit back about 3 blocks (less from afar,
    heavy mobs not at all). A player hit is slowed by 60 % for 1.5 seconds and
    has their movement mixed up for 4: forward and back, left and right, jump
    and sneak swap (whatever keys they are bound to; sprint, attack and use
    stay). An AI soldier hit is slowed as well and its aim swings off for 4
    seconds. An undead mob (not a boss) runs from the shooter for 4 seconds
    and cannot be frightened again for 10 more.
  - **5.56mm and 7.62mm Duplex Rounds**, wherever NTM's soft point round of
    the calibre goes: twice the lead and powder of it, as many rounds. A shot
    fires two bullets at once, the second just behind the first and a few
    milliradians off its line, so both go the same way. Each bullet goes
    through things as the soft point does and does 70 % of its damage.
  - **.50 BMG Nuclear Round** for the AMAT rifles only (the AMAT, the
    Subtlety and the Penance): two americium-242 nuggets, a schrabidium
    nugget, two TATB charges and a steel large casing give one. It does no
    damage of its own: wherever it hits, at any range and point blank too, it
    goes off as a mini nuke a little smaller than NTM's Fat Mine (80 % of its
    blast and radiation), which breaks no blocks. It wears the rifle out from
    new in 3 shots (AMAT), 6 (Subtlety) or 10 (Penance); wear spreads its
    shots a quarter as much as other rounds', and a worn-out rifle does not
    fire it at all (other rounds it still fires).

## X1424

- AI squads going down a ladder shaft now get all the way to its floor and
  step off the ladder, instead of hanging on the rungs above one another or
  standing in the way at the foot.

## X1422

- NTM's small nuclear blasts (the Fat Mine, the Fat Man's shells, the
  artillery mini nuke, the nuclear creeper, the nuclear grenade and the rest)
  now rise as the mushroom cloud of NTM's nuclear bombs, sized to the blast,
  instead of their own flash and wave; a balefire one as the balefire bomb's
  green cloud. A Tiny Tot volley makes one cloud. They keep their own sound,
  without the bombs' screen flash, sound and shake. A blast past the
  simulation distance, where the cloud would not show, keeps NTM's own.
  Server key `miniNukeCloud` (`false`: NTM's own).

## X1416

- AI squads now take a room hollowed out of plain rock as a building when
  someone has plainly lived in it: a door hung in its way in, a hatch, glass,
  a lantern or a ladder. Such a room is entered and cleared like any other,
  instead of searched as a cave. A door counts for the smaller side of it: a
  room dug off a tunnel is a building, the tunnel is not. A hollow with no
  such sign is a cave as before, and old mines and fortresses stay caves.
  The cave right by an ancient city's walls reads as a building too.

## X1412

- An AI squad that shoots down an enemy it knew of inside a building no
  longer stops there: those nearby clear that building all the same, as
  there may be more inside. They stack up by the way in and go in together;
  a grenade goes in first only if the room is small enough for it to cover
  and none of their own side is in it. A new enemy in sight comes first.
- An AI squad that had thrown a grenade into a room no longer waits beside
  the way in for good when all of it took part in the entry.

## X1408

- An AI soldier that lost sight of an enemy no longer forgets it while it
  still hears it from the same place: a shot or other noise it hears itself
  from where the enemy went out of sight keeps it searching there. A sound
  from elsewhere, or none, and the enemy is forgotten as before.

## X1403

- An AI squad that has gone round a held shaft by another way now takes the
  room at the end of it by its room drill: it stacks up beside the way in,
  throws a grenade in and goes in together, instead of walking into the
  doorway one after another.

## X1401

- AI squads: a pinning-and-flanking pair that is made again (the squads swapping roles, one sent to scout and
  back, or a partner lost) keeps the time it had for the way round instead of starting it afresh.

## X1393

- An AI squad after an enemy down a shaft that is too deep for a grenade, or
  whose foot it finds held, now first looks for another way down to where
  the enemy went, such as a sloping tunnel. If one is found that is at most
  three times as long as the way down the shaft, or at most sixty blocks
  longer, the squad goes round by it and no one climbs down the shaft; those
  already on the upper half of the ladder climb back. If the squad is shot at
  on the way round, it gives that way up and takes the shaft after all, once.

## X1389

- AI squads: a squad that splits on the move keeps its one task — both parts go on together and take one
  place at the enemy group, instead of one part being sent to the reserve where it stood; a squad pinned down
  that splits calls one squad round, not two.

## X1380

- An AI soldier keeping a way out under fire while its squad moves no longer
  opens up on the place the enemy was last seen and then swings onto the way
  out: its first burst waits the moment it takes to pick the way out. Looking
  or firing out round its cover, it steps out at a side it can see the place
  from, where its cover has more than one.

## X1375

- AI squads moved by their staff while far from every player now cross a river
  by its ford. Before, they could stop at the bank beside the ford, trying to
  go straight over deep water, and stay there until a player came near.

## X1368

- An AI squad going down a shaft after an enemy no longer climbs down it one
  after another into the fire of those holding its foot. Down a shaft too
  deep for a grenade it drops a smoke grenade first, if it has one, and goes
  down close under the cloud. With no smoke it sends one at a time: when the
  one down there is shot, or seen or heard under fire, the others stop
  coming. Those on the upper half of the ladder climb back, and the squad
  holds the hatch from beside it instead, not over it in the line of fire. A
  minute later, with nothing more heard from the foot, it tries once more,
  unless the shaft has already cost it a soldier: then no one goes down it
  again without smoke for five minutes.

## X1364

- AI soldiers no longer shoot their own squad mates with fire aimed at a
  spot short of them, such as covering fire into a room their squad is
  clearing: they hold fire while one of their own stands anywhere along
  the line until a block that stops bullets, behind glass or a door too.

## X1360

- An AI squad sent round the flank no longer gives its signal to attack when the
  enemy it lost sight of has moved on: it now judges whether it is round to the
  side by where its staff last placed the enemy, not by the spot where it last
  saw them.

## X1358

- An AI soldier left on a ladder with nothing to do (its search or order over
  while it climbed) no longer stays on the rung: it climbs on the way it went
  to the ladder's end and steps off, or off at the nearer end when that is a
  step or two away.
- AI soldiers who lose a foe up a shaft over them (out of NTM's bunker, say)
  now go up its ladder to the way out at the top and search from there; before,
  a foe lost sixty blocks up was out of their search, and they stood at the
  foot.

## X1356

- AI soldiers go down a ladder past one or two rungs knocked out of it (shot
  out in a fight in the shaft, say), dropping onto the rung or floor under
  the gap; before, such a gap closed the way down for good. A gap of
  more than two is still no way down, and no gap is climbed up.

## X1347

- AI soldiers going down a long ladder (such as the sixty-block shaft of NTM's
  bunker) no longer stop and hang halfway down it; they climb on down to its
  foot.
- `/armsai bunker` now puts the squad in a row behind a low wall, out of the
  slit's sight, so it takes the bunker by its drill (out of the slit's fire,
  along the wall, a grenade in) instead of shooting the one inside through the
  slit from where it stands.

## X1345

- An AI squad sent round the flank for a pinning squad now gives its signal to
  attack only once it is truly round to the side of the enemy. Before, it could
  signal while still on the way, near the front, and the two squads came on
  from almost the same side.

## X1341

- An AI squad sent by its commander keeps bounding by halves all the way to
  its place, one half in cover while the other moves, also on the last
  stretch past the end of the commander's route or after giving up a route it
  could not walk. It takes that stretch straight only where the commander's
  map shows no deep water or cliff on it: a river is still crossed only when
  the commander orders it.

## X1331

- An AI soldier sent with its squad into a house through a narrow doorway no
  longer gives the place up while it waits its turn behind its own in the
  doorway.

## X1329

- An AI soldier who joins a squad while it is crossing a river now goes over
  with it by the crossing drill: on the near bank they wait their turn (or go
  with the last if the rest are over), on the far bank they take a place with
  those holding it. Before, such a soldier could stand idle until the crossing
  was over, or start a crossing of their own.

## X1323

- With Sodium installed, bots' hands no longer show a patch of the armour's
  sleeve (or the agent's suit) where the palm should be.

## X1311

- When the AI soldier who was to throw a grenade into a room or round a
  trench's turn is shot, cannot get to the opening or runs out of time,
  another of the entry who has a grenade throws it instead; only when none
  can do they go in without one.

## X1309

- AI soldiers coming up a ladder through a hatch no longer hang on its top
  rung: they climb on until they can step off on to the ground, and one that
  finds no cover while on a ladder gets off it first instead of fighting from
  it.

## X1307

- Gunshots carry by the gun, for players and AI soldiers alike: a silenced gun
  is heard only close by, energy weapons a little further, pistols 48 blocks,
  shotguns and launchers 64, rifles 80, machine guns 96 and anti-materiel
  rifles 128 (NTM: 16 for every gun). A shot is no louder close by, only
  heard further; squads nearby now hear a fight and come to it. The server
  key `gunshotRange` scales the ranges, `0` puts back NTM's 16.
- A squad crossing a river by the drill smokes the far bank whenever the
  crossing is watched: under fire, after its own shots have given it away, or
  knowing of a foe at the far bank. Before, only under fire.

## X1297

- AI squads sent by their commander no longer go round and round the wall of
  a house with no way in when the place they were sent to is inside it or on
  its roof: they head for ground at about their own height, give the place up
  after a few legs that get them no nearer, and do not pick a place they could
  not reach again.

## X1293

- A 12 gauge electroshock shell that hits someone already shocked, or in the
  immunity after a shock, now does 90 % of a slug from the same gun, against
  the same armour and at the same range (with the mod's balance;
  `balance = ntm` keeps the light hit). It still does not shock again.
- A shocked player sees discharges jag in from the screen's edges and a light
  bluish vignette round it, both as strong as the HUD's glitch and fading
  with the shock (`shockGlitch`); the HUD still shakes.

## X1291

- AI squads march to a fight at a jog instead of a sprint; they still storm
  and fall back at a run.
- AI soldiers' legs no longer swing between the jog and the sprint while they
  run at an even pace.
- New client setting `botRunGait` (`/gunfeel botrungait`): AI soldiers' legs
  on the run as before (`vanilla`), with fewer steps (`tempo`) or with longer
  steps (`stride`).

## X1289

- AI soldiers open trapdoors (NTM's steel hatch too) and climb ladders up and
  down; a ladder is never taken for cover. A foe lost under the ground down a
  shaft is gone after by the drill: the squad gathers off the hatch, a grenade
  goes down first when it reaches the foot before its fuse is out, then they
  go down one after another, the first at the foot holding the way out, one
  staying up by the hatch till the others are down. Server key `aiHatches`
  (true).

## X1287

- AI soldiers that watch a corner the foe could come round from fire bursts at
  that corner while one of their squad is on the move, instead of holding
  fire: a squad moves under covering fire again.

## X1284

- AI squads report to their commander: contact, losses, being pinned down,
  out of rounds, at their place, unable to get through. The commander gives
  its orders again at once instead of at its next round of orders.
- A squad pinned down by enemy fire holds where it is and fires back while
  the nearest free squad goes round the enemy; when the squad going round is
  the one pinned, the two change over. Pinned for 20 seconds and still losing
  men, it throws smoke and falls back. Server key `aiCommanderReports`
  (true); false: the commander answers no report, as before.

## X1277

- NTM's spent casings are drawn by the graphics card, all of a kind at once:
  the same look, less time a frame with many casings around (`casingInstances`,
  on by default; NTM's own way under an Iris shader pack).
- The thermal outlines of NTM's armour and thermal sights take less time to
  draw, the same lines.
- A new sound no longer holds the frame while the sound thread is busy (heavy
  fire, Sound Physics Remastered): fewer stutters; in heavy fire a sound may
  start a few milliseconds later (`soundNoWait`, on by default; false = the
  game's way).

## X1274

- AI soldiers that lose a foe behind a long wall share its ends: each looks
  for a corner the foe could come round that none of its squad watches yet,
  instead of all watching the nearest end.

## X1271

- Soldiers take a bunker by its firing slits: they keep out of a slit's field
  of fire, the machine gunner fires into it, and one of the squad goes along
  the wall to the slit, steps out before it and throws a grenade in.
  `/armsai bunker` builds a bunker with someone inside and a squad beside you
  to watch it (server key `aiBunker`).

## X1269

- An AI squad sent to pin an enemy group now picks a place to fire from that
  it can get to out of the enemy's sight, where there is one: of the places
  50 to 80 blocks off the group on its side that see it, the one whose way
  there is least in the enemy's sight short of its last 20 blocks. Where none
  is clearly better, it goes to the place it went to before.

## X1265

- Soldiers no longer swim a river on their own. With an enemy across the
  water and no order, a squad holds its bank, sends two riflemen along it to
  look for a bridge, a ford or a narrow place, and reports to its command.
  Ordered across, it crosses by the drill: a pair goes first and secures the
  far bank, the rest follow in pairs while the machine gunner and marksman
  cover, and the cover crosses last. Smoke only under fire; one shot at before
  mid-river swims back and tries again.

## X1258

- An AI squad pinning an enemy group and the squad sent round its side now
  work as a pair. The one going round signals when it gets to its place, runs
  into the enemy within 20 blocks or is shot at; then it goes in while the
  pinning squad keeps the enemy's places under fire. Till then it keeps going
  round rather than stopping to fight from afar. If it is not round in time
  (its way's length over the ground at a walk, half as long again, and 30
  seconds more, at most 90 seconds), both squads go in. It goes round on the
  side nearer to get to (by a ford, where a river lies between); where neither
  side is got round to in the pair's time, or before the commander has mapped
  the ground, the other holds the best place about it instead. A squad pinning or holding a place no longer
  chases a lost enemy more than 24 blocks from it. Server key
  `aiCommanderPairs` (true); false: each squad goes about its task on its own,
  as before.
- A bounding AI squad no longer runs on with no one covering it when the
  soldiers of one of its halves leave it: it is halved again.

## X1236

- Less CPU per frame with many AI soldiers on screen: a soldier's pose is
  worked out once a frame instead of once for its body and each armour piece.

## X1231

- AI soldiers looking round as sentries notice a foe in front of them again,
  and go where they are sent: since X1223 a sentry's look round could turn
  its head away from someone it had just glimpsed and stopped its walk every
  tick. A sentry now looks up to 60 degrees either side of the way it faces
  and turns its head to anyone it glimpses.

## X1227

- Soldiers no longer shoot their own: they hold fire with a comrade close
  beside them, and a machine gun keeps a wider line clear for the kick of its
  burst.

## X1225

- Soldiers crossing a river no longer shoot through their own waiting at the
  water's edge or swimming, and the bank's covering fire lifts off the place
  where those already over are going in.

## X1223

- AI soldiers that lose a foe behind a wall at close range no longer stand
  upright in the open: with no cover to wait in they go down on a knee, unless
  that would hide the place they watch. A soldier that
  knows of no one looks slowly round as a sentry, its head turning at most
  1.5 degrees a tick, instead of staring one way.

## X1217

- An AI soldier that answered a contact with a burst from where it stood no
  longer keeps firing at the spot its target fell, standing calm with no one
  in sight, for the rest of the fight.

## X1212

- Soldiers going into a room or round a trench's turn behind a grenade keep
  to their places beside the way in until it has gone off, even with a foe in
  sight, instead of stepping round into their own blast.

## X1210

- An AI machine gunner kept as its squad's base of fire no longer goes after
  the foe itself when its riflemen get far off going round the side. Over 16
  blocks from them it was put out of their squad, fought as a rifleman again
  and went looking for the foe for some seconds. It now stays one of its squad
  up to 32 blocks off (was 16).

## X1202

- A squad crosses a river to a foe on the far bank by waves: the machine
  gunner, the marksman and a rifleman or two keep the foe under fire from the
  bank, one throws smoke onto the far bank, half the squad (four at most)
  swims over and holds past the bank, then the rest, the machine gunner last.
  One shot at while swimming on the near half turns back and goes with the
  next wave. Server setting `aiCrossing` (on).

## X1194

- Being shot at by many AI soldiers costs much less frame time. NTM drew every
  spent casing lying around (each lives 12 s: about 200 of them under the fire
  of 32 soldiers) in every frame, wherever it lay. Now casings off screen or
  over 48 blocks away are not drawn, and at most the nearest 96 on screen are.
  The casings still fall, lie and smoke as before. New client setting
  `casingMax` (96 by default; -1 for no limit, 0 for none).

## X1187

- The AI commander's ways go by a ford rather than straight through deep
  water: soldiers stop at a river too deep to wade, so a squad sent across
  one no longer stands at its bank. A way round by a ford still keeps out of
  the enemy's sight where it can: it is measured against the shortest way
  there, not the straight line across the river.

## X1165

- AI soldiers now also go into trenches two wide, and count a fire step as
  part of its stretch.
- An AI soldier running from a grenade now counts a place as behind cover
  only if all of it is hidden from the blast, so it no longer stops just
  round a trench's corner a block and a half from the grenade.

## X1163

- AI squads sent by their side's commander go along its ways as soldiers
  would. Far off and out of the enemy's sight they march in file at a run.
  Within 100 blocks of an enemy, or in its sight, they bound: half the squad
  (its machine gunner and marksman first) kneels in cover facing the enemy
  while the other half runs to cover a dozen blocks farther along the way,
  then the other half goes. In the enemy's sight and within 60 blocks they
  creep, crouched, one or two at a time from cover to cover. The last 25
  blocks of an advance are an assault: at a run, and for 20 seconds they do
  not hold back in the fight that follows. Cover is a place the commander's
  map has out of the enemy's sight, or a block that hides from the whole
  circle where it thinks the enemy is. Server key `aiCommanderMoves`
  (true); false: they walk, as before.
- Soldiers far from any player, moved by their commander, wade a ford a
  block deep instead of stopping at it.
- The commander's map of the land takes as hiding only leaves at the height
  of a standing look (underwood, low crowns), as the soldiers' own eyes
  do: a wood of high crowns over bare ground no longer hides a squad from
  the enemy, and its ways go round it or behind a hill instead. A wood with
  underwood hides a squad a few cells in.

## X1153

- An AI soldier that sees a foe fall now forgets it and tells its squad, so
  none of them waits for it, searches for it or throws a grenade where it
  fell. New server setting `aiDownTold` (true by default).
- In a trench, the grenade thrown round a turn now goes after the defender
  still there, and downs or drives them out much more often.

## X1151

- AI soldiers now go into a trench one wide as into a building: each straight
  stretch is a room and each turn a doorway. They stack up beside a turn, one
  steps into it and throws a grenade down the next stretch, and they clear the
  trench stretch after stretch instead of walking along its edge. New server
  setting `aiTrenches` (true by default).

## X1149

- AI soldiers that only heard someone no longer give up after one empty look
  from cover. At the end of a wall a lean round the corner put the eye a
  fifth of a block out, aimed at where the noise seemed to come from, which
  the ear puts blocks off; when that look shows nothing they now step out to
  look with the whole eye past the edge. And when they then go to see where
  the noise came from, a noise heard high over the floor (the ear errs up and
  down too) no longer makes them forget it and stand idle for the rest of the
  fight: they go to the floor under it.

## X1144

- AI soldiers now see under high tree crowns: only leaves at eye height
  (underwood, low crowns) block a look across a wood, so a wood with no
  underwood is seen into far.
- The terrain map now tells, for each coarse cell, how much of it has leaves
  in the way of a standing look (brushed), for the staff's map to use instead
  of crowns.

## X1140

- AI side commanders move their soldiers far from any player too. Soldiers
  asleep (no player within `aiRadius`) are put in squads of the commander's
  own and given tasks as the others, as far off as the commander knows of its
  enemies (256 blocks) rather than 160; the commander walks them along its
  ways at a walk's pace, on the ground, round deep water and steep steps, in
  loaded chunks only, no nearer an enemy group than 48 blocks, till a player
  comes near and wakes them, and they go on from there. Only with
  `aiCommanderTasks` on.

## X1134

- AI soldiers with one of their own in the line of fire step aside sooner:
  the ticks they hold fire for a friend (or for their own cover in front of
  the gun) now add up through the pauses of their bursts. Before, each pause
  put the count back to none, a burst shorter than a second never got there,
  and a soldier could stand behind its own for seconds without a shot. The
  count ends with a shot, with no target, or two seconds with no fire wanted.
  The unseen check sets its two dummies side by side across the player's way
  (spawned by chance one stood in the other's line now and then), and has a
  round of its own with one right behind the other.

## X1129

- AI side commanders give each squad a task. A squad at least half as strong
  again as an enemy group advances on it; two squads about as strong as it
  work together: one pins it from a lookout about 60 blocks off, higher and in
  sight of it, while the other goes round to its side, the one that would be
  less in the enemy's sight on its way pinning; a squad too weak for it holds
  a higher place nearby that sees it; a group none of the side has seen for a
  minute is scouted. A squad that lost more than half its soldiers, or most of
  whose soldiers ran out of rounds, falls back on the nearest squad of its
  side. With no enemy known, the squads scout round their side in turn. A
  soldier that fell behind its squad is sent after it; a squad is not sent
  again to a group it could not reach. A task is kept 20 seconds at least, its
  place while the group stays about where it was. New server setting
  `aiCommanderTasks` (true); false: each squad goes for the nearest group, as
  before.

## X1123

- AI soldiers use their hands: one points at a target as it calls it out,
  waves its own on as it moves, goes round or falls back, raises a hand when
  one of its own is down; it puts a hand to a door it opens; waiting beside a
  doorway to go in, it holds its gun up close. Shown only while its hands do
  nothing else (not aiming, firing, reloading or throwing). New server setting
  `aiGestures` (true by default).

## X1119

- AI side commanders keep their own map of the land round the side
  (heights, woods, water) and of what their enemies can see from anywhere
  about where they are thought to be, made again every five seconds. Squads
  sent to an area go by the commander's way rather than straight: behind
  hills and through woods where the open would put them in the enemy's
  sight, round deep water to a ford and round cliffs, at most 1.6 times the
  straight way. The map and the ways are worked out off the server thread.
  New server setting `aiCommanderStaff` (true); false: they walk there
  straight, as before.

## X1115

- AI medic, care under fire: while one of its squad sees the enemy, a medic
  fights as a rifleman and treats no one, itself neither; it treats the hurt
  once none of its squad sees the enemy. A soldier hurt below 60% of its
  health, with a medic of its squad with kits left, goes to cover it can fight
  from as soon as it sees the enemy and does not move on to better cover or
  shift when shot at. Server key aiMedicCover (on). On a 30-fight test run a
  medic running in the fight cost its side more than its kits gave back, with
  smoke thrown for the run or not; with this rule its side lived about as well
  as with no medic. The medic check's fights are longer (all with three times
  their health, both sides behind low walls, four against five) and split
  three ways: no medic, a medic without this, a medic with it.

## X1109

- AI soldiers in a fight now weigh height when picking cover: a spot above
  the enemy counts for more (twice for a squad's base of fire), a spot where
  their head shows against the sky costs. On a slope they look for cover
  farther up and down the side facing the enemy, but never down onto the
  enemy's level, in front of their own squad's fire.

## X1107

- AI side commanders keep a picture of the fight: every five seconds each
  side gets word of the players and enemy AI soldiers within 256 blocks of any
  of its soldiers, in groups, each known only roughly (a circle of 16 blocks
  when one of the side saw them in the last five seconds, a block wider every
  two seconds unseen, up to 32). The circle's middle no longer jumps to where
  they are: it moves half the way there at each report, so a group on the move
  is known a little behind. Orders go by this picture; the soldiers themselves
  still know only what they see and hear.

## X1104

- The jar's `META-INF/licenses/` names HBM's Nuclear Tech Mod (LGPL-3.0) as
  the source of the files made from it, with the LGPL's text.

## X1102

- AI soldiers in a fight look for cover they can shoot from: cover that only
  hides them no longer crowds it out, and when nothing near lets them fire
  they look ahead toward the enemy (a hillside in steps used to keep them
  behind the crest).

## X1100

- AI side commanders send the reserve where the side loses soldiers: for a
  minute after an enemy downs one of the team (the one that downed it; else
  whom its squad fought; else the group it was sent to), three squads may go
  to that group instead of two, and a squad that would stay where it is goes
  there. New server setting `aiCommanderHelp` (true).

## X1093

- AI side commanders: every five to seven seconds, for each team of AI
  soldiers, a commander (no mob) finds the groups of their enemies, AI
  soldiers of a team they fight and players not in creative, and sends each of
  the team's squads that knows of no one to the nearest group within 160
  blocks (and within twice aiRadius), two squads to a group at most, those
  already fighting one counted; the rest stay where they are. It knows only
  roughly where they are: an area of radius 16 blocks when one of the side saw
  them a moment ago, wider the longer none has, up to 32, its middle off by up
  to half the radius. The squad walks there and looks through the area with
  its own eyes; what it sees it fights as before. After a minute in the area
  with no one found, or when its way there cannot be walked, it gives that
  group up for two minutes and goes for another. Lone soldiers and soldiers of
  no team get no orders; mobs farther than aiRadius from every player are not
  sent for. New server setting `aiCommander` (true).

- AI medics: a soldier with the new role medic carries six kits. When one of
  its squad, or a player of its team, falls under 60% of their health, it runs
  to them, while it is not pinned down, no enemy is within 12 blocks of it and
  the hurt soldier is not out in an enemy's sight, kneels by them three
  seconds and a kit gives half their health back; it does not fire meanwhile.
  A player hit by a mob in the last five seconds it leaves be. One medic to
  one hurt; hurt itself, it treats itself; after a fight it goes round the
  hurt. No one else heals. `/armsai spawn` with a number and no role makes
  each mob, by chance, a supplier (aiSupplyShare) or else a medic (new setting
  `aiMedicShare`, 0.12; both shares of all spawned); `role medic` makes one by
  word. New server settings `aiMedic` (true) and `aiMedicKits` (6).

- AI grenadiers: a soldier whose gun fires 40 mm grenades (NTM's Congo Lake
  and MK108; the GL-54 with a magazine of them in) is its squad's grenadier.
  Before, it aimed its launcher as a rifle, straight at what it saw, and its
  shells fell short. Now it lobs them: the barrel raised as far as the shell
  drops on its way, worked out over the blocks, so a shell comes down on one
  sitting behind low cover, on the place one went out of sight a moment ago
  (two shells there at most) and on one in the open. Its own grenade's rule is
  the hand grenades': no burst within 17 blocks of it or one of its own, and
  its launcher never fires straight; nearer, and between lobs, it holds its
  fire and fights on from cover as a rifleman would. Its hand misjudges the
  place by about 4% of the distance; the gun's spread and damage are NTM's. It
  goes neither round the side nor after a target (near it, its shells cannot
  go). `/armsai spawn` and `/armsai kit` take `role grenadier`; new server
  setting `aiGrenadier` (true by default).

- AI marksmen: a soldier with a scoped gun that is no machine gun is its
  squad's marksman. With its target 24 blocks off or farther it takes a perch
  behind its squad (15 to 40 blocks, mostly), 40 to 90 off the target, high
  over it and with the target in sight, fires single shots a second apart, and
  after two or three, as soon as it is shot at, or after five seconds with no
  shot, moves to another. On its perch it covers the squad as a machine gunner
  does. It never goes round the side, and leaves looking for a lost target to
  its squad's riflemen while one of them knows of it; nearer, out of rounds,
  or with no perch to be had, it fights as a rifleman. Its gun, aim and damage
  are as anyone's. `/armsai spawn` and `/armsai kit` take `role marksman`; new
  server setting `aiMarksman` (true by default).

## X1086

- AI soldiers see through leaves by how thick they are: through a block or
  two of leaves they notice you a little later, through about eight barely,
  through more not at all. Grass hides little.
- Lying or crouching you are noticed later, running sooner.
- Bullets still go through leaves, so a soldier that sees you through a bush
  can hit you, and a soldier behind a thin bush no longer counts itself
  hidden.

## X1082

- AI soldiers cross water over a bridge or through a ford when there is one,
  and swim only when the way round is about eight times longer; they no
  longer walk along the bed with their heads under water. Under fire they do
  not go into water too deep to stand in; swimming they neither fire nor
  throw, take no cover there and make for the bank.
- AI soldiers never walk into lava or NTM's acids, mud, toxic and
  radioactive liquids or corium.
- AI soldiers move through water at a walking pace instead of crawling
  through a ford.

## X1078

- AI suppliers: when one falls, its stock stays where it fell for two
  minutes, and a soldier of its side within 24 blocks, one of its squad
  first, runs over when no enemy is in sight, picks it up and is a supplier
  from then on (a supplier adds it to its own). Two suppliers no longer run
  to the same soldier.
- A squad of AI soldiers in a fight with no spare magazine left among them
  and no supplier with any to hand out loses heart, holds back and falls
  back, firing what is in their guns, as a squad kept under fire does. A
  supplier coming, or a fallen one's stock picked up, and they take heart
  again. New server setting `aiSupplyOut` (true by default).
- `/armsai spawn` with a number and no role named now makes each mob a
  supplier by chance, with the share of the new server setting
  `aiSupplyShare` (0.17), from two mobs up: a squad may get none, one or
  several. Before, one of each six was, from four up.

## X1076

- The Mare's Leg kicks as it was tuned to: its recoil preset `levershot`
  (the shotgun's rise and roll, a longer and slower run back, a slow sway to
  the side) was missing from the mod's file, so the gun had the mild default
  kick instead.
- DNS's pool is 45 and FAU's is 40 by default (`balance.immune.dns.pool`,
  `balance.immune.fau.pool`; they were 40 and 45). These are the pools the
  balance's scheme already counted the guns against (`balance.final.pools`),
  so the sets now hold as long as the tables say. A server whose
  `ntm-gunfeel-server.properties` has its own values of these keys keeps them.
- Cleanup, the second part: more commands and switches that nothing used are
  gone, with the dead code behind them.
  - `/gunfeel get <key>`. `/gunfeel set <key>` with no value shows the same
    and more: the value, where it comes from and the defaults.
  - `/gunfeel meshdump`, a debugging aid that wrote the triangles read around
    the block looked at into `config/ntm-gunfeel-meshdump.txt`.
  - The server keys `balance.final.head.guns` and `balance.final.head.gap`
    (a kill with one click on the head for the guns listed). The list was
    empty by default, so no gun did it; the keys are not read any more. With
    them go the balance's two older sets of numbers kept in the code for
    comparison.
  - The "Arm movements (old)" button of the gun editor and its screen. The
    arms are set in "Gun arms" (the arms editor, O): the part a hand holds,
    the point of the hand that touches, the adjustments and the moment the
    magazine is let go are all there. The keys it wrote are read as before.
  - For developers: the JVM property `ntmgunfeel.testLog`, the Gradle
    switches `-ParmEditorSelfTest` and `-PflywheelOff` (`-PmobCpuGeometry`
    turns the same backend off), and the first, pixel-by-pixel drawing in the
    glass stand's timing.
- ⚠ Breaks compatibility: `/gunfeel get` and `/gunfeel meshdump` are removed;
  a script, a command block or a datapack function that calls one of them no
  longer works. A server that listed guns in `balance.final.head.guns` loses
  their kill with one click on the head: the line in
  `config/ntm-gunfeel-server.properties` does nothing now.

## X1066

- Cleanup: commands and switches that nothing used any more are gone, with
  the dead code behind them. Nothing in the game changes: the balance, the
  AI soldiers and the picture are as they were.
  - `/gl54mag <kinds>` (operators). A magazine is loaded in its own window
    (right click) or taken as a ready layout from the ammo press; a loaded
    one can still be given with the game's own
    `/give @s ntmgunfeel:gl54_mag[ntmgunfeel:gl54_mag=["he","he","airburst"]]`.
  - `/gunfeel grip show|reset|right|left|rightAt|leftAt`. The hands are set
    in the arms editor (O); the `<gun>.right`, `.left`, `.rightAt` and
    `.leftAt` keys in `ntm-gunfeel-guns.properties` are read as before.
  - `/gunfeel sounddebug`, a debugging aid. `/gunfeel testlog` still writes
    the shots' effects and ricochets.
  - For developers: the JVM properties `ntmgunfeel.benchWarm` and
    `ntmgunfeel.benchSeconds` and the Gradle switch `-PcheckGlyphidCreases`.
  - The built-in gun settings no longer carry lines for ten gun names that
    NTM has no items for (the names it shows for a G3, an AM180, an Uzi and
    others with parts fitted); they never applied to anything.
- ⚠ Breaks compatibility: `/gl54mag`, `/gunfeel grip` and
  `/gunfeel sounddebug` are removed; a script, a command block or a datapack
  function that calls one of them no longer works.

## X1064

- AI soldiers take a changed land better. When blocks change on a soldier's
  way (an explosion, digging, building), it no longer looks for a whole new
  way each time: it waits the tick or two the AI's map needs, checks that the
  way it walks is still there and walks on, and looks for another only when it
  is not. It finds this out the tick the blocks change, not up to half a
  second later. A soldier in a hole with no way out (the ragged bottom of a
  crater) gives a place it cannot get to up at once, and one cut off from its
  goal no longer jumps down into a trench or a pit it could not climb out of
  just to be nearer.

## X1061

- A squad of AI soldiers has a supplier. It carries magazines, grenades and
  smoke grenades besides its own, and when one of its squad is down to less
  than a spare magazine, or has no grenade left, it runs over and hands a
  portion on. It does not go while it is pinned down itself or an enemy it
  sees is near, nor to one standing out of cover in an enemy's sight, and
  its stock runs out. `/armsai spawn` with a number from four up and no role
  named makes one of each six a supplier at random; `role supplier` makes
  one by word. Until now a soldier's two grenades and four magazines were
  all it ever had. New server settings `aiSupply` (true by default),
  `aiSupplyMagazines` (12), `aiSupplyGrenades` (6), `aiSupplySmokes` (3).

## X1057

- An AI soldier's role can be given by word. `role base` or `role rifle`
  after the gun in `/armsai spawn` and in `/armsai kit` makes it its squad's
  base of fire or a rifleman whatever gun it holds; `role auto` goes by the
  gun again. The role stays with the mob over a reload of the world.
  `/armsai info` counts the AI mobs by role, and `/armsai debug` shows a
  mob's role over it. This is the ground for the roles to come (a supplier,
  a marksman, a grenadier, a medic).

## X1052

- Groundwork for AI soldiers on different terrain; how they fight is not
  changed yet. The mob AI now reads the lie of the land round its mobs, out to
  some 150 blocks: the height of the ground, water and its depth, the crowns of
  trees, hills and hollows, and how far one sees from a place in each
  direction. It is read off the game's own height maps, so nothing is marked by
  hand, and it follows digging, building and explosions by itself: an
  explosion's blocks are taken in once, when it is over, and digging under the
  ground costs nothing. `/armsai debug terrain [radius]` shows it (squares from
  red, where one sees nowhere, to green, where one sees far; heights, hollows,
  water and woods marked); `/armsai info` has its numbers.

## X1050

- A fault in the AI's reading of a building no longer stops the server. If
  reading a building's rooms, going into a room or searching a building
  throws, the soldier goes on as with no building there, and one line with
  the place goes to `logs/ntm-gunfeel-debug.log` (at most one in ten
  seconds). The reading is now also tested on tens of thousands of buildings
  made at random.

## X1046

- Fixed a second server crash of the same kind: reading a building whose
  roof's open edge has a step in it could make an empty row of cells and
  stop the server with an ArrayIndexOutOfBoundsException in AiRooms (seen
  searching a building, AiClearing).

## X1044

- Fixed a server crash in X1038: an AI soldier that lost a target under a
  roof with an open side one or two blocks wide (a shed, a porch, a tree's
  crown) stopped the server with an ArrayIndexOutOfBoundsException in
  AiEntry.

## X1042

- AI soldiers walking back crouched step back. They face where they aim and
  walk back from it, as at a doorway, but crouched their legs played the walk
  bent low ahead whichever way they went, so a soldier backing off low slid
  backwards on legs that walked forward. Crouched, the walk is now played
  backwards going back; standing up the legs already stepped back.

## X1040

- Layer armour (NTM's steel, titanium, CMB and the rest, vanilla's iron and
  diamond) on the FBI agent and the test dummy no longer shows bits of a
  sleeve hanging off the forearm when the elbow bends. The sleeve ends above
  the elbow, but a strip of it went on bending with the forearm; most of the
  time the bots hold their guns with their elbows bent, so the strip was
  nearly always there. A legging that goes on over the knee still closes the
  bend.

## X1038

- AI soldiers throw a grenade into a room before they go in. Stacked up
  beside the doorway, one of them steps out before it, opens the door if
  there is one, throws a grenade a few blocks in and steps back behind the
  wall; the rest move a block further from the doorway, and all go in once
  it has burst. The grenade is NTM's frag with glue (it stays where it first
  hits) and a three seconds' fuze. It is thrown only where the burst is
  inside the room and none of their own is in its reach unless a wall is
  between; with one of their own already in the room they go in without it.
  New server settings `aiEntryGrenade` (true by default) and
  `aiEntryGrenadeFilling` (`he` by default, or `powder`: a weaker, smaller
  burst).
- Up to four AI soldiers stack up at one doorway, two on each side, and go
  in together; the rest of their side that go after the same target wait
  where they are with their guns on the doorway until those are in. One
  entry is made for a side and a doorway, however many targets were lost in
  the room.

## X1036

- AI soldiers search a building room after room. The ones that go after a
  target lost in a building used to search round the place it was lost,
  each on its own, and seldom got past the next room. Now they share one
  list of the building's rooms: a room is checked once every place in it has
  been looked at, and no one goes back into it; the two that go after it
  take a room together, then the next one. With every room checked they
  search outside as before. New server setting `aiClearing` (true by
  default).
- Searching a building, AI soldiers go into each next room as into the first
  one: the two stand beside the doorway on the near side, out of the line
  through it, then go in together, each to its own side (with `aiEntry`
  on). They used to walk in through the doorway one after the other.

## X1031

- `/armsai debug rooms [radius]` shows the buildings round you as the AI
  reads them: each room's floor in its own colour with its number, kind
  (room or corridor) and size; ways (doorways, holes, a corridor's mouths)
  in orange, red with a door, bright blue over a sill (a window they climb
  through), with the cells beside each where a squad stacks up; windows that
  are only seen and shot through as panes in the wall; stairs; grey crosses
  where a roof covers no building (a cave, a tree). `/armsai debug walls`
  adds the blocks of the rooms' shells by their kind, `/armsai debug dump`
  writes all of it in numbers to the chat and the debug log. Off by default.
- AI soldiers read doorways two and three blocks wide as ways between rooms:
  a frame in a wall's line with the place wider on both sides, double doors
  among them. Before, only an opening one block wide parted two rooms, and a
  house with wide doorways was one room to them. A passage two wide is a
  corridor with a way at each mouth.

## X1025

- AI soldiers go into a room together. The ones that go after a target lost
  in a building no longer walk in through the doorway one after another:
  they come up beside it, behind the wall and out of the line through it,
  wait a moment for the second, and go in at once, each to its own side.
  From there they search as before. A doorway one or two blocks wide counts;
  a wider opening is entered as before. New server setting `aiEntry` (true
  by default).
- AI soldiers tell a cave from a building. A place under a roof is read by
  its shell: mostly ground as the world made it, it is no building, and the
  squad does not stack up at a cave's narrows; blocks someone put there make
  it one. A bunker broken into a cave ends at the breach. A cellar dug out of
  the rock counts when something is kept in it (a chest, a bed, a machine),
  up to its door. New server settings `aiRoomsShell` (true by default) and
  the block lists `aiRoomsNatural`, `aiRoomsDwelling`, `aiRoomsWild` (ids,
  `#tags`, `~patterns`).

## X1021

- An NTM suit drawn by its own model (HEV, T-51, AJR and the rest) bends with
  an FBI agent's or a test dummy's knees and elbows: what is below the knee or
  the elbow, the boots too, goes with the shin or the forearm instead of
  sticking out straight from the thigh or the upper arm, and a band across the
  joint closes the bend, so the body does not show through it. The shots on the
  suit follow its parts as drawn. Players are not changed.

## X1017

- The 12 gauge electroshock shell stuns: 80 % slower at full instead of 40 %,
  and a player's view narrows by a fifth, not as far as the game would narrow
  it for such a slowing.

## X1014

- An NTM suit drawn by its own model (HEV, T-51, AJR and the rest) sits on
  the body of an FBI agent and a test dummy: its legs and boots were drawn
  6 pixels up, the boots on the knees. The shots on the suit follow it as
  drawn.
- Armour drawn as a layer (steel, SECURITY, vanilla's) on an FBI agent or a
  test dummy no longer shows stray squares at the knees and the elbows: the
  boots' soles at knee height, the sleeves' cuffs below the elbow.

## X1012

- The 12 gauge electroshock shell slows whoever it shocks: a player, an AI
  soldier (on its path too) or any mob walks 40 % slower, and a player's view
  narrows with it as with Slowness. The shock now wears off: after its
  `shockSeconds` at full (2) the glitch of the HUD, the shaking and drifting
  view, the wide spread and the slowing fade out smoothly over 3 more seconds,
  instead of stopping after half a second. The immunity (`shockImmunity`)
  starts once it has faded out.

## X1003

- The 12 gauge electroshock shell has a new icon, drawn as NTM's own shells
  are: a blue shell lying aslant with its grey case.

## X1001

- A shot on armour drawn as a layer (SECURITY, CMB, Schrabidium, vanilla's)
  counts for the part under the piece on every mob and player, as it did on
  the bots: the chestplate's collar a pixel over the neck is the body, not
  the head; the leggings' waist is the body, not a leg. The head and limb
  zones no longer grow under the armour (a skull or a block on the head still
  grows the head). Before, about 6 % of the shots on a husk in such armour
  landed in the wrong part (`modelHitboxesSuits`; false: as before). The
  armour protects as it did: only the part a shot counts for changed.

## X999

- ⚠ Breaks compatibility: the balance is one server switch, `balance = arms`
  (the mod's, the default) or `balance = ntm` (NTM's own damage, armour,
  spread, range, blasts, the sets' abilities and recipes: no rule of the
  balance touches them; the mod's rules that are not the balance, such as the
  damage cap, the living spread and the hit zones, keep their own keys). Every
  number of the balance is fixed in the mod. The old keys (`balance*`,
  `abilities.*`, `powerArmorSpread*`, `powerArmorRecoil*`, `spreadAimKnee` and
  the rest of the shotguns' choke) are not read any more, nor
  `config/ntm-gunfeel-balance-guns.tsv`: a server's file that still has them
  writes one line in the log and goes on. With `balance = arms` the game is as
  X993.

## X993

- The server counts the part a shot hits as the shooter's client draws it,
  for the shots it decides itself (bots, mobs, a shot whose client report did
  not come). Under a suit drawn by its own model (Bismuth, Diesel and the
  rest), a shot on the bare body by the neck or the shoulders counted as the
  head or a limb: the head and arm zones grew as if vanilla armour were worn
  there (with `modelHitboxesSuits` on). And a shot grazing a face of the model,
  such as the top of an HEV or AJR helmet half a pixel over the head, could go
  in on one side and past on the other: the client now tests its own shots on
  the same numbers it sends the server.

## X989

- AI soldiers crouch on bent legs. Standing still, a crouching soldier is
  down on its right knee with the left foot ahead; moving, it walks bent low
  with its knees bending. Before, a crouching soldier stood and walked on
  straight legs set back, as a sneaking player does. Its head, shoulders and
  hitbox are where they were: the eye it sees and shoots from did not move.
- In a fight a soldier standing still stands with its left foot ahead and
  its right foot back, not with its feet together.
- A soldier in the air, jumping up a block or falling a block or more, draws
  its knees up; before, its legs went on walking. Stepping down a slab or a
  stair is not a jump.
- A hit makes a soldier flinch one of four ways in turn (was two): its head
  thrown back, its chest, doubled up, thrown back.
- Two new things a soldier can be drawn doing, for going into buildings:
  waiting beside a doorway with its gun close at the chest, muzzle up, and
  reaching for a door with its free hand. The AI does not use them yet.
- More clips of the free animation packs are in use (Quaternius' Universal
  Animation Library and SWAT, KayKit's Character Animations, all CC0):
  `third-party/bot-animations.txt`.

## X981

- A shot on an NTM suit's own model counts for the part its piece covers,
  on bots, mobs and players: the chest's collar and breastplate are the body,
  the shoulder pads, sleeves, legs and boots a limb. Up to half the shots on
  a T-51, HEV, AJR, NCR, BJ, FAU, Trenchmaster or another such suit landed in
  the wrong part, the shoulder pads in the head (`modelHitboxesSuits`; false:
  as before).

## X977

- The Shredder's damage falls off with range as the laser guns' does: full
  to 64 blocks, then down to half at 160 (`balance.final.range.lineOf`). It
  fires beams of plasma, and the drops the beam leaves where it strikes do
  its damage; they took the shotgun's line (0.4 at 64 blocks), the slug's or
  the explosive shell's. Its damage up close is as it was.

## X973

- AI soldiers open doors: a shut wooden door, fence gate or NTM door of the
  plain kind (metal, office, bunker, red) on a bot's way no longer stops it.
  Its path goes through, it opens the door as it comes up and leaves it
  open. Before, a shut door was a wall to it: shut the door behind you and
  the squad stayed outside. Iron doors, trapdoors and NTM's sliding, blast
  and vault doors still keep them out. New server setting `aiDoors` (true by
  default).

## X967

- Fable's third review of the balance. A shotgun aimed throws its shot
  tighter: NTM's spread past 0.015 counts 0.3 times (`spreadAimKnee`,
  `spreadAimOver`; buckshot 0.035 -> 0.021, flechettes 0.025 -> 0.018, magnum
  and slugs as they were). The SPAS-12 has no aim in NTM and gets the same
  from the hip (`spreadHipKnee`, `spreadHipOver`). Akimbo guns have no aim and
  no choke.
- Shot keeps damage farther, down to 0.4 at 64 blocks (was 48); a slug keeps
  full damage to 32 blocks and falls to 0.3 at 128; an explosive shell's
  direct hit has its own line, full to 24 blocks and 0.25 at 80
  (`balance.final.range`, `shell`).
- The guns of two hands are counted from the hip in the shares of hits: the
  twin miniguns 0.56, the twin Star F 0.80 (they were 0.87 and 1.00).

## X956

- The STG-77 no longer shakes while it is raised to the scope. Its model
  zooms in as it comes up, and that zoom was worked out with the previous
  frame's timing: across each game tick it jumped a tick ahead, then back.
  At a steady high frame rate this was hardly seen; when the frame rate
  varied (a fight, smoke, many particles) the model jerked back and forth.

## X953

- A bot or another mob in armour of the balance's table takes a gun's hit as
  a player in the same set does. Its own vanilla armour (an FBI agent's 20
  and `balance.fbiArmor`) took the hit a second time: an FBI agent in
  Security lived through two dozen STG-77 rounds, the head's among them,
  where its table kills it with 9 in the head (`balance.final.mobArmor`;
  `own`: as before). A bare mob still takes NTM's damage.
- A shot on a helmet is a shot in the head for every helmet: an NTM suit's
  own helmet (T-51, HEV, AJR, NCR and the rest) stands further off the head,
  and its edge counted as the body. F3+B shows a bot's helmet green, as the
  head (`modelHitboxesHelmet`; false: as before).

## X951

- AI soldiers can be given armour and rounds by command. `/armsai spawn
  fbi|dummy [count] [gun]` takes, after the gun and in any order, `armor
  <set>` (a full set by the balance table's name or NTM's: `steel`, `t51`,
  `hev`, `sec`, `bj`, `dns` and the rest; `none` for no armour), `armor
  <slot>=<item> …` for single pieces (`head`, `chest`, `legs`, `feet`; an
  item's id, a set's name or `none`) and `ammo <round>` (one of the rounds the
  gun takes, such as `r556_ap`); `team <name>` goes there too. The bot loads
  that round and reloads with it; before, a bot always had its gun's first
  round and no armour but what `/item` put on it. Powered pieces come charged.
  The words complete as they are typed, the rounds by the gun named.
- `/armsai kit <targets> [armor …] [ammo …]` changes the armour and the round
  of bots that already stand. A set there is not, or a round the gun does not
  take, is refused with the names that would do.

## X949

- AI soldiers change low cover as they do high cover: after two or three
  bursts over one low wall a bot now and then moves to other cover, after
  four always. Before, a bot behind low cover left it only when hit.

## X942

- Fable's second review of the balance (`balance.final`, each rule its own
  key, its old behaviour a value of it). The share of hits of every pair is
  now one measure from the stand (`balance.final.hits`): the shooter aimed and
  standing, the target at the role's working distance, an automatic in a held
  burst; one share for a gun and its ammo's spread. The miniguns hit 0.87 of
  a held burst at 12 blocks, all of it at 4 and a little over half at 20.
- Shotguns kill their equal in two clicks (`balance.final.roles` shotgun 0.35,
  fading to nothing two tiers up, `balance.final.roles.fade`); the Shredder
  counts as a shotgun (`balance.final.roleOf`). Shot loses damage past 16
  blocks, slugs past 24, beams only past 64 (`balance.final.range`); an
  explosive shell's direct hit takes its role's line
  (`balance.final.range.shells`).
- Beams no longer take longer than bullets (`balance.final.energy` 1.0); no
  set is weaker against beams (the -1 of steel and the like is gone);
  Trenchmaster is tier 6, its blocked third of hits counted on top. The
  magazine's rule never cuts a fight below 0.65 of its time; a tier of few
  pairs takes no raw-DPS character (`balance.final.character.few`); an empty
  slot of a mixed set counts as nothing.
- The Tesla Cannon's IR beam does a click of its pair on anyone the click's
  arc did not strike (`balance.final.tesla.ir`).
- The acid's corrosion takes the set's tier down (`balance.final.acid`): HEV
  at full corrosion as T-51, BJ two thirds of a tier, FAU and up untouched,
  never below bare.
  The mod's gas on FAU, DNS or euphemium drains the pool HP for HP, like a
  shot (`balance.final.pools.gas`). The GL-54's range finder does not measure
  through thick smoke (`gl54.rangeSmoke`).

## X925

- AI soldiers are suppressed as players are: each bot has the players' own
  scale (0 to 100), raised by a foe's bullets passing its eyes, by those
  stopping near it (in its cover too) and by blasts near, with the server's
  suppression forces and ranges. From 50 up a bot is pinned down: it keeps
  behind its cover, fires blind over a low one, lies down in the open; kept
  under fire it loses confidence and its squad holds back or falls back.
  Pinned behind one low cover for 5 seconds, it leaves for other cover.
  Before, only three shots within 2 blocks in a second pinned a bot, for 3
  seconds whatever came after. New server setting `aiSuppression` (true by
  default; false: as before).
- Roles in a squad of AI soldiers, by the gun: a bot with a machine gun (a
  belt, or an automatic with 40 rounds or more) among riflemen is the squad's
  base of fire. It no longer goes round the side or after a lost target; while
  another of its squad is on the move it fires long bursts at your cover with
  short gaps, so your suppression scale stays up until the flanker is there.
  New server settings `aiRoles` (true by default) and `aiBaseMagazine` (40).

## X922

- Fable's review of the balance (`balance.final`, each rule its own key, its
  old behaviour a value of it). The ladder below the equal fight now goes by
  equal hours: a group a tier or more below with as many hours in all as the
  player above fights them even (a tier: about 2 players, two: 3, three: 5);
  above, x0.77 a tier down to 1.25 s at +4 (`balance.final.ttk`). Pistols are
  timed as rifles (1.0, was 1.2), a shotgun's slug or explosive shell too (role
  `slug`, `balance.final.slug.pellets`). The pools swap: DNS 45, FAU 40
  (`balance.final.pools`). The usual fight of equals: 3.0 s (was 3.5).
- The magazine's rule (`balance.final.mag`): a kill that fell on the last
  rounds of a magazine or the first after a reload comes a little earlier, so
  one miss does not double the fight. G3 on HEV: 26 rounds of 30.
- Blasts on the same ladder (`balance.final.blast*`): a launcher's or a hand
  grenade's blast on a set takes a share of the health and pool by the tier
  gap (direct hit x1.5, 3 blocks x0.75); a launcher lifts its round at most
  two tiers. A tier 1 HE grenade no longer kills BJ in 5 hits but in 35; the
  GL-54's fragment grenades count by their cone; a mob's grenade keeps NTM's
  numbers. `false`: formula C, as X912.
- Damage by range (`balance.final.range`): SMGs and pistols stronger close up
  and weaker past 24 blocks, rifles and machine guns full to 64, sniper rifles
  to 160, each down to a floor; blasts and the Tesla Cannon's arc unchanged.
- The fight log (`balance.final.log`): a line for every kill of a player by a
  player in `logs/ntmgunfeel-fights.log` (gun, ammo, sets, distance, time from
  the first hit, shots, hits, head hits, reloads), at most 4 MB.

## X914

- The GL-54's recipe moves up to technetium's tier: a rangefinder, a military
  grade circuit board and a vacuum tube on top; a heavy barrel and a light
  receiver of resistant alloy (technetium or cadmium alloy, 10 ingots in all)
  and a technetium steel gun mechanism in the middle; a plastic grip and a
  polymer stock at the bottom. With `gunMechanismRecipes = false` the
  mechanism is NTM's weapon steel one, as in NTM's recipes of the tier.

## X912

- New gun balance, one formula for every gun (server key `balance.final`,
  on; `false`: X908 as it was). A bullet or a beam no longer goes through
  NTM's damage, the armour's threshold and resistance and the old armour
  formula: a click whose projectiles all hit does 20/N HP, N worked out so
  that the gun kills the set in the time its tier difference gives
  (`balance.final.ttk`), shaded by the gun's role and raw damage and counting
  its spread, pause and reloads. The head (×1.75), limbs, the damage cap and
  the DNS, FAU and euphemium pools come after, as before; a pool counts in
  the time only on a player whose set has one (`balance.immune*.mode = pool`).
- A fight of equals now takes about 3.5 s on average (body, at the gun's
  range), with each kind of gun its own: SMGs from the hip about 5.8 s,
  machine guns 4.0, pistols 3.5, rifles 3.2, shotguns close up and sniper
  rifles 2.5 (`balance.final.roles`). All hits on the head at point blank
  take about half that (1.65 s on average). No gun kills with one shot on the
  head any more, sniper rifles included (`balance.final.head.guns`, empty).
- Armour a tier above the gun takes twice as long (7 s), two tiers 18 s.
  Security and the steam suit count as tier 2.5,
  DNS 9 (never killed quicker than FAU). A mixed or incomplete set counts by
  its pieces (helmet 3, chestplate 8, leggings 6, boots 3; no pool).
- Tau and the Old Classic go by the same formula (Tau at tier 8); the
  explosive shotgun shells' hit on the creature they strike counts a tier up,
  their blast on anyone else as before. Blasts, grenades, rockets, shields,
  Med-X, melee and fire are unchanged; mobs' and turrets' shots of no gun take
  NTM's own damage.

## X908

- Tau no longer goes through tier 6 and 7 armour as if it were not there. Its
  click did more than the damage cap lets through in a window, so it killed
  any set below DNS in 0.8 s (tier 7 in 1.2 s), the same as no armour. Against
  sets below tier 8 its hit now counts as ×1.15 (tier 7: ×1.15 +18 threshold
  negation) instead of ×2 +30: BJ and the other tier 6 sets 2.0–3.0 s, CMB,
  RPA and Schrabidium 3.0 s, HEV 1.0 s. DNS (5.6 s), FAU (4.8 s), euphemium
  (18.2 s) and no armour (0.8 s) are as before. The gun table's new
  `under=T:mult:neg:pen` does it; new server key `balanceGunUnder` (`true`;
  `false`: as before).
## X906

- The 12 Gauge Electroshock Shell's recipe now sits with NTM's last rounds in a
  weapon steel casing, the 10 gauge shells and the 12 gauge magnum, phosphorus
  and explosive shells (tier 4): NTM's ammo press makes six from a capacitor
  (niobium), a copper coil, smokeless powder and an advanced buckshot casing.
  The old recipe asked for NTM's Old Capacitor block, which nothing makes. The
  shell's tier in the gun table follows the recipe: 4 (9 with the tier 9 shotgun).

## X904

- The Lever Action Rifle and Lincoln's Repeater now take DNS, FAU and
  euphemium like other guns of their tier: their reload from empty and a shot
  (10.5 s) ran past the 10 s a hit holds the window open, so every reload shut
  the window, gave the full pool back and cost a minute of invulnerability.
  A gun whose shot and reload take longer than `balance.immune.hold` now holds
  the window, and the pool's refill pause, that long and a second more after
  its hit. AP on DNS: 1050 s → 200 (Lever Action) and 1120 s → 215 (Lincoln),
  the other rounds 270–500 s, where they did not kill in two hours before;
  euphemium 650–1460 s, never before. Every other gun is as it was. New server
  key `balance.immune.reloadHold` (`true`; `false`: as before).
- Heavy Revolver's AP round is no longer slower than the cheaper revolvers'
  against armour of tier 6 and up (BJ 9.3 s → 7.2, CMB 15.8 → 10, DNS 140 →
  101, euphemium 432 → 308); against no armour and armour of tier 4 as before.
- Aberrator holds 9 rounds (5 before) and Eyes of the Tempest 8 a gun (5), so
  the tier 9 secret guns take DNS and FAU in 3.9 s (5.8) and euphemium in
  13 s (17.4), not slower than the tier 8 guns. Their click was already at the
  damage cap, so a bigger multiplier could not do it; against no armour they
  take 1.3 s, as before.
- Tesla Cannon's and Lasrifle's tier in the gun table follows their recipes
  (tier 7 with `balanceRecipes`, for every round, not only the overcharged
  capacitor): Tesla's plain and IR capacitors no longer get the half floor of
  tier 5 guns against DNS and FAU (DNS 91 s → 61 and 62 → 41). Lacunae is
  tier 9 in the table, as its pedestal recipe; nothing changes in play.

## X900

- New ammo: the 12 Gauge Electroshock Shell, for every NTM 12 gauge shotgun but
  the Shredder (in the ammo wheel and the HUD like the rest). NTM's ammo press
  makes six from a copper capacitor, four fine copper wires and an advanced
  buckshot casing. One round of about 2 damage. A hit shocks for 2 seconds:
  the whole HUD, other mods' too, glitches hard and shakes (not the chat or the
  menus), the view shakes a little and drifts on its own, and the shots of
  whoever was hit spread wide (the server decides, for players and AI soldiers
  alike). After a shock, 3 seconds of immunity. The shot is heard as a zap, and
  the shooter sees a spark at the crosshair. Server keys `shock`,
  `shockSeconds`, `shockImmunity`, `shockSpread`, `shockGlitch`,
  `shockGlitchMin`, `shockCamera`, `shockShake`; client key `shockGlitch`.

## X896

- One player in HEV now beats three in steel armour: guns of tier 2 and below
  had the same per-click floor against HEV as against steel, so three cheap guns
  at once outran the damage cap. Against armour of tier 4 and up those guns'
  floor is halved (HEV wins 97 % of the pairs of tier 1–2 guns, 66 % before;
  median health left 10.7, was 3). Guns of tier 5 and below against DNS and FAU
  likewise: three tier 4 guns take DNS in 21 s at the quickest (11 before).
  New server key `balanceArmorTierFloor` (`2:4:0.5 5:8:0.5`; `off`: as before).
- The cheap round no longer beats the dear one on armour of tier 4 and up:
  AMAT's SP and JHP (BJ 5 s → 7.5 and 6.2) while its AP is quicker (HEV
  2.5 s → 1.2), SPAS-12's and the Auto Shotgun's black powder slugs, the Uzi
  akimbo's FMJ, JHP and SP (HEV 1.5 s → 2.9); the explosive shells of both
  shotguns take HEV in 2 s (3). Against no armour and armour of tier 3 and below
  they are as they were; AMAT's one-shot head stays.
- The .357 AP round of Light Revolver and Atlas and the Maresleg akimbo's
  phosphorus shells no longer take HEV in a second (2.2, 2.8 and 2 s).
- Little Macintosh's AP round came down to its tier's median on heavy armour
  (BJ 3.5 s → 7.2, RPA 7.2 → 9.3); HEV as before.
- Swapping DNS for FAU no longer hands out a fresh pool: the pool and its
  window carry over to the new suit. New server key `balance.immune.shared`
  (`true`; `false`: a pool per suit, as before).
- Super stimpaks no longer stack: a second one while the first heals keeps the
  bigger heal, not the sum. New server key `balance.healStack`
  (`false`; `true`: as before).
- The T-51 chestplate, leggings and boots take a basic circuit, as the helmet
  does (the chestplate one titanium armour plate less, for room), so three T-51 parts with a steel helmet are no longer tier 1 work for
  85–95 % of the full suit's protection (with `balanceRecipes`).
- The balance stand covers the GL-54's fragment grenades, Quadro's rockets and
  the Charge Thrower's mortars, and fights of one against three.

## X891

- A player hit by an NTM gun's bullet, pellet or beam is no longer thrown back
  or stopped short, and their view no longer tilts with the hit, so a hit does
  not throw off the aim. The damage, the hurt sound and the red of the hit
  stay; blasts, melee hits, mobs, arrows and falls push and tilt as before.
  Server keys `gunHitKnockback` and `gunHitTilt` (both `false`) give them back.

## X885

- The 20 mm grenades' coloured nose is shaded anew: even bands along the round, in the same six shades.

## X884

- Atlas beats the Break-Action Revolver on the .357 AP round: it took tier 6 and
  up armour in half again the time of the tier 2 gun (CMB 20 s against 14, DNS
  116 against 74). Atlas's AP now matches it on bismuth and beats it elsewhere
  (CMB 12 s, DNS 62), and the Break-Action Revolver's AP round loses a little
  on armour of tier 6 and up (DNS 74 → 85 s); against tier 4 and below it is as
  it was.
- The pedestal guns are no weaker than the median plain gun of their tier: Little
  Macintosh's AP round (bismuth 14 s → 3.5, DNS 125 → 42), Broken's explosive
  shells (CMB 11 s → 5, DNS 65 → 46), Day And Night's AP round (DNS 80 s → 63,
  never ahead of Atlas) and Hangman's AP round (CMB 6.3 s → 3.5, DNS 32 → 26).
- Aberrator's rounds pierce more: it takes FAU in 5.8 s like DNS (7.1 before)
  and euphemium in 17 s (19), as Eyes of the Tempest.
- The Lever Action Rifle's JHP and Lincoln's Repeater's FMJ rounds: a slight
  change of their damage keeps them from the pool's worst timing on DNS (3300 s
  and 3500 s → 1100 and 1500, like their gun's other rounds).
- Trenchmaster holds a weapon's blast like HEV, as NTM gives it HEV's explosion
  resistance: it took MK108's, Panzerschreck's and the rockets' direct hits in
  one hit fewer than HEV. It now takes blasts by tier 4's rules (weak blasts
  too: a gunpowder grenade 4 hits, not 9). New server key
  `balanceBlastTrenchTier` (`6`: as before).

## X881

- Suppression under fire (`suppression`, server, on): someone else's bullet
  passing within 3.5 blocks of the head, a bullet stopping within 8 blocks (in
  a wall, a creature, water) and a blast within 14 blocks (NTM's grenades,
  rounds, rockets and bombs, TNT, creepers, not a wind charge's gust; a big
  blast farther, up to 42) fill a scale of 0 to 100. It climbs in a few ticks,
  a burst of shots counts up to 3.3 times more, and it falls from full to none
  in 5 s. Under it the screen darkens, more at the edges: at a full scale 40 %
  at the edges and 22 % in the middle, never more. The other sounds go down, the world's to
  40 %, shots, blasts and bullets only to 79 %, so the fight is still heard.
  The player's own bullets and blasts, lasers and beams do not count; nor does a
  grenade before it goes off. Each bullet is counted once, on the player's own
  game, from the same pass the whizz sound plays on.
- A jolt of the view at each of those events, as in Squad
  (`suppressionFlinch`, server, off): 0.11 to 0.66 degrees to a random side,
  and the view stays there; not while riding.
- Server keys: the forces (`suppressionPass`, `suppressionImpact`,
  `suppressionBlast`), the ranges (`suppressionPassRange`,
  `suppressionImpactRange`, `suppressionBlastRange`), the fall
  (`suppressionRecovery`), the most darkening and muffling the players get
  (`suppressionDarken`, `suppressionMuffle`), the jolt's size
  (`suppressionFlinchDeg`). Client keys: `suppressionDarken` and
  `suppressionMuffle`, 0 to 1, take less for oneself.

## X877

- Tier 4 armour (HEV, Security, the steam suit, AJR) is never weaker than T-51b:
  HEV, Security and the steam suit let small rounds through more than T-51b in
  about one cell of six (a .22 SMG's JHP: 33 clicks on HEV, 39 on T-51b). They
  now take the formula at T-51b's tier or above, HEV's rating 46 → 60, AJR's
  38 → 55; tier 4 needs a third more clicks than T-51b at the median. The best
  tier 3 gun takes them in 4 s, not 3. The FBI agent wears Security: the Heavy
  Revolver's express rounds take it in about 16 clicks (13 to 15 before).
- Starmetal is a combat set of tier 6 with bismuth's numbers: it held like
  T-51b (a Target Pistol's FMJ: 5 clicks, bismuth 35). `balanceS.starmetal` `0`
  makes it NTM's joke set again, as X875.
- The paired guns fire two barrels a click and now do about 1.85 times the
  single gun's damage a click (Uzis and Uzi, Dual Miniguns and Minigun, the
  Lever Action Shotguns and the Lever Action Shotgun were within 3 to 16 %, the
  Target Pistols already twice), short of the next tier's best gun: the Dual
  Miniguns' AP and DU rounds stay as they were, at the edge of their tier, and
  the Lever Action Shotguns gain 1.4 to 1.7 times on most shells (their black
  powder shells as before) and their explosive shells catch up with the single
  gun's.
- A later gun on the same round beats the earlier one by about a third:
  Protège over the Heavy Revolver, the Comically Long Pistol over the Uzi, South
  Star over the Minigun against DNS, FAU and euphemium (its AP and DU only by a
  tenth to a fifth: more would beat tier 7 against CMB).
- The 7.62 mm and .50 BMG high-explosive rounds count as armour-piercing ones
  against armour of tier 4 and up (the carbine's, Ma Deuce's, Minigun's and
  South Star's): they took two to three times their gun's AP time on heavy
  armour, South Star's 8.1 s on CMB against 3.4. Subtlety's soft-point and
  Penance's hollow-point rounds now follow their sister's (Subtlety SP on DNS
  37 s → 22, Penance 20).
- Weak blasts on armour up to tier 4: the floor of `balanceBlastLowFloor` lifts
  only the share of the blast that passes, its flesh stays the blast's own, so
  no set of tier 4 holds a weak blast worse than T-51b (Congo Lake's splash at
  3 blocks: 5 hits on tier 4, 6 on T-51b; now 7 and 7). `balanceBlastLowFloor`
  0.83 → 0.9 keeps a gunpowder grenade at 4 hits on tier 4. New server key
  `balanceBlastFloorShare` (false, with `balanceBlastLowFloor` 0.83: as X875).
- New server key `balance.immune.refillPause` (5 s, as before): how long a
  worn-down DNS, FAU or euphemium pool waits after the last hit before it comes
  back.

## X875

- Armour-piercing and uranium rounds, slugs, explosive and flechette shells beat
  the same gun's soft rounds against armour of tier 4 and up: against heavy
  armour the formula let every round through by the same least share of its
  flesh damage, so the softer round, with more of it, won (the Ma Deuce's AP
  needed 14.8 s on CMB, its JHP 6.5; a 12 gauge slug three times the
  buckshot's). The gun table's pairs now give that least share a floor
  (`floor=`, `from=`): a piercing round about the gun's best time of before, its
  soft rounds two thirds as fast from tier 6 (the Ma Deuce: AP 6.6 s on CMB,
  JHP 9.9). Unarmoured and up to tier 3 nothing changes, and each tier's best
  gun stays where it was. New server key `balanceArmorFloor` (false: as X873).
- The double Lever Action Shotguns no longer beat the miniguns of tier 5 and the
  Shredder against armour of tier 6 and up (BJ 3 s → 5, CMB 5 → 11); up to
  tier 4 as before. The Shredder reaches its tier's middle (BJ 4 s → 2.5, CMB
  6 → 4). The Pepperbox's stones do a fifth against tier 6 and up (BJ 110 s →
  560): a starting gun is no answer to an 80-hour set.
- DNS, FAU and euphemium: a shot, beam or blast in the window keeps it open for
  10 s more (melee does not), so a gun too weak to kill in the 15 s no longer pays a whole minute of
  invulnerability and a new pool for it while it keeps hitting. No gun took
  between 60 and 120 s on DNS, and one gun could take DNS in 45 s and FAU in
  134; now the times run on without that gap and a gun's FAU and DNS times are
  within 20 % of each other. Weak guns get there sooner: a tier 2 gun takes DNS
  in about 90 s (was 206). New server key `balance.immune.hold` (0: as X873).
- Weak blasts on tier 4 armour: a gunpowder or DEMO grenade and a 40 mm shell's
  splash took 9 to 15 hits on HEV, AJR, Security and the steam suit (3 with no
  armour); now 3 to 4, the HE grenade's 3 as it was. A blast's far edge (under
  7 raw damage) gets less of this, so armour still takes some off it. New server key
  `balanceBlastLowFloor` (0: as X873).
- Panzerschreck's rocket hits RPA, CMB and Schrabidium as a 40 mm shell of its
  damage (12 hits, was 18): the weaker power on tier 7 is for the big rockets
  only. New server key `balanceBlastRocketHighFrom` (0: as X873).

## X873

- An explosive bullet's blast (HE rounds of rifles, the AMAT's HE, explosive
  buckshot) is taken by the armour formula and the damage cap at any damage.
  NTM deals such a blast with the bullet's whole damage, so a heavy gun's HE
  round came past the limit meant for mines and charges and killed any armour
  from full health with one shot; now the AMAT Penance's HE round takes 9.7
  off RPA, the MAS-36's 7.3. New server key `balanceBulletBlastCap` (false:
  as X865).
- The Tesla Cannon's click is capped like any other: its blast (electric, the
  beam's damage again around the target) went past the damage cap, so one click
  took 20 HP through RPA and BJ. Now a click takes at most 60 % of the health,
  blast and beam together. New server key `damageCapAnyBlast` (false: as X865).
- The IR capacitors of the laser guns and Lacunae fire beams the armour takes
  as beams (energy), under the damage cap. They are NTM's fire class, so they
  went past the balance's armour, the cap and DNS's pool: a laser pistol IR
  shot killed an unarmoured player at once and Lacunae IR took 10.4 off BJ
  past its rating. New server key `balanceIrBeams` (false: as X865).
- Armour holds longer against guns of lower tiers, so the hours put into a set
  pay: the ratings and their tiers (the curve's steepness) are now diesel 13/3,
  T-51 23/4, the steam suit 66/3, HEV 46/3, AJR 38/4, Security 56/3,
  Trenchmaster 72/4, bismuth 96/5, BJ and NCRPA 120/5, CMB and Schrabidium
  159/6, RPA 158/6, FAU 168/7. A tier 2 gun now needs about 6 s on AJR (was
  2.9), 12 s on BJ (5.1) and 16 s on RPA (8.6). The server keys
  `balanceS.<set>` and the new `balanceTau.<set>` hold them (X865's numbers: as
  X865).
- DNS, FAU and euphemium are no longer all but invulnerable to the guns of
  tiers 5 to 8: their pools are 40, 45 and 150 (were 500, 450 and 2000), the
  owner's choice. The best gun of tier 7 now takes DNS in about 10 s (was 82),
  of tier 8 in 6 s; guns of tiers 2 and 3 still need minutes. Keys
  `balance.immune.dns.pool`, `balance.immune.fau.pool`, `balance.immune.pool`:
  500, 450 and 2000 as X865, 120, 100 and 400 a middle way.
- The guns' table is evened out by tier: the lever rifles and revolvers of
  tiers 2 to 4 (Henry, Lincoln, the light and heavy revolvers, the Mare's Leg,
  the double barrel) hit harder, as do the guns of tier 6; Lacunae (x0.3), the
  Sexy (x0.55) and the AM180 (x0.8-0.9) less, the Penance's black round more.
  Each tier now kills DNS faster than the one below it.
- The Tesla Cannon's electric hit counts 1.5 times on a powered chestplate, not
  NTM's 5 times: one click took 12 of 20 HP through BJ and RPA. New server key
  `balanceElectricPowered` (5: as X865).
- Weapons' blasts are a little stronger on the high sets (`balanceBlastPower`
  3, was 2.7) and weaker on the sets of tier 4 and below
  (`balanceBlastPowerLow` 1.7: a hand grenade needs 3-4 hits on AJR, not 2),
  and a rocket's direct hit on RPA, CMB and Schrabidium takes
  `balanceBlastPowerRocketHigh` 2.2: the Missile Launcher needs 6 rockets on
  RPA (was 3), 13 on FAU and 15 on DNS. All three keys 2.7: as X865.

## X867

- Melee is NTM's again on armour: the balance's armour formula and its flesh
  squeeze take only NTM's shots (bullets, beams and their blasts) and weapons'
  blasts. A sword, the Crucible, a chainsaw, a mob's blow, vanilla's arrows,
  fire, lava, electricity, gas and the rest take NTM's numbers on every set, as
  before the balance; the Crucible no longer does one heart to a player in
  Security. DNS's and FAU's pool no longer takes melee either (euphemium's
  still does, drained as before). The combat sets' vanilla armour, which the
  balance takes off for the formula's hits, is back for these hits, so they
  meet the same armour as in NTM; the GL-54's acid eats it too.
- The flamethrowers (the Flamethrower, Topaz, Daybreaker) hit and set on fire
  as in NTM. NTM's FBI agent is immune to fire by NTM's own design, so flames
  do nothing to it there too; Daybreaker's blasts still hurt it.

## X865

- DNS and FAU get euphemium's invulnerability with a pool, with their own
  numbers: while the pool holds, bullets, beams and blasts on the full
  charged set are called off, each taking from the pool what it would have
  done to the set (DNS's rating 186, FAU's 148). The emptied pool opens 15 s
  of hits by the set's rating, then the pool fills back over 60 s, the set
  invulnerable meanwhile. Pools: DNS 500, FAU 450. A Tau now takes about
  50 s to kill DNS (26 s FAU), Lacunae 12 s (7 s), an AMAT SM round 4.6 min
  (2.6 min). Other damage is NTM's as before; the tomb's radon gas takes the
  pool off. New server keys `balance.immune.dns.mode` / `.pool` / `.window`
  / `.recover` and `balance.immune.fau.*` (`mode`: `pool`; `formula`: by the
  rating only, as in X858; DNS also `ntm`). `balance.immune.dns` is now
  `balance.immune.dns.mode` (an old `ntm` still counts).
- Pepperbox, 13th-century tech, is a gun against no armour and steel only:
  stone x1.59 (was x2.65), flint x1.0 (x1.68), iron x0.9 (x1.5), stone shot
  x2.5 (x10.3). Against steel 5 clicks (was 3), the diesel suit 7 (3), T-51b
  11 (5), HEV 13 (7); the stone shot against the diesel suit 8 clicks (was 2).
- A pellet of a round of several (buckshot, Pepperbox's stone shot) never
  takes a sniper's head cap, whatever its gun waits between shots: the stone
  shot no longer kills with one click from full health.
- Grenades, 40 mm shells and rockets hit armour harder: the combat sets take
  a weapon's blast as 2.7 times its damage, never more than it does with no
  armour; the damage cap is as before. A Panzerschreck rocket on target now
  takes 3 hits on BJ (was 11), 5 on RPA (20), 14 on FAU (32), 23 on DNS (47);
  the Missile Launcher's 4 on FAU (21) and 6 on DNS (33); a HE grenade at a
  block 10 on FAU (28). Nothing takes longer than before; no armour is as
  before. Explosive bullets' blasts are not touched. New server key
  `balanceBlastPower` (`2.7`; `1`: as before).
## X859

- Five new gun mechanisms, the parts NTM's guns and their B-side upgrades
  are built with: steel, high-speed steel, desh, ferrouranium and technetium
  steel (NTM had gunmetal, weapon steel and saturnite). They look like NTM's,
  in the colours of the material's other gun parts, are cast in the
  crucible's mechanism mold, melt back down, and are in JEI and NTM's parts
  tab.
- A mechanism stands for a gun's tier, as in NTM, now on eight steps:
  steel, gunmetal, high-speed steel (crucible tier), desh, ferrouranium,
  weapon steel (desh tier), technetium steel, saturnite. A gun takes the step
  of its tier and material: steel for the flare gun, Grease Gun, light
  revolver, Maresleg and Charge Thrower; high-speed steel for AM180, Congo
  Lake, the flamethrower and Liberator; desh for the carbine, heavy revolver,
  Panzerschreck, SPAS-12 and UZI (all were gunmetal); ferrouranium for AMAT,
  the auto-shotgun, M2 and Quadro; technetium steel for Lag, the minigun, the
  missile launcher and Tesla Cannon (all were weapon steel; Tesla Cannon with
  the balance's recipe takes saturnite).
- A B-side takes the step above its base gun's, at its own tier: Atlas,
  Henry Lincoln, the Maresleg pair and Topaz desh, the UZI pair ferrouranium
  (were weapon steel). Gunmetal and weapon steel mechanisms no longer fit
  these recipes. New server key `gunMechanismRecipes` (`true`; off: NTM's
  recipes).

## X858

- The damage cap no longer holds NTM's blasts of more than 60 raw damage (a
  mine, C4, TNT), as it already did not hold nuclear ones
  (`balanceExplRawLimit`, 60, now counts for the cap too). Grenades, 40 mm
  shells and rockets stay capped: a click takes at most 60 % of a player's
  health, 80 % on the head.
- New server keys: `damageCapBlasts` (`true`; off: no NTM blast is capped) and
  `balanceArmorBlasts` (`true`; off: blasts go through NTM's threshold and
  resistance, bullets and beams still through the balance's formula).
- VATS and thermal vision show players as before: VATS none, thermal vision
  none but FAU's, DNS's and AMAT Penance's sight within 16 blocks and in
  sight. The decision is now in one place shared by the client and the
  server's checks.

## X857

- DNS is no longer invulnerable: it takes bullets, beams and blasts by its
  armour rating (186), like the rest of the sets (was: every hit but a blast
  called off, blasts down to a thousandth). A Tau now takes 10 clicks on it,
  an AMAT SM round 7, Lacunae 9 (were 0 for the AMAT and Lacunae; NTM's beams
  got through it already). New server key `balance.immune.dns` (`formula`;
  `ntm`: as before).
- The balance's gun table gives every ammo of a gun in it a pair of its
  own (256 pairs, were 74): the double barrel's buckshot and shrapnel x2.37,
  slugs x0.96 (all took DU's x0.76), Autoshotgun's buckshot x0.96-1.34 (took
  the explosive round's x0.175), Heretic's buckshot x0.48 and slugs x0.16
  (were all x0.2). An ammo still with no pair takes only a pair of its own
  family (soft, piercing, blast; buckshot and slugs apart), else hits as
  before the balance; never another family's multiplier.
- On a server, players' tooltips and guns' receivers (pause, magazine, auto
  fire) go by the server's gun table (`config/ntm-gunfeel-balance-guns.tsv`
  or the mod's), not by a file of their own.
- Power armour takes up recoil by its tier, as it does spread: T-51b 0.8,
  HEV, AJR, AJRO, Envsuit and Trenchmaster 0.7, BJ and NCRPA 0.6, RPA 0.5,
  FAU and DNS 0.4 (was 0.5 for every set); Security, the steam and diesel
  suits none. It is the server's (`powerArmorRecoil.<set>`,
  `powerArmorRecoil` for a chestplate with no line); the players' own
  `powerArmorRecoil` setting is gone. The old one-number `powerArmorSpread`
  and `powerArmorRecoil` in a server's file now count only for a power
  armour chestplate with no line of its own: the tiers count on servers
  with an old file too.
- The shield is at most 16 (the mod and three flasks; was 30). The shield
  takes a hit's raw damage before the armour, and what it takes counts to
  the damage cap first, so with Med-X and a super stimpak a fight takes about
  twice as long at most (was up to 2.7 times).
- NTM's FBI agents have 10 vanilla armour points of their own again, as they
  had with Security's before the combat sets lost theirs: a .44 Heavy
  Revolver takes 10-11 clicks on one again, not 5. New server key
  `balance.fbiArmor` (0: none).

## X847

- A shot on the armour an FBI agent or a test dummy wears now hits the part
  under that piece: a helmet is the head, a chestplate the body, a sleeve, a
  legging or a boot the limb. Their helmet stands 1 to 1.5 pixels out of the
  8-pixel head, and a shot on it counted as a body shot, without the head
  multiplier; a shot on a sleeve, a legging or a boot counted as a body shot
  instead of a limb. The server and the shooter's client count it the same.
  A glass block on the head is still no part of the hitbox: shots go through
  it to the head.
- Other mobs and players: under a helmet the head zone now takes in the
  helmet's outer layer as well (1.5 pixels out of the head, was 1), and the
  head and limb zones under armour reach a tenth of a pixel past it, so a
  shot on the very face of a piece is not lost to rounding.

## X846

- An AI mob that falls dead now lies on the ground. Its fall used to end with
  the knees folded under it and the trunk short of flat, so its back and
  hips stayed up to half a block above the ground. Now, as the fall ends, it
  settles flat on its back: legs straight, arms by its sides a little out,
  the head face up and turned a little aside. On the way down it stays on
  the ground too.
- AI mobs move differently in a fight and out of one. Running, they sprint
  leaned into it with the gun held across the chest, not jogging with it
  held out. Walking in a fight they lean a little forward with the gun
  ready. Calm, they stroll with the gun lowered in front of them. They
  switch over half a second as a fight starts or ends.
- An AI mob behind low cover now fires from a crouch where its line of fire
  from there is clear (over cover lower than its gun, through a gap), a
  smaller mark. Where the cover would stop its shots it still rises to fire
  and keeps low between bursts. It never fires into its own cover.

## X843

- What a player carries on top of the armour makes a fight about twice as
  long at most, not ten times. The shield mod (australium III) gives 10
  shield (was 25), a shield flask 2 (was 5), and the shield is at most 30 in
  all (was up to 125); no more flasks can be drunk once they alone are at
  30. The shield comes back 5 s after the last hit (was 3 s) and slower:
  10 in the next 5 s (was 25). Med-X gives Resistance I for 60 s (was III
  for 4 minutes) and needs two plastic plates and two quartz (was four
  quartz). The super stimpak heals its 25 HP over 12 s instead of at once.
  An armour insert takes at most 10 % off a bullet (SAPI, ESAPI, XSAPI, DU
  and ghiorsium took 15–25 %); their damage and blast shares are as
  before. The shield mod and an insert share the chestplate's socket, so a
  kit has one of them. New server keys `balance.shield` (`.mod`, `.flask`,
  `.cap`, `.delay`, `.rate`), `balance.medx`, `balance.superStimpak`,
  `balance.inserts` (`balance.inserts.bullets` 0.9); off: as before.
- NTM's combat armour sets of the balance's table have no vanilla armour
  points and toughness any more: vanilla's armour came on top of the
  armour formula (a player in steel or HEV had 20 points against a
  zombie's claws and bullets alike). FBI agents in Security armour keep
  their own 20. The joke sets (starmetal, the dineutronium ingot set) and
  the rest keep theirs. New server key `balance.vanilla0`; a worn set
  changes when a piece is put on again.
- Euphemium is still invulnerable, but bullets, beams and blasts wear down
  a pool of 2000: each takes from it what it would do to a DNS-class set.
  The emptied pool leaves the wearer open to every hit for 15 s, by the
  set's armour rating, without its Regeneration and Resistance 128 ("Euphemium
  overwhelmed" over the hotbar); then the pool fills back over 60 s, the set
  invulnerable meanwhile. A worn-down pool comes back as fast after 5 s
  without a hit. The tomb's radon gas takes the invulnerability off while
  the wearer is in it, its radiation too. New server keys
  `balance.immune.mode` (`pool`; `ntm`: as before), `balance.immune.pool`,
  `balance.immune.window` and `balance.immune.recover` (seconds).
- AMAT Penance's thermal sight shows players as FAU and DNS thermal vision
  does: only within 16 blocks and only those in its line of sight (was:
  every player through walls within 64 blocks). Mobs as before. The same
  server keys `abilities.esp.players` (`off`: no players; `all`: as before)
  and `abilities.esp.playerRange`.

## X840

- Fixed: the client could crash while loading ("Components not bound yet") with the guns' balance table on; the table now waits until the game's items are ready.

## X838

- Armour sets' abilities fit their tier. Speed and Jump Boost: up to tier 6
  at most Speed II and Jump Boost I, from tier 7 Speed III and Jump Boost
  II. The diesel suit goes from Speed III and Jump Boost III to II and I,
  Trenchmaster's Jump Boost from II to I, DNS's from III to II. Strength is
  at most II on every set: NCRPA and RPA had IV, CMB V, DNS X, Trenchmaster
  and schrabidium III. Bismuth is a tier 6 set now, not a joke: Speed III,
  Jump Boost II, Regeneration I, night vision and two dashes (were VII, VII,
  II and three). VATS and the sets' thermal vision no longer show players:
  mobs, bosses, items and experience as before. Only FAU and DNS (tier 8)
  see players with thermal vision, within 16 blocks and only those in their
  line of sight. A gun's thermal sight is as it was. Haste, fire
  resistance, step height, hard landing and immunity are untouched. New
  server keys `abilities.mobilityCap`, `abilities.strengthCap` (2; 0:
  NTM's), `abilities.bismuth`, `abilities.esp.players` (`tier8`; `off`: no
  players; `all`: NTM's) and `abilities.esp.playerRange` (16).

## X834

- AI mobs call out what they do: "Contact!" on a new enemy, "Frag out!" and
  "Smoke out!" on a throw, "Grenade!" on one coming, "Reloading!",
  "Falling back!", "Flanking!", "Moving!" on a run to new cover, "I'm hit!",
  and "Man down!" from the nearest of a fallen mob's side. Each line has two
  takes, over a radio, in one of three men's voices; a mob keeps its own
  voice, a little higher or lower than the next. Not too often: a mob speaks
  at most once in 4 seconds, no one within 8 blocks of one who spoke in the
  last 1.5 seconds, and the same line not again within 16 blocks for 10 seconds;
  "Frag out!", "Grenade!" and "Man down!" are said over the first two, and
  again near after 3 seconds; and a squad says two lines a second at most. Heard up to 32 blocks, as
  the game's voice sounds (the Voice/Speech slider); AI mobs do not hear
  them. New server key `aiVoices` (on); new client settings `aiVoice` (on)
  and `aiVoiceVolume` (1). The lines were made with the Kokoro-82M speech
  model (Apache 2.0, see `third-party/ai-voices.txt`).
- An AI mob down behind its cover after a near grenade throw no longer gets
  up and runs, when shot or with an enemy in sight within 6 blocks, once its
  grenade is less than 2 seconds from going off: it could not get out of the
  blast by then, and took some of it.
- An AI mob throws a near grenade only from where its cover keeps all of it
  off the blast as NTM works it out: from the burst and from the points a
  block round it the blast reaches out from, and with its head and feet
  either way it may lie. Lying at a wall's end it took some of its own blast.

## X831

- Power armour holds the gun steadier the later its tier: what moving,
  jumping and a held-down burst add to the spread counts T-51b x0.8; HEV,
  AJR, AJRO and Envsuit x0.7; BJ and NCRPA x0.6; RPA x0.5; FAU and DNS x0.4
  (all were x0.5). Trenchmaster now counts too, x0.7. Security, the steam
  suit and the diesel suit give no bonus, as before. New server keys
  `powerArmorSpread.<set>`; `powerArmorSpread` (0.5) is for a power armour
  chestplate with no line of its own, and a server that sets it in its file
  keeps one number for every set it gives no line, as before. Recoil in
  power armour is the players' own setting and stays as it was.
- New recipes for later tiers. The diesel suit needs oil: its helmet takes
  an integrated circuit board instead of the analog one, its chestplate two
  of them and two cast high-speed steel plates (one red wool less), its
  leggings two cast high-speed steel plates more; the boots are as they
  were. Tesla Cannon: a quantum processing unit instead of the military
  grade circuit board and two welded combine steel plates instead of two of
  the three copper coils. Lasrifle: a quantum processing unit instead of the
  versatile circuit board and schraranium crystals instead of redstone
  crystals. Tau: a quantum processing unit instead of the versatile circuit
  board, two 4000K coils instead of the copper tori and two dineutronium
  compound plates instead of the copper pipe. The recipe book and JEI show
  only the new recipe. Coilgun and Liberator are as they were. New server
  key `balanceRecipes` (on; off: NTM's recipes, after `/reload` or a
  restart).

## X830

- NTM's combat armour sets take bullets, beams and blasts by one formula
  instead of NTM's threshold and resistance. A set has a rating; a hit
  whose damage (with its ammo's threshold negation and armour piercing) is
  well under the rating loses most of itself, one well over it gets nearly
  all through. No hit is ever stopped to 0, so every gun can hurt every set
  in the table, and none gets all through. One hit's damage on a set is also
  squeezed past 8 towards 14. Beams and lasers meet three quarters of the
  rating, blasts the full one (sets that had no blast armour, as steel,
  titanium, cobalt and schrabidium, now have it). The ratings, from the
  balance model: steel, cobalt, Advanced Alloy, titanium and Taurun 8,
  diesel suit 13, T-51b 18, steam suit and HEV 26, AJR and AJRO 25,
  Security 22, Trenchmaster and bismuth 48, BJ 63, NCRPA 54, CMB and
  schrabidium 91, RPA 90, FAU 148, DNS 186, euphemium 280. So an AMAT .50 SM
  round now kills FAU in 4 body shots (was 12, with the damage cap), the
  laser pistol takes 8 shots to kill BJ (was 2), MAS-36 DU kills RPA in 5
  (as before, from 4.4 to 4.9 a hit). A piece alone protects its share of
  the body (helmet 3, chestplate 8, leggings 6, boots 3 of 20) with its
  set's numbers. The sets protect whoever wears them, FBI agents too. Fire,
  radiation, gas, nuclear blasts and falling are as before, and so are
  euphemium's and DNS's invulnerability, Trenchmaster's blocks and the
  sets' abilities. Starmetal and the dineutronium ingot set keep NTM's
  numbers, but a hit keeps at least 18 % of itself. The GL-54's acid
  corrodes the rating as it corroded NTM's numbers.
  New server keys `balanceArmor` (on), `balanceS.<set>` (the ratings),
  `balanceEnShare` (0.75), `balanceFleshKnee` (8), `balanceFleshMax` (14),
  `balanceExplRawLimit` (60), `balanceRoflFloor` (0.18).
- Guns' damage goes with the armour: each gun and ammo pair has a
  multiplier from the balance model, fitted so that a gun kills armour of its
  own tier in about the same time at its range (shotguns 7 blocks, pistols
  and SMGs 12, rifles and machine guns 20, snipers 30). Guns that miss a lot
  at their range hit harder (Maresleg buckshot x4.2, Greasegun x2.65),
  strong ones less (the auto shotgun's explosive shells x0.175, carbine HE
  x0.54). An ammo with no pair of its own takes the gun's nearest pair of
  the same kind (piercing, blast or soft). The table is one line a pair, and
  a server can put its own `config/ntm-gunfeel-balance-guns.tsv` in its
  place. The pedestal guns get at most x2, +50 threshold negation and +0.5
  piercing; the Tau x2 and +30. Some guns change: Heretic is a
  semi-automatic heavy shotgun (one shot in 12 ticks, 24 rounds, x0.2);
  AM180 fires one in 3 ticks with 60 rounds at x3.5; the AMAT Penance fires
  one in 15 ticks, the Subtlety and MAS-36 one in 17 (were 25); Morning
  Glory's base damage is 40 (was 20). Liberator and Coilgun are as they
  were. A gun's tooltip shows the new damage. The multipliers count for
  everyone's shots, NTM's mobs too, so FBI agents with a Greasegun or an
  AM180 hit harder. New server key `balanceGuns` (on).

## X827

- A damage cap against players: one click of a gun takes at most 60 % of a
  player's max health (80 % on the head), and one shooter takes at most 80 %
  in any 14 ticks. A click is everything one shooter fires in one tick: a
  shotgun's pellets, SPAS-12's double shot, both barrels of the double
  barrel, Liberator's four rounds, both akimbo guns; pellets that land a tick
  later still count with their click. So SPAS-12's double slug, the double
  barrel's DU and explosive shells no longer kill an HEV suit with one click,
  and a minigun takes no less than 0.7 s to kill. Guns that wait 25 ticks or
  more between shots (AMAT, MAS-36, Penance, Subtlety) still kill with one
  head shot; on the body they take two. Health, absorption and NTM's shield
  count together, and the shield's share over the cap is given back.
  Whatever a shooter fires is capped (bullets, beams, grenades, arrows, and
  NTM's blasts); nuclear blasts, digamma, fire, falling, radiation, gas,
  melee and vanilla blasts (a creeper's) are not. The shooter can be a player,
  an AI bot or any mob. Each shooter has their own cap on each target, so two
  shooters still kill twice as fast. A head shot right after other hits from
  the same shooter is still held by the 14-tick share. Mobs and AI bots as
  targets are capped only with `damageCapMobs` on.
  New server keys `damageCap` (on), `damageCapClick` (0.6), `damageCapHead`
  (0.8), `damageCapWindow` (0.8), `damageCapWindowTicks` (14),
  `damageCapSniperDelay` (25), `damageCapSniperHead` (1.0), `damageCapMobs`
  (off).

## X825

- An AI mob walking backwards or sideways, as when it falls back firing
  ahead, gets up a step one block high. Before, its jump pushed it the way it
  faced, off the step, and it jumped on the spot without end. Should it still
  jump three times without getting anywhere, it turns to its path for a
  moment, holds its fire and looks for another way.
- In the AI check a mob aiming ahead walks back, aside, and back and aside up
  a ledge a block high: it is up at its first jump, within 3 seconds.

## X823

- AI soldiers throw frags more often. Besides a target that went behind
  cover 15 to 26 blocks off, they throw at one that sits behind low cover in
  sight (only its head and chest show and it stays put), and at a lost one
  for as long as they wait for it (it was 7 seconds at most). They throw from
  8 blocks off as well, a softer lob, but only from where blocks would hide
  all of the thrower from the burst once it is down: right after the throw it
  lies down behind its cover (crouches where lying down is off) and stays
  there till the grenade has gone off, without running from it. It is up at
  once if it is shot or an enemy shows within 6 blocks. Its own side is kept
  out of the blast's reach as before.
- AI soldiers throw smoke less often: one smoke grenade per squad every 35
  seconds (it was every 15).
- In the AI check a foe 10 blocks off behind a wall gets a grenade within a
  block of it each time; the thrower lies down behind its wall and is never
  hit. In the battles and duels no AI mob was hit by its own grenade.

## X822

- A player's bullet hits what that player's game saw it hit. Your game tests
  your own bullet against the models it draws and tells the server which mob
  or player it hit, where and on which part; the server takes that hit, with
  the same damage, armour, part multiplier and piercing as before, and no
  longer tests the bullet against its own, older view of the models. Running
  and jumping mobs in a crowd are no longer missed where you see a hit.
  The server checks only for mistakes, not for cheats: the target is alive
  and in reach, the bullet is yours and still flies, one hit per target per
  bullet (each buckshot pellet is its own bullet). A bullet near mobs waits
  for the report up to your ping and 3 ticks; AI bots' bullets and late
  reports go by the server's view, as before. New server key `clientHits`
  (on by default); off, every bullet goes by the server's view.
  Sixty FBI agents in a crowd, 3000 carbine rounds at each kind of movement
  (standing, running across or at the shooter, jumping, leaning out,
  crawling): every hit the shooter's game saw is the server's, on the same
  part, and the server hit nothing else. The bullets past the crowd went
  through the same wool and stopped in the same wall on both sides, all
  but a few in a hundred that grazed the floor: the shooter's tracer
  bounced them on, the server's bullet stopped in the floor.

## X820

- AI mobs' legs: the foot a bot stands on stays on the ground, its shin
  upright, walking, running, sideways and crouched; a stop ends the step
  instead of freezing the legs mid-stride, and a quick dash aside steps aside
  from its start rather than playing the walk ahead. A crouched walk no longer
  swings the thighs up level.

## X819
- Mob AI: a shaken bot falling back first throws a smoke grenade half the way
  to the enemy, one of its squad at a time: the GL-54 smoke grenade's cloud,
  which AI mobs do not see through either. New server setting `aiSmokes`
  (smoke grenades a bot carries, 1 by default, 0 to 4; 0: none); needs smoke
  on (`smoke`).

## X817

- Shots hit a mob in a crowd again where the shooter sees it. The server
  moves each mob's model on from the shooter's last view of it, and took a
  mob standing on the ground for falling (the game's leftover gravity), so
  between a crowd's views, which come every few ticks, its model sank up to
  0.4 block and shots at the head and arms went over it. Now a mob goes on
  by its last step: none standing, the whole step walking (the stored motion
  is after the ground's friction), its rise or fall in the air, its mount's
  way riding.
  Sixty FBI agents in a crowd, a player's shots at the head and arms
  (bodies and legs were hit before too):
  - standing, leaning out, crawling: 99–100% hits (63–94% before), with or
    without armour;
  - running at the shooter: 90–94% (69% before); jumping: 57–69% (46–54%);
    running across: 58% at the head (39%). A mob running across or jumping
    is still missed some: the model the server finds is about half a block
    from where the shooter sees it, as before.

## X816

- A blast by the body's parts costs the server about what NTM's own does:
  which parts count, their marks and shares are worked out once for each pose
  a creature takes (a client sends a new one every dozen ticks or so in a
  crowd), not for each blast, and a creature NTM's blast sees whole needs no
  rays from its parts. One MK108 shell a tick into 100 FBI agents stepping
  about: 15.3 ms a shell (NTM's 14.8, 20.2 before); an HE grenade into 50:
  6.4 ms (NTM's 6.2, 10.1 before). The damage in the open and behind a wall
  is as before, within 0.15.

- A blast by the body's parts takes about NTM's damage again from a creature
  in the open: each part's multiplier is divided by the creature's mean one
  (its parts' shares times their multipliers). An HE grenade 1–3 blocks away
  does 2–6% less than NTM's to a standing or crouching FBI agent or test dummy
  (20% less before), about NTM's to a lying one; dynamite next to the head of
  a lying one does 16% more. Behind a one-block wall a standing agent takes
  39% less, a test dummy 22% less. Server key `blastPartsEven` (on); off, it
  is as in X807.

## X813

- Mob AI: a bot running from a grenade no longer runs into the reach of
  another grenade it knows of, its own side's above all: running from one at
  its feet, it could end up at the edge of its own grenade's blast.

## X812

- Mob AI: a badly shaken bot (confidence at its lowest, after losses) falls
  back: to cover at least six blocks farther from the enemy, a moment in each
  before the next, until it calms down. A squad falls back in waves: a bot
  goes while another of its squad is in cover ready to fire and fewer than
  half are on the move, or at once if it is hit where it waits; the ones in
  cover lean out early to fire for it.

## X811

- Mob AI: each bot has a confidence that falls when it is hit, pinned down or
  sees one of its own side go down near it, and rises when it lands hits or
  sees an enemy go down; it drifts back to normal within a minute once the
  fight goes quiet, and a squad shares it a little. A confident bot takes
  cover nearer the enemy and goes after a lost target sooner; a shaken one
  takes cover farther back and does not hunt or flank until it calms.

## X810

- Mob AI: when a target goes out of sight, each bot decides once, at even
  odds, whether to wait where it went or where it may come out again: the
  first place it would step back into the bot's sight, the way it was going.
  A bot watching for the target to come out keeps its gun there and does not
  join in the bursts at the place it went; the rest do as before. Bots that go
  searching try the side the target was heading first.

## X809

- Mob AI: a bot running to cover picks a way that keeps out of the lines of
  fire of its own side's bots that are shooting, where it can, instead of
  running down or along them (a friend holds fire while it is in the way).

## X808

- Mob AI: bots now slide into low cover and roll under fire in real fights
  too, not only on the test stand: a bot's run was taken for standing still,
  so neither ever began. A roll now follows a shot that passed close within
  the last second (before: a fifth of a second). In six test battles of 5 on 5:
  6 slides and 3 rolls, no more hits on their own side.
- Mob AI: a bot left with nobody near stops leaning round its corner and
  lowers its gun, instead of staying leaned and aiming until someone comes
  back; shots no longer hit its leaned-out head in that time.

## X807

- NTM's blasts hit each part of the body on its own. Grenades, 40 mm shells
  (MK108, Congo Lake), rockets, GL-54 HE, mines, charges, missiles,
  artillery, C4 and dynamite: each part of a creature takes the blast by its
  own distance to it and by what it sees of it (a wall shields what it
  covers), with a share of the damage by its size. The head (×1.75) and the
  limbs (×0.5) scale their shares after the armour, as with bullets.
  - In the open an HE grenade 1–3 blocks away now takes about 20% less from a
    standing or crouching creature and 10–16% less from a lying one (10%
    with the head towards it, 16% with the feet); dynamite next to a head
    lying towards it hits as hard as before.
  - Standing behind a one-block wall an HE grenade takes about half (8.2
    instead of 16.0 from an FBI agent): only the head and shoulders show.
  - It costs the server about 0.09 ms per creature in range per blast (50
    FBI agents: 10.5 ms a grenade instead of 5.9; one MK108 shell a tick into
    100 agents: 20.4 ms a shell instead of 15.0).
  - For the creatures whose model has a marked head or limbs (FBI agents,
    test dummies, players, most mobs), while `modelHitboxes` is on and the
    server has the creature's pose from a client nearby; the others, nuclear
    blasts and fire, plasma and electric blasts are as before. A creature
    with a marked head and no marked limbs (a pig, a chicken) takes no more
    than before.
  - Server keys `blastParts` (on) and `blastPartRays` (rays from each part,
    1 to 9, 3).

## X805

- Mob AI: a bot crawls on its belly when it moves lying down: each leg in turn
  drawn up along the ground, knee out to the side, the gun swinging a little
  with each pull. Its arms no longer jerk as it gets up from a crawl on the
  move.
- Mob AI: on a run to cover, a bot may slide the last blocks into low cover,
  and a bot running in the open may roll forward when a shot passes close.
  Either lasts 0.8 s, crouched, without firing, at most once in 5 seconds.

## X804

- Mob AI: a bot leaning out of cover where no player's game has drawn it
  lately is hit by its model's own head, arms and legs, so a shot to its
  head or a limb does what it does to a bot standing upright.

## X803

- Mob AI: a bot's grenade no longer hurts the bot or its own side. It throws
  only where it knows how the grenade will fly: no flat throw that skids along
  the ground, none that would catch a block's edge on the way. Its own side
  keeps out of the blast's reach and no longer takes a low wall for cover
  from it.

## X801

- Mob AI: FBI agents and dummies move their legs in step with how fast and
  which way they go: a walk, a jog or a sprint going forward, a walk going
  back and a side step going sideways, blended as they turn. They reload with
  a rifle's two-handed reload, fall dead in a fall of their own rather than
  tipping onto their side, and are thrown back by a hit that sends them
  flying (a blast, a heavy round).

## X798

- Mob AI: bots throw NTM's frag grenades (HE, three seconds' fuze). When you
  go behind cover, a bot in cover 15 to 26 blocks away lobs one over it to
  burst within 3 blocks of where you went out of sight, working out the arc,
  the bounces and the roll as NTM flies it. It never throws one that would
  burst within 17 blocks (the blast reaches 15) of itself or of its own side
  where they stand, go or look out, and one of a squad throws at a time.
  Each bot carries a few: new server setting `aiGrenades` (2 by default, 0
  to 8), kept on the bot.
- Mob AI: a bot that sees a grenade coming or hears one land nearby runs from
  where it is going to burst: 12 blocks off or behind a block, and back to the
  fight once it has gone off. Anyone's, yours too: NTM's hand grenades and
  dynamite, 40 mm grenades (GL-54, Congo Lake, MK108) and rockets. A bot
  behind a block from it already stays and fights on.
- Mob AI: blind fire leaves from the gun held up over the bot's head, and the
  bot holds it back when a block is in the way from there.
- Mob AI: bots no longer take the sounds of animals and other creatures they
  do not fight (a cow's call, a chicken's steps, a zombie's groan) for you.
  Near a farm they turned to each one, and with no one to fight their heads
  spun all the time.

- Heavy and super-heavy guns slow the player who carries them a little:
  6% for a heavy one (the drill, the flamethrowers, the rocket launchers,
  the anti-materiel rifle, the auto-shotgun...), 12% for a super-heavy one
  (the minigun, the tesla cannon, the Fat Man, the Ma Deuce...), walking and
  running alike. The heavier hand counts; two miniguns weigh as one. Not in
  creative or spectator, and the AI's soldiers are not slowed.
  `gunWeightSlow`, `gunWeightHeavySpeed`, `gunWeightSuperHeavySpeed` (server).
- A gun's tooltip names its kind (pistol, SMG, rifle, minigun...), its weight
  class and how much it slows. `gunWeightTooltip` (client, on). The kinds and
  classes are in `ntmgunfeel-gun-weight.txt` in the mod jar.

## X793

- GL-54 mustard gas no longer leaves oily stains on the floor. The ground it
  poisons stays as it was.

## X790

- FBI agents and test dummies bend at the elbows and the knees: each arm and
  leg is two parts, and the animations carry over bone by bone, so far more of
  them keep their look (67 of 81 clips fit, 26 before). A straight limb looks
  as before, the skin is the same, and the gun sits in the hand at the end of
  the forearm.
- Their hitboxes follow the ten parts: head, body, upper arms, forearms,
  thighs and shins, each where it is drawn.
- The head and limb multipliers (head ×1.75, limb ×0.5) now come after the
  armour: NTM's damage threshold and resistance and vanilla's armour take
  their share of the whole bullet first, then the part hit scales what gets
  through. This goes for NTM's bullets and beams, its old bullets and the
  Maxwell and Tauon turrets. Before, the threshold was taken off a limb's half
  of a bullet and the armour let more of a headshot through: an FBI agent in
  SECURITY armour took a carbine 20 shots to the body, 10 to the head and 80
  to an arm or a leg; now 20, 12 and 40. Explosions no longer use the head and
  limb multipliers: a blast hits no part of the body.
- A glass block worn on the head no longer makes an agent's head hitbox
  bigger.
- FBI agents and test dummies show the armour they wear (SECURITY, PAA),
  with sleeves and leggings that bend with the limbs. The armour adds nothing
  to their hitboxes.

## X787

- Smoke: clouds that overlap are drawn as one smoke. Before, each cloud was
  drawn on its own and laid over the others in an order that could be wrong
  inside the overlap and flicker as the camera moved; the swirls are now the
  same in every cloud.
- Smoke: a smoke grenade that bursts in a smoke cloud adds its smoke to that
  cloud instead of making a second one inside it. The cloud grows outward at
  its usual density and starts to thin later. Gas grenades still add up:
  twice the gas in the same air is twice as strong.

## X786

- Smoke: a blast punches a hole in a smoke cloud, and the hole closes again
  from its edge in 2 to 3 seconds; the smoke is pushed aside, not gone.
  Bullets leave smoke as it is. A GL-54 high-explosive grenade opens a hole
  of 4.5 blocks (one and a half times the reach it hurts in, at most 12).
  `smokeHole` (server, on).

## X781

- GL-54 gas: every gas poisons the ground now, not the mustard only. Fired at
  one place, a magazine of mustard turns the ground into the poisoned biome,
  two of chlorine or acid, three of phosgene (two magazines of mustard
  before); gases fired at one place add up, and a grenade now and then still
  never does it.

## X777

- Mob AI: the pose layer tells where an AI mob firing blind over cover has its
  gun: in its hand held up over its head, 1.81 blocks up when it crouches (its
  eye is at 1.27), with its lean. The blind shot can leave from there, so a mob
  whose gun shows over a wall can fire over it.

## X776

- Mob AI: a bot pinned down behind low cover by shots close past it no longer
  stands up into the fire: it stays down and fires blind over the cover at
  where it last saw you, the gun held up, its shots spread three times wider
  than its aimed shots from there. It does not fire blind into a wall, nor at
  you closer than 6 blocks.
- Mob AI: no more than two bots of a side come after you at once, also when
  the hunt spreads their squad out (a third could join before).

## X775

- Mob AI: bots of one side near each other fight as a squad. When they lose
  sight of you behind cover, one goes round the side to a spot that sees where
  you went, while the others fire bursts at that spot to keep your head down.
  A bot leaves its cover for better cover or to hunt you only while another
  covers it, half of them move at a time at most, and no more than two come
  after you at once; the rest watch where you went. A bot alone fights as
  before.

## X774

- Mob AI, new: bots can learn from your fights. `/armsai record on|off`
  (operators) records how you fight: where you stand and look, what you
  carry, the enemies you have seen, the cover the bots' own search finds round
  you. The files go to `logs/ntm-gunfeel-fights/`, gzipped, about 5 to 10 MB
  an hour of fighting, each at most 256 MB, and no new one is started once the
  folder holds 2 GB. Off by default; it records only the player who turns it
  on. `/armsai course` (in creative) lays a 64 by 64 ground to fight on in
  front of you: a field with low and high cover, low ground with pits, the
  walls of four houses with doors and windows, and an open strip along one
  side; `/armsai course clear` takes it away again (grass is left, not what
  stood there before).
- Mob AI: a model trained on those recordings (`tools/imitation/`) decides
  for the bots when to look out of cover, when to get back in, when to move
  to other cover and which, and when to go after someone they lost; their
  own code still finds the paths, aims and shoots. Where the model has seen
  nothing like the fight at hand, the bots decide as before. It reads
  `config/ntm-gunfeel-imitation.json` and is used only with the server key
  `aiImitation=true` (off by default); `/armsai imitation info` tells what
  it decided, `/armsai imitation reload` reads the file again.

## X758

- Mob AI: to look or fire round a corner an AI mob takes a short step to it
  and leans out, so you see its head and a shoulder, not all of it; its shots
  leave from round the corner where its gun is, and its leaned head can be
  hit with no player near. Where a lean shows it nothing it steps out as
  before, and with model hitboxes off it never leans.
- Mob AI: an AI mob's shot no longer starts inside the wall it stands at.

## X756

- Mob AI: AI mobs move their bodies. They breathe as they stand, flinch when hit
  (in the chest or the head), crouch and stand up smoothly, lean out of cover to
  the side, lie down with the gun held out along the ground, aim with both hands
  along their look, and hold the gun up over their head to fire blind over cover.
  They lower the gun and reach for the magazine to reload, kick up with a shot,
  throw overarm, and wave their free hand, point or raise it to halt to give a
  signal. The hitbox takes the pose: a mob leaning out past a corner or crouched
  behind a wall is hit where it is drawn, and its shot leaves from where its gun
  is. The idle, flinch, throw and wave clips come from Quaternius' Universal
  Animation Library and Kay Lousberg's KayKit Character Animations (both CC0);
  the rest is posed in code.

## X742

- Mob AI: an AI mob running to cover along a low wall in your sight runs low
  past it, a crouching player's size and a little slower, so only its head
  shows over the wall; in the open it runs upright, as fast as before.
- Mob AI: behind low cover an AI mob keeps low between bursts and through a
  short reload, a crouching player's size, and rises a moment before it fires
  again; it never fires crouched. Over a wall one high you see its head, not
  its chest. Clients see its stance, lean, arms and what it does (reloading),
  ready for poses drawn on it.

## X738

- GL-54 gas grenades: a bullet that flies through a gas cloud thins the gas
  along its path a little; a burst of fire down one line clears a channel
  through it. A blast blows away the gas within twice its reach, all but a
  little in the middle: a high-explosive grenade fired into a gas cloud takes
  more than half of it. Smoke is not stirred. `gasStir` (server, on).
- GL-54 mustard gas leaves dark oily stains on the floor it lies on; they stay
  5 minutes after the gas is gone.
- GL-54 mustard gas soaks the ground. Where it lies for long (two magazines of
  it fired at one place, not a grenade now and then), the ground becomes a
  poisoned biome for good, in patches of 4 by 4 blocks under the gas: the
  plants on it die, nothing grows there (saplings, crops, grass spreading,
  bone meal) and its grass and leaves turn a sick yellow-brown. `gasPoison`
  (server, on).

## X735

- Mob AI: AI mobs aim at what they see of you: your head over a wall, your
  legs under a beam, the middle of what shows over low cover; with all of you
  in sight, your chest. Before, they aimed at your chest whatever hid it, and
  shot the wall in front of you.
- Mob AI: an AI mob with one of its own in its line of fire steps to the side
  that clears it, two steps if one does not, and at once if it is answering
  fire with no cover to run to; before, it could step back and forth in the
  line and never fire.
- Mob AI: an AI mob shot in its cover from where it does not look moves to
  other cover if there is any (once in a while, not at every hit of a burst),
  and takes the one it lost sight of for the shooter: it looks out and searches
  where the shot came from. Before, a rough guess of where from could leave it
  in the cover it was shot in, watching the old place. A blast that no one set
  off does not move where it thinks they are.
- Mob AI: in a big fight an AI mob looks over at most twelve foes it has not
  noticed yet at a time, in turn, besides those it knows of, and sees all of
  only the one it deals with: a hundred AI mobs fighting cost the server half
  the time they did (3 ms a tick, from 5.6).

## X713

- Mob AI, new: mobs that fight as a player does, with NTM's guns. `/armsai
  spawn fbi|dummy [count] [gun]` (operators) brings NTM's FBI agents or test
  dummies in round you, each with a full NTM gun and four magazines besides;
  `team <name>` at the end puts them in that team, made if there is none. Any
  mob tagged `armsai` (`/tag`) is taken over the same way. `/armsai clear`
  takes them all away, and `/armsai ammo infinite|<rounds>` sets what they
  carry. They work their guns with the same keys a player does and reload only
  from what they carry: one that has shot it all stays empty. Their guns fire
  and reload at the guns' own pace. FBI agents NTM brings in itself are as
  before.
- Mob AI: what an AI mob notices. It sees only what is in front of it, within
  its sight, and not through walls, leaves or thick smoke (glass, bars and
  fences hide nothing; sandbags and other blocks that stop bullets hide what
  is behind them), and it takes a moment to notice someone, longer far off or
  at the edge of its view. It hears shots, blasts and steps nearby, and knows
  where a hit came from, but only roughly; a shot that flies close past it is
  taken as one at it. The same noise from the same place, heard again and
  again, soon means nothing to it. It neither sees nor hears a player in
  creative or spectator mode, nor hears their shots land (`/armsai spawn`
  given in those modes says so).
- Mob AI: how an AI mob fights. One that meets you near, or sees you looking at
  it, first answers with a burst where it stands. Then it gets into cover from
  you (a spot your eyes do not reach, at the distance its gun is best at,
  closer with a shotgun, run to by a way that keeps out of your sight where it
  can; with you near it walks there firing), and steps out to one of its
  cover's sides for a burst and back in, from another place each time where it
  can; over low cover it fires standing. It never fires into its own cover. It
  reloads in cover. It changes cover as a matter of course: when you see into
  it, often when shot at, now and then after looking out from one place a few
  times, and when a better place turns up. It keeps a few blocks from the cover
  of its own side and does not take their places to shoot from. A shot it only
  heard sends it into cover it can look out of; it looks out the way the shot
  came from once and, seeing no one, creeps there to see. In a fight it picks
  cover from everyone it knows of, not only the one it fights, and a place to
  shoot from only where it sees you and a bullet gets through. It walks as you
  do: walking, it keeps its gun on you and steps sideways or back; running, it
  faces where it runs and holds fire. Out of sight after it has looked for you,
  it goes after you within a few seconds, to where you were last seen, then
  searches round that place.
- Mob AI: AI mobs lie down on the terms a player does (`prone`), only to fire
  lying or for a long reload, and stay down three seconds at least (two if they
  must run). In the open with you over 30 blocks off they fire lying; pinned
  down by shots flying past (three within a second) with no cover, they lie;
  behind low cover they fire standing. Never closer than 10 blocks. Lying, they
  are a crawling player's size, crawl at a third of the speed and get the
  crawling spread (`spreadCrawl`). They keep still for each burst and crawl
  between bursts, as a shot while crawling is not let go (`proneCrawlNoFire`).
- Mob AI: AI mobs aim as a person does, and never miss on purpose. They act on
  where they saw you a moment ago, lead you by the way they saw you move,
  correct their aim every few ticks, each correction a little off, and pull the
  trigger only while the spot they expect you at is on the barrel. A steady
  strafe they learn after a few swings; an uneven one they do not. Their spread
  is a player's. A shot kicks an AI mob's view as it kicks your camera: NTM's
  recoil for the gun, scaled as your camera's (`cameraScale`), with the gun's
  climb and drift that stay, less while it aims (`adsRecoil`) or lies; what is
  left it pulls back a moment after it notices.
- Mob AI: AI mobs fight in the game's teams (`/team`). One in a team fights the
  players and the AI mobs of the other teams, and players with no team; one
  with no team fights every player. Neither shoots through its own, nor takes a
  hit from its own as a threat, nor goes after the sound of its own shots.
  NTM's FBI agents take shots from FBI agents of another team. An AI mob holds
  fire while another AI mob it does not fight is in its line of fire, and moves
  when that lasts.
- Mob AI: new server settings. `aiRadius` (128 blocks, 32 to 256): further from
  every player AI mobs stand still, and go on when a player comes near.
  `aiSkill` (`recruit`, `regular`, `veteran`; `regular` by default): how late
  they see, how often and how well they correct their aim, how soon they notice
  you and whether they read a strafe. `aiRecoil` (1 by default, 0 for none):
  how strong their recoil is. `aiThreads` (2, 1 to 8): the background threads
  on which the server works out where its mobs can stand and what covers them,
  kept up to date as blocks are built, broken or blown up, so the server's own
  thread is not held up.
- Mob AI: `/armsai debug [radius]` (operators) shows the AI's cells around you
  (green for high cover that stops bullets, blue for high cover that only
  hides, yellow for low cover, grey for none; red and white bars mark the
  covered sides) and over each AI mob what it does, whom it knows of and how
  (sees, is noticing, remembers, hears), what it decided and why, its health
  and rounds, where it looks, its path and its cover. While anyone watches, or
  after `/armsai log on`, every AI mob's decisions go to
  `logs/ntm-gunfeel-debug.log`. `/armsai info` tells how many AI mobs there are
  and what their work costs. Whoever an AI dummy kills dies by an "AI dummy".

## X684

- The grenade wheel's armour line shows what a GL-54 fragment grenade does
  against armour: the armour-piercing airburst gets through it, the
  airburst and the incendiary do nothing. HE, smoke and the gases still
  show a dash.

## X683

- The GL-54's gas clouds are a pale haze now, not a bright, solid wall of
  colour: chlorine faintly yellow-green, mustard gas faintly brown, acid
  greenish grey, phosgene almost clear. Through two blocks of gas you see
  what is behind it; through five it is hazy. Only the looks changed: what
  a gas does, and how much it hides you from mobs, are as before.

## X682

- The GL-54, the mod's first gun of its own: a 20 mm grenade launcher with a
  reflex sight and a rangefinder. It is crafted from a light workers' alloy
  barrel, receiver and grip, a gun metal mechanism, a polymer stock, a vacuum
  tube and NTM's rangefinder. `gl54` (server, on); off, the gun stays in the
  world but does nothing, and a grenade already in flight falls as a dud.
- Its ammunition is a 20 mm magazine of 8 grenades, which can be mixed in any
  order:
  - Two empty magazines are crafted from a steel bolt, a gun metal plate and a
    steel shell.
  - A magazine is filled in NTM's ammo press with no recipe chosen: the empty
    magazine goes in the bottom right slot and the grenades in the others. The
    top left grenade fires first.
  - The press's list also offers ready layouts, one per kind and one mixed. A
    layout you lay out by hand is remembered by that press, up to 6; Shift+click
    one to forget it.
  - Magazines that are alike stack to 4.
- A magazine in hand:
  - Right click opens it as a row of 8 cells. The leftmost cell is the mouth:
    grenades go in and come out there, the last in comes out first.
    Shift+click moves one grenade.
  - Shift+right click unloads one magazine into the inventory and leaves an
    empty one.
  - Operators can give magazines with `/gl54mag he,he,airburst`.
- Nine grenades:
  - high-explosive, airburst, armour-piercing airburst, incendiary and smoke
    are made in the ammo press;
  - chlorine, phosgene, mustard gas and acid are made in the assembly machine,
    from the fluid and plastic.
  - The grenade wheel chooses which magazine the next reload takes.
- Airburst, armour-piercing airburst and incendiary grenades burst into
  fragments at the fuse's range: a cone along the flight and a ring across
  it, which reaches behind low cover from a burst above it. The airburst
  throws 40 + 120 fragments, the armour-piercing one 20 + 60 that pierce
  armour as NTM's 5.56 AP does, the incendiary 20 + 60 that set mobs and
  the ground on fire for a few seconds. Fragments leave small holes where
  they hit blocks (at most 24 a burst).
- A grenade leaves the barrel at 94 m/s and falls as it would on Earth, so it
  carries far but has to be aimed above a target.
- The reflex sight:
  - The red dot sits in the middle of the sight's window and glows as a real
    one does: the same by day, at night and in a cave. So do the ring, the
    arrow and the range digits.
  - The key shown in the gun's tooltip, used while aiming (the middle button
    with the mod's right-button aim), measures the range to what the dot is
    on. The reading may be off by up to half a block. Measuring into the sky
    clears it.
  - The fuse bursts the grenade at the measured range: one block past it if
    the target is a block, at it if it is a mob.
  - While aiming, the mouse wheel moves the burst up to 3 blocks nearer or
    farther.
  - A ring stays on the measured point in the world and shows where the barrel
    has to point for the grenade to reach it.
- The smoke grenade lets out a smoke cloud. Each gas grenade lets out a
  coloured cloud of its gas, which drifts and thins as the smoke does:
  - chlorine: hurts within seconds and makes you cough. A cough shakes the view
    and lets go of the aim. `gasCoughBlocksAim` (server, on); off, the cough
    only shakes the view;
  - phosgene: almost clear, and does nothing for a while before it starts to
    hurt;
  - mustard gas: also burns the skin, so only a full suit keeps it out;
  - acid: eats the protection of the armour worn in it.
  - A gas mask keeps the breathed gases out and its filter wears down while
    you breathe them. A HUD of its own shows the doses taken.
  - One grenade does not kill, but two or three in a row will.

## X611

- Volumetric smoke seen from outside no longer lies over glass and water.
  Smoke behind a pane of glass (plain or stained) or behind water was laid
  over it, as if it were in front. Now smoke behind glass or water shows
  through it, dimmed and tinted by it, and smoke in front of a pane covers
  it, to its very edge. With improved transparency, when CrankShaft is not
  installed or its backend is off, the game laid the pane over all the
  smoke, the smoke in front of it too; there, too, each now lies where it
  is.

## X607

- A ring on the water left by a shot no longer opens a hole in it as it fades.
  The ring was drawn before the water and kept the water under it from being
  drawn, so as it faded the bottom showed through it. Rings are now drawn
  after the water, with the game's translucent particles, and fade into it.
  Seen from under the surface a ring now lies over the water instead of
  behind it.

## X605

- `proneCrawlNoFire` (server, on): no shot while crawling. A shooter lying
  down (on the prone key, crawling under a trapdoor, a mob laid down) that
  moves along the ground faster than `proneCrawlSpeed` (0.25 blocks a second;
  crawling is about 1.3) does not fire: a click does nothing, not even a dry
  fire, and spends no round; a held burst stops, and a new click fires again
  once the shooter lies still. Lying still, or only turning the view, the gun
  fires as before. Aiming and reloading while crawling are not touched. A Tau
  charge let go while crawling fizzles. A gun can have its own:
  `hbm\:gun_xxx.proneCrawlNoFire = false`. Off: guns fire while crawling, as
  before.
- The drill and the charge thrower work while crawling: they are tools, and
  the mod gives them `proneCrawlNoFire = false` of their own.

## X600

- The hitbox follows worn armour as it is drawn. On a player, a mannequin or
  any mob drawn without Flywheel the armour was taken for the body and grown
  once more: the hitbox stood about a pixel off the armour all round. Under
  armour drawn by Flywheel the parts grew by a pixel as whole cubes, so the
  hitbox stood a pixel off a bare forearm or a helmet's open face, 0.6 pixels
  off leggings and 0.1 off boots. Now the drawn armour is the hitbox, where
  its texture is not clear, and the parts under it keep their size. So is a
  skull or a dragon head drawn by Flywheel; without Flywheel, and for a block
  (a pumpkin), the head still grows to their size. A shot on a helmet is still
  a shot in the head. An enchanted or trimmed piece no longer adds whole cubes
  over the armour (and over a helmet a cube 1.5 pixels off the head): its
  glint and trim are drawn on the armour and are not taken as more of it.

## X597

- Precise hitboxes on a server: a client can no longer fill the server's memory
  or its cache of model meshes. What one player may add to the cache is bounded
  (1024 meshes, 131072 triangles, a mesh turned away counting too), and so is
  what all players add together (3072 meshes, 1048576 triangles); a mesh over
  the bound, or one whose id is not the hash of its triangles, is dropped
  quietly, without an error in the log each time, and the entity whose pose
  uses it keeps its plain box. An honest client stays far below the bound.
- `/gunsmoke` on a server with smoke off names the server's file,
  `config/ntm-gunfeel-server.properties`.

## X594

- `/gunaim` is gone. With the aim key held, the aim comes back 0.3 seconds
  before a reload or an inspect ends (0.6 before the inspect of An Old Classic
  and the Sacred Dragon), as it did by default; these times are fixed in the
  mod now.
- ⚠ Breaks compatibility: the `<gun>.reaimReload` and `<gun>.reaimInspect` keys
  in `ntm-gunfeel-server.properties`, which `/gunaim` wrote, are no longer
  read.

## X592

- `beamWater` (server, on; with `beamRules`): beams lose damage in water and
  then go out. Every beam and arc `beamRules` covers (the guns', the Tauon and
  Maxwell turrets', the Tesla arcs) keeps exp(-s / `beamWaterLength`) of its
  damage after s blocks of water, and is gone where less than `beamWaterFade`
  is left: it ends there and hits nothing behind. With the defaults (2 and
  0.1), 1 block of water leaves 0.61 of the damage, 3 blocks 0.22, and a beam
  is gone after 4.6 blocks. A falling stream counts 0.15 of its path, as for
  bullets. A turret or a Tesla coil does not see a target its beam would not
  reach through water. Off: beams go through water untouched, as in NTM.
- `laserGlass` (server, on): lasers go through glass of any kind (vanilla
  glass and panes, NTM's glass, wired glass, laminate, machine windows)
  without breaking, wearing or holing it and without losing damage. With
  `beamRules`, these are the beams of the Laser Pistol, Pew Pew, Laser Rifle,
  Morning Glory and Lacunae (the infrared rounds too), the laser grenade, the
  Shredder's plasma beam (its slow drops come out where the beam stops and
  meet glass as bullets do) and the Maxwell turret; and always the flying laser
  shots of NTM's mobs: the masked man's bolt, tracer and orb, BOT Prime's and
  the UFO's bolt and laser. The Tesla Cannon and arcs, Tau, the Tauon turret,
  the N.I.4.N.I. and the Aberrator still meet glass as bullets do. A Maxwell
  without damage upgrades now sees and hits through glass.

## X589

- NTM's power armour (T-51, AJR, AJRO, RPA, NCRPA, BJ, Envsuit, HEV, FAU, DNS)
  now also halves the living spread: what walking, sprinting, jumping and a
  held-down burst add to a shot's spread. Standing still the gun is as
  accurate as without it; sneaking, crawling and aiming lower it as before. The
  chestplate is enough, charged or not. Server key `powerArmorSpread` in
  `ntm-gunfeel-server.properties` (0.5; 1 turns it off). Walking with a G3
  from the hip, for example, now spreads 2.0 degrees instead of 2.6, and a
  held-down burst 0.36 instead of 0.72.

## X587

- Lying down on X (TaCZ's crawl): a press lies down, the next gets up
  (`proneHold = true`: only while the key is held). The player takes vanilla's
  crawling pose, as under a trapdoor: a box 0.6 high, a third of the walking
  speed, the model lying, and bullets meet that model. Only on the ground; a
  jump, water, a ride or gliding gets the player up. With an NTM gun or
  without one. The key is in Controls ("NTM Reimagined Arms"); NTM keeps C for
  its jetpack and Z for its magnet. X also loads a creative hotbar with a
  number key: pressed that way it lies down too, as TaCZ's C does with its
  save.
- Lying, the spread is half the standing one (`spreadCrawl` 0.55 → 0.5, as
  TaCZ's lie against its stand), and crawling along adds no walking spread;
  this also holds crawling under a trapdoor.
- Lying, all recoil is halved (`proneRecoil`, client, 0.5 as TaCZ's crawl;
  1 = off): the camera, the gun model and NTM's recoil animation. With power
  armor both count; on a server with `cameraScaleMin`, together no lower than
  half.
- Lying, the view turns up to 45 degrees and down to 30 (`proneMaxUp`,
  `proneMaxDown`, server). Server keys `prone` and `proneWithoutGun` (both
  on) turn lying down off, or allow it only with a gun in hand.

## X584

- `beamRules`: a beam (a gun's, a turret's or a Tesla arc) stopped after
  meeting blocks 64 times no longer wears the blocks bullets fly through
  ("through") that lie past where it stopped. This came with X582, and only
  where the server's rules have bullets wear such blocks (the built-in rules
  wear none of them).

## X583

- The server now turns a kept pose of NTM's hunter chopper and plastic bag by
  the heading they were drawn at, not by their body. The game does not send a
  mob's body to the server, and a mob that stands keeps it up to 50 degrees
  off its heading. Since X478, the model of such a mob was then turned by that
  gap as well, and a standing chopper's ended up about 2 blocks off where it
  was drawn.

## X582

- `beamRules`: a beam that meets blocks more than 64 times on its way
  (pierced, broken, or a turret's own; a fence's post and rail count twice)
  now stops where it met the last of them. Before, it flew on through
  everything past them as if nothing were there, and a turret could see and
  hit a target behind them.

## X581

- `beamRules` (server, on) now also covers the Tauon and Maxwell turrets and
  the Tesla arcs (the Tesla coil, the Tesla and taint crabs, the Tesla armor).
  They see a target, and hit it, where their beam gets through blocks as a
  bullet of the same damage would: through fence gaps, through glass they can
  pierce. The target gets what is left of the damage, and blocks on the way
  wear and break by the bullet rules. A turret's shot counts where it meets the
  model (head x1.75, limbs x0.5). A Maxwell without damage upgrades is too weak
  to pierce anything. Before, any block with a box hid a target from them, and
  from the arcs even grass, flowers and torches.

## X580

- `beamRules` (server, on): NTM's beams (laser guns, Tesla Cannon, Lacunae,
  Tau, N.I.4.N.I., Aberrator, shredder shells, the laser grenade) now go
  through blocks where a bullet of the same damage would: through fence gaps
  and the empty cells of machines, piercing glass and thin wood with the same
  loss, and wearing and breaking what bullets wear and break. A beam stops on a
  block's shape, not its box, and is drawn up to where it stops. A creature
  behind a pierced block takes what is left, and blocks behind the creature a
  beam hits are left alone. Beams leave no holes and still go through water. A
  beam with an effect of its own (the Tesla Cannon's blast, the fire of the
  infrared and the Aberrator's black round, the shredder's burst) pierces
  nothing and goes off on the first block, as an explosive round. Folly's beam
  and Tau's charged shot go through blocks as before. Before, the first block
  with a box stopped every other beam.

## X577

- Dedicated servers: rounds now meet NTM's big machines by their shape as
  drawn, as in single player. Before, the server never read the machine shapes
  shipped in the jar (an error about `ClientLevel` in its log) and met the
  machines by NTM's boxes. A server with an NTM version the mod is not tested
  with no longer fails to start on the warning about it, and other warnings
  of the mod's no longer throw that error on a server.
- `npcShots`: the hunter chopper's and the cyber crab's old bullet that hits
  a creature still recovering from a hit now counts the head as more than the
  body and a limb as less, as on a fresh creature. Before, in a burst a head
  hit could do less than a body hit, and a limb hit more.
- `npcShots`: when the head and limb zones fail on the old bullet's hit, it
  hits as in NTM, with a warning in the log once. Before, the error could
  stop the server.

## X572

- A round that meets water on the edge of its surface and a side now also
  comes in through the surface when the rounding of its flight puts the side a
  hair after the surface. Before, such a round still came in through the side.
- `armArmor`: the three failures that leave an armour out of the arm are now
  counted in frames. A frame counts once, whether the armour failed on one arm
  or on both, and a frame in which it does not fail starts the count anew.
  Before, it was left out after one and a half frames, and a draw on the
  other arm in the same frame kept a broken armour in. Leaving the world while
  an armour failed no longer carries its count into the next world.

## X570

- `armArmor`: armour from another mod that fails while it is drawn on the arm
  no longer moves the armour drawn after it, and no longer crashes the game
  when it undoes more of its placing than it did. After three failures in a
  row with the same armour on, the arm leaves that armour out until you leave
  the world, with a warning in the log. An armour model that fails half drawn
  no longer leaves a part of itself on the arm; armour on the arms turns off
  after it, as before.
- A round that meets water exactly on the edge of its surface and a side now
  comes in through the surface: a round at a shallow angle skips off, and a
  fuze takes it for a hit on the water. Before, it came in through the side, as if it had
  hit a wall of water.

## X566

- A grenade or rocket that water stopped is now seen as it sinks and lies on
  the bottom, pointing the way it flew. Before, the client often did not draw
  it there at all, and when it did, one that flew east or west lay nose back.
- An error with the rounds seen in water or on the bottom is written to the
  log once and turns them off until the world or dimension is left. Before, it
  could crash the game.
- A grenade, rocket or mortar shell fired under water now leaves a gas bubble
  at the muzzle, as a bullet does. Before, it had no bubble and, as under water
  the muzzle flash is hidden, nothing showed the shot.

## X560

- An incendiary or phosphorus rocket that hits a creature in water in its
  first three ticks spares it, as NTM's rocket does in the air. Before, it
  went off there; only the grenade spares just its shooter.
- A phosphorus pellet or another round that does not set alight under water
  now hits a creature in water as a plain round of its kind does, with the
  damage water takes off. Before, it skipped that and hit as hard as in the
  air. b75_inc's small blast in water now goes through the same steps.
- An explosive round that goes off on the water surface no longer sets off
  another one sinking under the line it came down along. Before, its path was
  counted on under the surface, where the game still moves it in the tick it
  goes off.
- A rocket, grenade or explosive round whose tick ends exactly on the water
  surface goes off there in the next tick. Before, it sank as if it had
  started under water: a rocket fired 30° down that met the surface after
  exactly four blocks did this.
- Water now counts more of NTM's explosives as going off on impact: the
  turret's shells, the Daybreaker's flame, the cluster submunition, and the
  masked man's and the UFO's rockets and bolts. Before, water took them for
  plain rounds. The flame of a flamethrower, the Daybreaker's too, lays no
  lingering fire in water.
- The 5.56 mm incendiary rounds no longer set a creature alight in water, as
  the other incendiary rounds already did not.

## X555

- On a client, a tracer slowed by water stops where the server's bullet
  stopped also when the stop comes late. Before, it ran on past the bullet to
  where the client had flown it by then.
- A tracer that water stops or skips right at the start of a tick ends there,
  instead of flying on through the water.
- A tracer also stops where the server's bullet hit a creature when the stop
  comes before the client begins the part of the tracer that water or a
  ricochet goes on in. Before, that part flew on through the creature.
- A tracer that ricochets off a block in water flies on at the speed and
  damage the bullet has where it bounced, as the server's bullet does, not at
  those it had when that tick began.

## X548

- Leaving a world for the main menu no longer keeps that world in memory until
  the next one is joined: `armArmor` held on to the player of the last world.

## X547

- The hunter chopper's and the cyber crab's bullets now hit where they meet a
  creature's model, as gun bullets do: 1.75 times the damage in the head, half
  in an arm or a leg. Before they always struck the middle of the body.
- The hunter chopper's bullets now follow the mod's block rules: they break
  glass and fly on through it, and leave a hole with sparks and sound where
  they stop in a block. The new server setting `npcShots` (on by default) turns
  both changes off.
- The Jeremy turret's 240 mm shells now leave holes where they hit a block. NTM
  draws them as a model, not as a tracer, so the mod did not follow their path.
- Checked: the bullets of NTM's turrets (Sentry, Chekhov, Friendly, Jeremy) and
  of its armed mobs (the masked man's minigun, the taint crab, any mob holding
  an NTM gun) hit heads and limbs, go through glass and iron bars and leave
  holes exactly as the same round fired by a player.

## X544

- An explosive round that water stopped goes off where it sinks to only if it
  gets there within NTM's life of the round. When that ends first, the round is
  gone without a blast, as NTM removes any round in the air: most rifle and
  shotgun HE rounds live 1.5 seconds and sink about 1.3 blocks in that time,
  grenades for the 40 mm launchers live 10 seconds. The X493 notes said such a
  round went off on NTM's timer; NTM has no timed fuze for bullets.
- Explosive pellets fired straight down while standing in water, which water
  stops inside the shooter, no longer hit the shooter from inside and vanish.
  With the feet on the bottom they sink and go off on it; in deeper water they
  are gone without a blast when NTM's life of the round ends.

## X543

- Rounds seen in water are now sized to the casings NTM drops, not six times
  their real size: a bullet is as big next to its calibre's casing as the real
  bullet next to its case. A .50 BMG bullet went from 0.35 to 0.08 of a block
  (its casing is 0.135), a 5.56 mm one from 0.14 to 0.04, a 7.62 mm one from
  0.17 to 0.05, a 9 mm one from 0.09 to 0.05, buckshot from 0.05 to 0.014. The
  size is read from NTM's casing of each round. Rounds NTM drops no casing for
  (.357 Magnum, stones) are twice their real size.
- New setting `waterBodyScale` (1 by default, 0.25 to 4): the size of the
  rounds seen in water, on top of the above.

## X541

- A client and a server now need the very same build of the mod to connect.

## X539

- Smoke clouds: the operator command `/gunsmoke` lets out a dense cloud that
  fills the open space around it, about a 6-block half sphere in the open and
  farther along a corridor. It stays out of walls, shut doors and water, goes
  in through a door that opens, stays dense for about 22 seconds and is gone
  about 7 seconds after it starts to thin. The server and each client run the
  same simulation, so a cloud costs little traffic, and a player who comes
  later sees it as it is. A smoke grenade that lets one out will come later.
- Clouds are drawn as a volume that walls and mobs cut and the sky's clouds do
  not show through; inside one the screen goes grey. Client keys in
  `ntm-gunfeel.properties`: `smokeQuality` (`off`, `slices`, `low`, `medium`,
  `high` by default, `ultra`), `smokeMaxClouds` (8) and `smokeDistance` (128
  blocks). With an Iris shader pack the clouds are drawn as translucent slices.
- Server keys: `smoke` (on) lets the clouds out; `smokeBlocksMobSight` (off)
  makes mobs lose a target behind thick smoke.
- `/gunsmoke` (operators) lets out a cloud where you look or a row of them,
  clears them and shows how many there are and what they cost the server.
- ⚠ Breaks compatibility: the network protocol is now 10 (smoke packets);
  client and server need the same build.

## X517

- Water rings are white again in daylight, not grey. They were shaded like a
  mob's skin, and from above both faces of a ring got only the dim side light;
  now they are lit like particles, by the world's light alone. At noon a ring
  from above went from 103 to about 200 of 255.
- A round lying on the bottom of the water falls when the block under it is
  broken. Before, a round that had come to rest stayed hanging in the water.
- The big water particles of a shot no longer blink in their first ticks. The
  water dust of a splash showed at full strength until the first game tick
  and then dropped to a fifth of it; it now fades in smoothly. The gas bubble
  of a shot under water now moves out from the muzzle as it swells, instead of
  swelling in place for a tick and then catching up.

## X515

- Long NTM guns now bob as you walk and take the sprint pose: the
  Panzerschreck, the FIM-92 Stinger, the Tesla Cannon, the Folly and the Zebra
  Rifle were held still, as the mod took their size for a measuring error.
- Explosive pellets of one shot (12 and 10 gauge HE) no longer set each other
  off, in the air or in water. In the air bullets pass each other as in NTM:
  an explosive goes off at the touch of another bullet only when both have
  been through water on their way or sink in it.

## X510

- The arms holding a gun now wear what the player wears on the arms seen from
  outside: vanilla armour with its dye, trim and enchantment glint, NTM's
  armour (its 3D suits included), the skin's sleeve layer, and what other mods
  draw on the player's arms. It follows the arm's pose, thickness and cut, on
  pistols and rifles, at the hip and aiming. Key `armArmor` in
  `ntm-gunfeel.properties` (on by default).
- NTM's power armour (T-51, AJR, AJRO, RPA, NCRPA, BJ, Envsuit, HEV, FAU, DNS)
  halves recoil: the camera kick, the gun model's kick and NTM's own recoil
  animation. The chestplate is enough, charged or not. Key `powerArmorRecoil`
  (0.5; 1 turns it off). On a server that sets a camera recoil minimum the
  camera keeps at least half.

## X504

- F3+B: the hitbox outline of an animated mob no longer lags behind its model.
  It now shows the pose of this frame, of the last frame, or one younger than
  1/60 s. Before, a mob whose outline takes long to build (glyphids, mask man,
  tesla crab and other NTM mobs) could show a pose several frames old while
  it walked. The outline is still built in the background; a frame waits for
  it only when the one on screen would be too old. So F3+B with walking NTM
  mobs is now more expensive above 60 FPS: 10 or 30 of them at a 144 FPS cap
  went from 137 to about 105 FPS. At 60 FPS, and without F3+B, nothing
  changes.

## X498

- Bullets meeting water now splash the way it moves: a crown and spray on still
  water, a fan downstream on a slope, a burst through a waterfall, a low spray
  on a thin sheet. Rings lie on the surface and drift with the current, foam
  and bubbles rise and pop at the surface, and a skipping round splashes at
  each bounce. Nothing sinks under the surface or hangs over air, and a ring
  goes away when its water does. Off with `waterSplash = false`.
- Under water a shot has no muzzle flash. It throws a gas bubble at the muzzle
  that swells, shrinks, bounces and breaks into rising bubbles, its size set by
  the calibre. The round itself is visible in the water with a fading light
  trail, and hollow and soft points open into a mushroom as they slow.
- A round the water stopped sinks, tumbles and lies on the bottom for a while
  (on your screen only; a round that hit a block is gone, as before). Keys:
  `waterBodyMax = 400` (0 = none), `waterBodyLife = 30` (seconds).
- A blast at water shows it: on the surface a column of water with spray, rings
  and foam; under it a burst of bubbles that pushes sunk rounds aside.

## X493

- Works with Punchy! and Punchy! Moves: Punchy! no longer animates NTM guns in
  first person, and in third person Punchy! Moves keeps the arm pose NTM gives
  a gun (aiming, akimbo, left hand). Nothing changes without those mods or with
  `arms` off. Thanks to irislgtm (#2).
- Explosive NTM rounds, grenades and rockets meet water by their fuze. Hitting
  it steeper than 10° they go off on the surface; shallower they skip and go
  off at the next thing they touch. Fired under water they fly, slow down like
  any bullet and go off on a block or a mob. One that water stopped sinks at
  most a block a second and goes off where it lands, if NTM's life of the round
  lasts that long (see X544).
- In water an explosive round goes off at the first touch of anything, another
  bullet or a sinking explosive included; only pellets of one shot leave each
  other alone. In the air bullets do not touch each other.
- A blast with its centre in water reaches 1.5 times as far for mobs in the
  water, and a mob above it takes half. Blocks break as before.
- Under water an incendiary 75 bolt gives a weak blast, about a quarter of the
  explosive bolt's, and no fire; phosphorus and flares do not burn, and fire
  grenades and rockets only explode.
- Fast bullets (rifles, machine guns) now really slow down in water as they
  fly; before, they kept full speed up to the point where they stopped.
- Keys in `ntm-gunfeel-server.properties`: `waterFuze`, `waterFuzeSkipAngle`,
  `waterBlastRadius`.
- ⚠ Breaks compatibility: the network protocol is now 9 (a new packet for
  blasts at water); client and server need the same build.

## X488

- NTM bullets slow down in water, and their damage and piercing fall with the
  square of the speed; a hole in a block behind water comes out smaller. A
  pistol bullet goes through about 2.4 blocks of water, a rifle bullet 1.2, an
  armour-piercing one 1.7, a shotgun slug 2.7, buckshot 0.6, and 10 gauge DU,
  ten uranium mini-bullets, 1.3. Hollow and soft points open in water and stop
  sooner: a 9 mm JHP after 1.3 blocks, an SP after 1.8. A falling stream barely
  slows a bullet; lava and a flamethrower's fire stop where they meet.
- At a shallow angle (under 6°, 10° for grenades and rockets) a bullet skips
  off water, at most twice a flight, losing a third of its speed. A shot from
  under water follows the same rules and sounds duller and lower.
- Keys in `ntm-gunfeel-server.properties`: `waterBallistics`,
  `waterStopFraction`, `waterRangeScale`, `waterSkipAngle`, `waterMuffle`.

## X483

- A bullet mark on glass with no see-through pixels (NTM reinforced laminate
  and its pane, stained and tinted glass, their panes) is now visible from the
  other side too, through the glass, for as long as it lasts. Before, with
  holeCache on (the default), it showed from the back only during the last 3
  seconds while it fades. From the front, the translucent edge of such a mark
  no longer goes twice as dark (it did with holeCache off and, with it on, in
  the last 3 seconds).
- New setting ntmRenderFixes (on): on NTM Decentralized Edition, reinforced
  laminate and its pane, block and item, are drawn translucent, like their
  texture. NTM DE itself draws them opaque. Takes effect after a resource
  reload (F3+T); changes nothing on NTM for 26.2.

## X479

- A player in spectator mode no longer fires NTM guns or hurts mobs: the server
  does not accept gun keys from them (fire, aim, reload) or ammo choice, and
  takes the gun away as if it were removed from the hand: a reload, a burst or
  a power armour strike begun before the mode change does not go through, and
  held keys are released. Back in a normal mode, the player takes the gun out
  again. The client does not send their key presses, and they have no gun HUD:
  no NTM ammo counter (or the mod's corner panel), no NTM crosshair, no scope,
  no ammo wheel. This is a bug in NTM itself: it lets a spectator fire even
  without the mod. To go back to NTM's behaviour: `spectatorNoGuns = false` in
  `ntm-gunfeel-server.properties`.

## X478

- The server turns the outdated pose of the Hunter Chopper and the Plastic Bag
  by their heading (yRot), as NTM draws them, not by the body. The chopper,
  aiming while standing still, turns its heading while the body stays put; the
  bag's body follows the heading only in water. A turret bullet or a check
  without a shooter looked for them where they were before the turn.

## X477

- On pistols ("pistol at the hip" on) the right arm on screen is now the same
  size as the left, at the hip and in the aim: the arm's thickness takes into
  account not only how deep the hand is, but also which side of the arm faces
  the eye. In X472 the right arm at the hip still came out at 0.86–0.92 of the
  left.

## X475

- The server turns a mob's outdated pose the way NTM's renderer turns the mob:
  the Balls-O-Tron (head and segments) and the Plastic Bag the opposite way, by
  their own turn, the FBI Drone not at all, the Martian Invasion Ship together
  with its spin. Before, they were turned by the body, like vanilla mobs, and a
  turret bullet or a check without a shooter looked for the model where it was
  not. Glyphids, Mask Man, the Hunter Chopper, crabs and vanilla mobs are
  turned as before.
- The Tesla Crab and the Taint Crab do not lose their model while they shoot
  lightning: the discharge arcs (and the beams of the Martian Invasion Ship and
  the Meltdown Elemental) are no longer counted as part of the mob. Before,
  with the arcs the pose came out too big and was thrown out whole, and the
  crab was hit only by its overall box.
- Without Flywheel, the Cyber Crab's head (its shell) follows the shell's
  cubes, as with Flywheel: the legs under the shell are no longer counted as
  the head (x1.75). The X471 fix did not reach it: the shell cubes of NTM's old
  model are numbered in their own way.

## X472

- On pistols ("pistol at the hip" on) both arms are now the same size on
  screen, at the hip and in the aim, on any pistol and with any grip: the
  farther the hand is from the eye, the thicker the arm. Before, the right
  arm came out at 0.6–0.7 of the left, on long pistols (Target Pistol, LAG,
  pepperbox, laser pistols) both arms were one and a half times smaller than
  on revolvers, and in the aim the arms shrank even more. Now on all pistols
  the arms are what the right arm was on the Heavy Revolver at the hip; on
  revolvers the left arm will get smaller. Turn it off with the "Pistol arms
  by depth" switch on the "Both arms" page of the arm editor (key
  `armPistolScale`, per gun). While the hand's depth sets the thickness,
  "Thickness limit" is grey, and "Thickness base" is grey when "Arm length"
  is 0. A pistol with an NTM scope is held in its own way, and the rule does
  not apply to it. Long guns are not affected.
- New slider "Aim thickness" on the "Arm" page of the arm editor (keys
  `armAimScaleRight`, `armAimScaleLeft`, per gun): each arm's own thickness
  when the gun is aimed; between the hip and the aim the thickness changes
  smoothly. 0 is the same as "Thickness", which is the default.

## X471

- Without Flywheel, a head made of several cubes no longer takes in what lies
  between them: the top of the back and chest under the Zombie Villager's
  skull, the body next to the head of the panda, polar bear, cow, mooshroom and
  copper golem, the spikes of the guardian and elder guardian, the nautilus's
  jaws. Before, a shot there counted as a head shot (x1.75). The same for
  limbs: the body of the bogged, stray, vindicator, witch, creaking, villager
  and wandering trader between the arm cubes and leg cubes is no longer counted
  as a limb (x0.5). With Flywheel, the head and limbs already followed the
  cubes themselves.

## X469

- Without Flywheel, the head and limbs are counted for glyphids (all nine
  kinds), Mask Man (the head, and the skull when the mask has come off) and the
  Cyber Crab (the head is the shell) too. Before, without Flywheel their layout
  was thrown out: the head was counted by NTM's old height zone, and there were
  no limbs. The same for a glyphid or Mask Man made bigger or smaller by the
  `scale` attribute.
- A glyphid whose arm armour plate has been knocked off again takes half damage
  on limbs (with and without Flywheel). Before, once the arm's first plate was
  knocked off, the layout of its limbs was thrown out, and a shot at a leg or
  arm hit like a shot at the body.

## X467

- Without Flywheel, the head and limbs are counted for the wandering trader
  (the head together with the hat; before, a shot at its head counted as an arm
  hit, half damage), the piglin brute (limbs), the elder guardian (spikes and
  tail), the breeze (head), the creaking (head and limbs), and for NTM mobs the
  Golden, Nuclear, Tainted, Volatile and Phosgene Creepers, Quackos The Elder
  One, the Duck, the Parasitic Maggot (head and limbs, where they exist) and
  the Meltdown Elemental (head) too. Before, without Flywheel their layout was
  thrown out: the head was counted by NTM's old height zone, and there were no
  limbs.
- Without Flywheel, a goat's ears are also head and a zombified piglin's
  trousers are also legs, as with Flywheel.

## X464

- Without Flywheel, the head and limbs are counted for mobs with a layer over
  the model or with eyes too: the head for the drowned, stray, bogged, spider,
  cave spider, warden and enderman, the limbs for the same ones (except the
  cave spider), the villager, zombie villager and zombified piglin. Before,
  without Flywheel their layout was thrown out: the head was counted by NTM's
  old height zone, and there were no limbs.

## X463

- The head and limbs are counted with Flywheel off too (backend `flywheel:off`
  in CrankShaft's settings or with the command `/flywheel backend`, and also
  when CrankShaft itself gives up instancing on a video card): for the llama,
  carpeted llama, trader llama, hornless goat and vindicator. Before, without
  Flywheel their layout was thrown out: the head was counted by NTM's old
  height zone, and the vindicator had no limbs.
- Without Flywheel, the snow golem's pumpkin is also head, as with Flywheel.
  Without Flywheel, a goat's head is its snout and horns, and the ears are
  body.

## X460

- Arm editor: a slider that changes nothing with the current settings is still
  grey, but now instead of a number it says what it will start working with:
  "Shoulder to: with base or length 0", "Thickness limit: with base 0", "Slide
  to: with arm sliding" and so on. The full reason and the current value are in
  the tooltip.
- Sliders that used to change nothing although they were live are grey too:
  "Arm length" when the "Thickness base" of both arms is 0 (then the length is
  set by "Shoulder to"; with very thick arms the slider stays live); "Shoulder
  to" when the arm runs from the hand to the shoulder forward, not back;
  "Reload turn" and "Reload thickness" when this arm has no per-part path keys
  and no carry.

## X457

- The limbs (x0.5) of the villager, zombie villager and warden no longer
  disappear. Before, in about half the cases their layout was thrown out whole,
  depending on the villager's type (with a hat or without), its profession and
  which spots of the warden glow, and arms and legs counted as body. On the
  desert and swamp villager, whose clothes are shorter, the bottom of the robe
  counts as body, and arms and legs as limbs.

## X456

- The head and limbs are counted when a mob's model does not draw all its parts
  too: a goat without one or both horns, a snow golem without a pumpkin, a
  vindicator, evoker and illusioner when they attack, cast or aim a bow (arms
  not crossed). Before, such a layout was thrown out whole: the head was
  counted by NTM's old height zone, and pillagers lost their limbs (x0.5).
- A carpet on a plain llama's head is now head, as on a trader llama.
- Baby Minecraft and NTM mobs have their own head layout, by their own model
  (x1.75). Before, a baby's head was taken by height, and on babies of the
  donkey, mule, villager, wandering trader, drowned, zombie villager and
  zombified piglin a head hit counted as a limb hit (x0.5). A chick is one cube
  with a face, so it is all head, like a bee.

## X453

- The sliders "from hip ← →", "from hip ↓ ↑" and "from hip far" in the editor
  (O) again move pistols and revolvers at the hip, with `pistolHold` too. The
  value is taken as a share of this gun's default place: at the default the
  pistol stands where it stood, `hipX = 0` puts it in the middle of the screen
  by width, `hipY = 0` by height, a smaller `hipZ` brings it closer. The
  transition to the aim stays smooth, and in the aim itself the sliders do not
  move the pistol: the front sight stays on the crosshair.
- ⚠ Breaks compatibility: `hipX`, `hipY` and `hipZ`, which used to have no
  effect on pistols with `pistolHold`, now move them at the hip, both those
  written for a gun in `config/ntm-gunfeel-guns.properties` and the shared ones
  in `config/ntm-gunfeel.properties`, if they are not the default (0.6, 1.0,
  0.75). To get the measured place back, delete the gun's lines (or reset the
  sliders in the editor) and set the shared keys back to the default.

## X451

- Pistols and revolvers in the aim (`aimHold`, on) stand farther from the eye:
  on screen the pistol is now narrow, from the middle of the screen almost to
  the bottom edge, and does not block the view. The gun moves away only along
  the aiming line, so the front and rear sights stay on the crosshair, and
  bullets go where they went before. The place does not depend on where the
  camera looks. Long guns and guns with a scope stand in the aim as before.
  Turn it off with `aimHold = 0` in `config/ntm-gunfeel.properties`, for one
  gun with `hbm\:gun_x.aimHold = 0` in `config/ntm-gunfeel-guns.properties` or
  `/gunfeel set aimHold 0` with the gun in hand.

## X440

- Pistols and revolvers at the hip (`pistolHold`, on) are now held farther in
  front, a little right of the middle and lower, muzzle forward: on screen the
  pistol is smaller and does not block half the screen. The place is the same
  for all pistols, in shares of their length, so short and long ones stand the
  same. Going into the aim and out of it follows one smooth curve. The place at
  the hip no longer depends on where the camera looks: before, when you turned,
  the pistol slid down the screen a little and, unlike other guns, did not lag
  behind the turn.
- Walk sway and the sprint pose are on by default again, with new curves taken
  from measurements. When walking, the pistol is tilted left and sways in time
  with the steps, a long gun less; in the aim the gun barely sways. When
  sprinting, the barrel is raised and turned left. The cycle counts from the
  first step, and turns go around the middle of the gun. Turn them off for all:
  `walkSway = 0` and `sprintPose = 0` in `config/ntm-gunfeel.properties`; for
  one gun: `hbm\:gun_x.walkSway = 0` and `hbm\:gun_x.sprintPose = 0` in
  `config/ntm-gunfeel-guns.properties` or `/gunfeel set walkSway 0` and
  `/gunfeel set sprintPose 0` with the gun in hand. If the settings file was
  created by X432–X438, it already has `walkSway=0.0` and `sprintPose=0.0`, and
  the sway will stay off: delete those lines or set 1.
- In a sprint flight the gun keeps the sprint pose without swaying, and in a
  hover it stands still. The dip on a jump and on landing is fitted to the
  gun's length.

## X438

- Walk sway and the sprint pose (`walkSway`, `sprintPose`; off by default) no
  longer shake the gun in flight. The sway step now follows only the distance
  covered on the ground, so in creative flight and on an elytra the gun stays
  in place, and the sprint pose is still in a sprint flight. Walking, sprinting
  or standing is chosen once a tick, as in TaCZ; when walking crouched the gun
  does not sway.
- With `walkSway` the gun dips slightly on a jump and on landing and smoothly
  returns. The code for the jump, for choosing walking or sprinting and for its
  smoothing is taken from TaCZ (GPL-3.0), the licence and list of files are in
  `third-party/tacz.txt`. TaCZ assets are not part of the mod.

## X435

- A bullet no longer gets stuck at the joint of two neighbouring iron or copper
  bars. The game does not draw the ends of the bars where the bars meet, but a
  bullet used to hit them anyway: through that place you could hit the
  neighbouring bars, but not what is behind them. Now a bullet passes the joint
  where there is no drawn bar, just as X396 stopped putting holes there.

## X432

- The shot delay after a sprint is now on by default on all guns. Right after a
  sprint the gun does not fire until its time has passed
  (`hbm\:gun_x.sprintFireTime`: 0.08 s for pistols, 0.15 s for rifles, 0.19 s
  for heavy weapons). A shot pressed during that time goes off when the time is
  up, if the button is still held. While a shot is held or the gun is aimed,
  the sprint is cancelled. Turn it off on the server: `sprintFireDelay = false`
  in `ntm-gunfeel-server.properties`; for one gun:
  `hbm\:gun_x.sprintFireDelay = false`.
- The gun sway in time with walking and the sprint pose (X430) are off by
  default for now: the feature is still raw. Without them the gun sways with
  NTM's own bob and the vanilla arm bob, as before X430, with a left main hand
  too. Turn them on: `walkSway = 1` and `sprintPose = 1` in
  `config/ntm-gunfeel.properties`. If this file was created by X430 or X431, it
  already has `walkSway = 1.0` and `sprintPose = 1.0`, and the sway will stay
  on: to turn it off, set 0. Pistol holding (`pistolHold`) is still on.
- ⚠ Breaks compatibility: the client and the server each take the default from
  their own version of the mod. If the server is X432 or newer and the client
  is older, the delay is on the server, but the player's sprint is not
  cancelled: while they sprint, the gun does not fire. If it is the other way
  round, the sprint is cancelled, but there is no delay. Install one version,
  or have the server write `sprintFireDelay` explicitly.

## X431

- Pistols and revolvers are held as in TaCZ (on by default, except akimbo).
  From the hip the pistol stands almost on the aiming line: a little right and
  lower than in the aim, closer to the eye and looking the same way. Before, it
  stood far at the bottom right. It goes into the aim along a smooth curve and
  a little faster than before: 90 % of the way in 0.17 s instead of 0.3 s. Each
  pistol's aim point stays its own, by its front and rear sights. The Little
  Macintosh revolver with a scope is held the old way: it looks through the
  scope in the aim, and there is nothing to bring it to from the hip. With a
  left main hand (a Minecraft setting) the holding is still the old one for
  now.
- Turn it off for all: `pistolHold = 0` in `config/ntm-gunfeel.properties`; for
  one gun: `hbm\:gun_x.pistolHold = 0` in `config/ntm-gunfeel-guns.properties`
  or `/gunfeel set pistolHold 0` with the gun in hand. `hipX`, `hipY` and
  `hipZ` on pistols work only with `pistolHold = 0`, `hipZ = 1` on the laser
  pistol included.

## X430

- The sprint pose no longer takes the gun off the screen: the gun turns around
  its middle, the muzzle rises and goes left, as in TaCZ, and the shift is
  counted by the gun's length, not in pixels of the TaCZ model. Pistols and
  revolvers are held as in TaCZ: turned less and lowered less in a sprint,
  tilted more when walking. Walk sway also goes around the middle of the gun
  and does not move it about the screen.
- Gun sway in time with walking and the sprint pose are now on by default on
  all guns except akimbo. Turn them off for all: `walkSway = 0` and
  `sprintPose = 0` in `config/ntm-gunfeel.properties`; for one gun:
  `hbm\:gun_x.walkSway = 0` and `hbm\:gun_x.sprintPose = 0` in
  `config/ntm-gunfeel-guns.properties` or `/gunfeel set walkSway 0` and
  `/gunfeel set sprintPose 0` with the gun in hand. If the settings file was
  created by X400, it already has `walkSway=0.0` and `sprintPose=0.0`: those
  lines must be deleted or set to 1. With a left main hand (a Minecraft
  setting) the sway and the sprint pose do not apply for now, and the gun sways
  the old way, as in NTM.
- A gun just taken out does not sway until the mod has measured its model
  (usually one frame), and then smoothly enters the sway. Before, in the first
  frame it turned around the middle of the previous gun and could jerk.

## X416

- The "Gun arms" panel takes a third of the screen width, but not less than is
  needed to show all the labels in full. On a wide screen the buttons and
  sliders are wider, and the weapon on the right stays visible. A row of
  buttons that does not have enough width wraps to a second line.
- If on a low screen (for example 1280×720 with GUI scale "Auto") the page's
  settings do not fit, a line "Rows 1–8 of 20" with ▲ ▼ buttons appears at the
  bottom. You can also scroll with the mouse wheel. Before, the lower settings
  went off the edge of the screen.
- In the tooltip the pause key is called Space, as on the keyboard.

## X415

- The number field in "Gun arms" stops the animation and closes without changes
  if the time, animation, arm or page has changed. Before, with an animation
  running, the number could land in the next key.
- "Take at" of a carry does not accept a fractional number, for example 865.5,
  and explains that only whole milliseconds are allowed here. Before, it was
  silently rounded.
- A slider shows a number that is off its step as it is (−66.25°, 3.935 ms),
  not rounded.
- A key's time written relative to a moment is read by the game exactly as it
  was set. If this is impossible from some moment, that moment is not offered,
  and the time stays a number.

## X414

- In "Gun arms" you can type a number: right-click on a slider opens the field,
  Enter accepts, Esc closes. A comma and a point both work. Something that is
  not a number, or a number outside the slider's limits, is not accepted, and
  the field says why.
- The slider sets exactly the number that is written to the settings. Before,
  until the game restarted, it could differ in the last digit (0.35000002
  instead of 0.35). A number with five or more digits after the point (for
  example 0.42999998) is written as it is, not rounded to four digits.
- A path key on the "Approach" view now has the sliders "Approach ← →", "↓ ↑"
  and "along": the approach can be set in any direction, not only one of six
  sides. The sliders are visible when an approach is set.
- When an arm carries several parts in turn (Liberator's rounds), the "Part"
  row and the point sliders refer to the part that moves at the selected
  moment. Before, always to the first.
- A grip is written short (`0`, not `0.0`). If a grip is set by a point, the
  shares of the same arm that the player set earlier are removed: the point
  overrides them anyway.

## X413

- "Take arms from" in "Gun arms" on a weapon whose sawn-off or partial-parts
  view is held with its own grip (Mare's Leg) now gives such a view the grip of
  the weapon taken from too. Before, this view's grip became the standard one.
- "Load" does not accept a file in which a weapon's partial-parts view has
  anything set except the grip: the game does not read that.
- A hide of an arm shorter than a step (for example 5 ms) inserted with "Paste"
  stays the same length and is not stretched to the step.

## X412

- Two grips that repeated G3's grips are removed from G3 Zebra in the mod's
  settings: the Zebra's arms are taken from the G3 anyway, and it is held the
  same way.

## X411

- "Gun arms" has a new tab "File". "Take arms from": another weapon's arms
  (grip, tracks, all arm settings) are copied to this one; this can be undone.
  "Export": this weapon's arms are written to a file in the folder
  `config/ntm-gunfeel-export`, and its text is at once copied to the clipboard,
  to send in a message. "Load": this weapon's arms become what they are in the
  chosen file from that folder, newest files first. Another weapon's file or a
  file with an error is not loaded, and the tooltip says which line the error
  is in.
- On the "Key" tab a key has "Copy" and "Paste" (Ctrl+C, Ctrl+V): a copied key
  is pasted at another moment, to another arm, into another animation or to
  another weapon. Pasting over a key keeps its time.

## X410

- An arm hidden only for a reload from an empty magazine ("Hidden", "Keys: only
  with …" in "Gun arms") is now really hidden in that reload. Before, the game
  did not find such a hide, and the editor edited the general hide instead of
  it.
- "−" and "+" on the "Gun arms" sliders go all the way to the edge, even if it
  is less than a step away: a key whose neighbour is 3 ms away moves those 3
  ms. Before, the button was active but moved nothing.
- The tooltip "Keys: shared / only with …" now says that "shared" removes the
  animation variant's own keys and it plays the plain animation's keys.
## X409

- A new "Gun arms" editor: a "Gun arms" button in the weapon editor. It shows
  the hand movements of an animation and edits them on the "Key" tab. It shows
  only the animations the weapon has, and their lengths. There are buttons for
  play, pause, speed, a 10 ms step and a jump to the neighbouring key. For each
  hand there are tracks "Hidden", "By parts", "Carries", "Releases", "Part
  bypass" and "Correction" with keys. Above them a coloured bar shows what
  drives the hand at each moment, in the same order the game picks the
  movement. Grey marks where another track overrides a track, and under the
  tracks you can see when the weapon's parts move. For a weapon with shared
  hands (Heretic and Sexy, G3 A3 and G3, and others) it says who shares them.
  "Own arms" copies them to this weapon, "Shared arms" brings the shared ones
  back. There is undo and redo (Ctrl+Z, Ctrl+Y). Every button has a tooltip. A
  button that cannot be pressed now is grey, and the tooltip says why. The old
  hand movement editor stays for now (the "Arm movements (old)" button).
- In "Gun arms" you edit the grip and the hand settings while an animation
  plays. The "Grip" tab: where each hand holds the weapon (by a point of the
  model or in fractions), which part it moves with (pump, lever) and its own
  grip for a weapon variant without some parts (sawn-off). The "Arm" tab: the
  direction to the shoulder, rotation, thickness, the thickness base and how
  far the arm goes. The "Both arms" tab: the shared thickness, arm length,
  thickness limit, how far the arms turn with the weapon, wrist slide and the
  transition between animations. Every setting has a slider, "−" and "+"
  buttons and a "↺" that brings back the mod's value. A setting that affects
  nothing now is grey with the reason, for example "Thickness limit" when both
  hands have a thickness base set. Dragging a slider is undone with one "Undo".
  A grip outside the model cannot be converted to fractions and back, because
  the hand would move, and then the button is grey.
- The "Key" tab in "Gun arms" edits the key of the selected track at this
  moment. "+ Key" (Insert) adds a key that repeats the key before it, "− Key"
  (Delete) removes it. You can move the time of each key without going past its
  neighbours; a key written from a named moment stays tied to it. A "By parts"
  key: the part (or the grip), the first or last copy of it, a point on the
  part, the wrist touch and the wrist rotation, and on the "Approach" view the
  approach side, the shoulder shift and the shoulder behind the point.
  "Carries": how far the hand is on the part and where the part is (as in the
  animation, as at a given moment or at its own point). "Hidden": from which
  moment to which. "Part bypass": the angle. "Correction": the wrist shift and
  its three rotations. Entries that were not edited stay written as they were.
- The "Key" tab has the views "Key", "Approach", "Track" and "How it holds".
  "Track" edits the whole track. For "By parts" these are named moments: "+
  Moment" adds one, and the slider moves it together with all the keys written
  from it. A key can be written from a moment or as a number, and it stays in
  place either way. Here too are the visible length of the arm at the eye and
  the smooth transition to the grip. For "Carries": what the hand carries: "+
  Carry", "Carry nothing", a weapon part, an animation part (there can be
  several, the hand takes the one that moves), the moment the hand takes it,
  and a point on it. On a reload it can carry its own. "How it holds" sets the
  side the hand holds the part from, the rotation at a cartridge and an arm
  with no change of angle. For "Releases": the rotation of which part makes the
  hand let go of the weapon, and where it moves to. For "Part bypass": the
  shift of the arm outwards and down, separately on a reload. The "Releases"
  track can now be selected even when the hand releases nothing.
- If a weapon reloads from an empty magazine differently (SPAS-12), "Gun arms"
  has a separate "Reload from empty" animation, and the preview plays exactly
  that one. On the "Track" view, for the tracks "Hidden", "By parts" and
  "Carries", the line "Keys: shared / only with <part>" moves the keys into the
  animation variant where its own part moves, or makes them shared again. This
  is how the SPAS-12 keys `RELOAD/PumpGrip` are edited.
- The "Arm" tab got the arm's rotation and thickness at charging, and for the
  left hand the time until which it holds the magazine during inspect (an "On"
  or "Off" button).
- The tabs "Right", "Left" and "Arms" are gone from the weapon editor:
  everything that was on them is now in "Gun arms". "Recoil" and "Position"
  stay there.
- When a weapon with shared hands is given its own hands, editing any hand
  setting of this weapon is written to the weapon itself, not to the weapon the
  hands were shared with. This covers the grip too: own hands take the grip and
  the grips of weapon variants (sawn-off and others), and editing the grip no
  longer goes to the weapon the hands were shared with. An empty value on such
  a weapon (for example, a removed hand hiding) overrides the value of the
  shared weapon.
- The line "The arm is now driven by" no longer says "the arm follows the
  parts" if the path's part is not drawn in the model right now: the game then
  keeps the hand on the grip.

- The hand movement editor no longer spoils the hand's path when you edit.
  Before, any edit rewrote all the keys of the animation: a time from a named
  moment (`release+300` on Sexy) turned into the number `2710.0`, every key got
  the current wrist rotation, and a key without an approach side got the side
  `0,-1,0`, although the game takes `0,0,-1` for it. Now only the key you
  edited changes, and the others stay as they were written. The game and the
  editor read the gun hands with the same code, so the game shows exactly what
  the editor wrote. If an animation is written twice in a path, the editor
  opens the entry the game plays. Corrections at the same time that were not
  edited all stay. Very small and very large numbers are written without an
  exponent (`0.00001`, not `1.0E-5`). The hands on all guns did not change.
- Two keys for slim arms are removed from the minigun's built-in settings
  (`gun_minigun.slim.armRollLeft` and `gun_minigun-GunDual.slim.leftAt`). The
  mod has not read them since slim and normal arms got shared settings, so
  nothing changes in the game.
- The arm model (normal or slim) is now taken only from the player's skin. The
  `armModel` setting is removed: from the general settings, from the gun
  settings and from the editors (the buttons "Arms: …" and "Model: …"). The
  minigun no longer draws normal arms for a player with a slim skin. Slim arms
  still stand 1 pixel closer to the middle, and the settings of both models are
  shared.
- ⚠ Breaks compatibility: the `armModel` key in the player and gun settings is
  no longer read, and arms always follow the skin.

## X400

- A gun can sway in step with walking and go to the side while sprinting, as in
  TaCZ. The hands move with it, the sway is weaker when aiming, and aiming, a
  shot or an NTM animation quickly takes it out of the sprint pose. It is
  switched on per gun: `hbm\:gun_g3.walkSway = 1` and
  `hbm\:gun_g3.sprintPose = 1` in `config/ntm-gunfeel-guns.properties`, or with
  the command `/gunfeel set walkSway 1` with the gun in hand; the same keys
  without a gun name switch it on for all. Off by default. While the sway is
  on, NTM's own sway and the vanilla swing of the hand do not apply on this
  gun, and the camera sways as before.
- A server can forbid a shot right after sprinting, like `sprint_time` in TaCZ:
  `sprintFireDelay = true` in `ntm-gunfeel-server.properties` (or
  `hbm\:gun_x.sprintFireDelay = true` for one gun). While the player sprints,
  the delay grows up to the gun's time (`hbm\:gun_x.sprintFireTime`, 0.08 s for
  pistols, 0.15 s for rifles, 0.19 s for heavy weapons), and after the sprint
  it falls the same way. A shot pressed in that time is not lost: it fires when
  the delay ends, if the button is still held. With this delay the sprint is
  cancelled while a fire button is held or the gun is aimed. Off by default;
  with the delay off nothing changes, and the sprint is as in NTM.
- Worn items are part of the hitbox. Besides the drawn armour, which was
  already in the hitbox, the parts of the model under it become solid and
  thicker by the armour's thickness: helmet, chestplate and boots by 1 pixel on
  each side, leggings by 0.5. A head under a skull or a block (a pumpkin) grows
  to their drawn size, 9.5 and 10 pixels, and under a dragon head to 14.25; the
  skull and the dragon head stand on the base of the head, as they are drawn.
  The head zone grows with the head. If you change armour, the hitbox stops
  keeping the old one by the next frame. On by default;
  `modelHitboxesWorn = false` in `ntm-gunfeel-server.properties` leaves only
  the drawn armour.

## X398

- The bullet flies where the player looked in the frame of the click. The
  server knew the head's turn only from the last game tick, and NTM sends the
  press at once. So if you turned and fired in the same frame, the bullet went
  in the old direction: SPAS-12 after a 40° flick hit exactly 40° off. A burst
  lagged behind the camera by a tick, and at `/tick rate 1` by a second. Now
  before the press the client sends the turn of that frame, and while the
  trigger is held it sends the turn of every frame. The server takes it instead
  of the turn from the last tick. Switch it off with the key `clickAim=false`.
  The mod's network protocol did not change, the turn packet is an ordinary
  game one.

## X397

- With CrankShaft, a mob that has just appeared (an egg, `/summon`, a chunk
  loading) no longer flies in to its place from far away. Until the mob's first
  tick the game drew it between the world's origin and its real place: vanilla
  corrects this before drawing, but Vanillate from CrankShaft draws the mobs
  itself and skipped the correction. Now the mod makes it when Vanillate takes
  on drawing a new mob. Without CrankShaft/Flywheel nothing changes; when
  Vanillate is fixed on its side, there will be nothing to correct and the mod
  will touch nothing.

## X396

- Holes at the joint of fences no longer hang in the air. A bullet flying along
  a rail put a hole on the end of the rail at the joint of two fences, an end
  the game does not draw: it butts against the neighbour's rail. Such a hole
  hid inside the neighbour and hung in the air when the neighbouring fence was
  broken. Now there are no holes on undrawn faces. The same for stone walls and
  iron bars; glass panes did not have the bug.
- Bars and NTM's chainlink fence no longer get empty pieces of a hole with zero
  area, which drew nothing.
- For development: the joint check `runCheckClient -PfenceSeam`
  (FenceSeamCheck) builds pairs, corners and T-junctions from oak, spruce and
  chainlink fences, walls, panes and bars, and shoots along the rails and
  across the joint. Every point of every hole must lie on a drawn pixel, also
  after the neighbour was removed. The screenshots check that the holes did not
  darken the sky.

## X395

- The mod now writes its own lines to a separate file
  `logs/ntm-gunfeel-debug.log`, always, with no key. Only the mod's warnings
  and errors and one line at startup go to the game's log (the console and
  `latest.log`). The file keeps the last 8 MB and two old ones
  (`ntm-gunfeel-debug.1.log`, `.2.log`). A separate thread writes it, and
  frames do not pay for it. If you meet an error, attach this file to your
  report of it.
- For development: in dev runs (runClient, checks) all the mod's lines also go
  to the console, as before, and the stands read `latest.log`. The line rate
  limits and the `ModelHitLog.count` counters did not change.

## X393

- Cactus and bamboo break from bullets, like pumpkins, and drop as an item.
  Cactus is softer than a pumpkin and holds two bullets, and the bullet gets
  stuck in it. A bamboo stalk is cut by the very first bullet, which flies on,
  and the top of the stalk falls with it. Bullets fly through a bamboo shoot
  and sugar cane as before: there is nothing in them to stop a bullet.

## X390

- Aim on the right button. For guns with a scope (in NTM it is on the middle
  button) the right and middle buttons swapped places: the right now aims, and
  the gun's second action (switching the mode, Tau's charge and others) moved
  to the middle. Guns without a scope (SPAS-12, dual ones) keep the second
  action on the right button. Switch it off with the key
  `aimOnRightButton=false`, also for a single gun.
- The head of Mask Man is found in the second stage too, when NTM draws a skull
  in its place: a shot at the skull counts as a hit on the head.

## X381

- Machine windows by the owner's decision from the glass stand. The transparent
  places of 28 more machines and doors became empty (the bullet flies through),
  among them cargo door, assembly machine, arc furnace, flare stack, fracking
  tower, the Jeremy and Maxwell turrets and the Soyuz tower. For the torus,
  ICF, orbus and the Soyuz support, the empty part is only in some areas, and
  the rest is glass. On hephaestus window 34.1 is now glass and the rest is
  empty; the signs above the assembly factory's heads are now glass. Opaque
  pixels of the textures still stop the bullet.

## X380

- For development: on the glass stand, a right click on the highlight switches
  a machine between glass and empty; the colour changes at once, and the
  decision is written at once to `ntmgunfeel-machine-glass.txt`. A highlight
  with sub-numbers (12.1, 12.2) is switched one area at a time,
  Shift+right-click switches the whole texture, Z undoes the last one. The
  highlight is drawn only for machines in the field of view and is built from
  strips of pixels, so the stand no longer lags.
- The exception list understands a line with an area:
  `texture x0,y0,x1,y1 # reason` makes only the transparent pixels inside the
  rectangle empty (edges included), and the other transparent pixels of the
  texture stay glass.

## X379

- For development: the glass stand (`runGlassStand`). It puts in rows all NTM
  machines that have transparent pixels under the model's triangles, labels
  each with a number from the list and highlights those pixels right on the
  model: light blue where the bullet counts them as glass, red where the
  texture is in the exception list (empty). Groups of pixels of one texture get
  sub-numbers (12.1, 12.2). `-PglassStand=survey` walks through all machines
  and writes a list to `notes/glass-stand/`. It does not touch players or the
  server.

## X378

- Transparent pixels on NTM machine models are now glass, not air: a bullet no
  longer flies straight through the window of a chemical plant, but pierces the
  glass, loses a little damage, sounds and shatters like glass, and the hole
  stays on the window and is visible from both sides. The body behind the
  window stops the bullet as before. Grilles and other real gaps listed in
  `ntmgunfeel-machine-glass.txt` still let bullets through. The server key
  `bulletMachineGlass` is on by default; `false` brings back the old
  see-through windows.
- ⚠ Breaks compatibility: the bullet shapes for machines
  (`config/ntm-gunfeel-bullet-shapes.properties` and what the server sends to
  players) now carry glass faces. Earlier versions of the mod do not read such
  shapes and hit these machines by NTM's hitbox.

## X377

- For port checks: in the hand trace each hand now has three points in the
  camera's space (grip, wrist, elbow), the pose calculation branch and the
  contact point, and a hidden hand is written as a separate line. The mob check
  with the trace writes the hitbox parts and a 17×19 ray mask for each mob.
  Without `-Dntmgunfeel.trace` the game does not change.

## X375

- For port checks: the hand trace scenario (`-Dntmgunfeel.scenario=arms`
  together with `-Dntmgunfeel.trace`) plays a gun on the client frame by frame
  with a fixed step: draw, idle, a turn of the view, aiming, a shot, a burst, a
  reload and an inspect. Two runs give the same trace of hands, sway and
  recoil. Without these properties the game does not change.

## X374

- Recoil now raises the aim for good: after a shot it stays higher, a burst
  takes it up, and you have to move the mouse down. The part that stays comes
  with the camera's kick, and only the rest returns; the ±90° stop works as
  before.
- With automatic weapons the aim also drifts to the side over a burst: several
  shots to one side, then it may turn. The climb and the drift gain strength
  over the first shots of a burst, longest on machine guns.
- Gun settings: `cameraClimb` is the share of the vertical camera kick that
  stays (from 0 to 1); `cameraClimbDeg` is how many degrees stay upward per
  shot; `cameraDriftDeg` is how many degrees to the side; `cameraClimbRamp` is
  over how many shots of a burst they grow to full strength. `cameraClimbDeg`
  is needed by guns whose NTM recoil hits sometimes up and sometimes down: G3,
  AM180, Bolter, M2, miniguns, Sexy and Heretic. All of this is in the gun
  editor in the lines "camera: …"; zeros bring back the old behaviour.
- The climb is set for guns with recoil: for pistols, revolvers and shotguns it
  is small, and for submachine guns, rifles and machine guns it builds up over
  a burst. Energy weapons, flamethrowers and most grenade launchers have no
  climb.

## X373

- The random look of bullet marks (size, rotation, pattern) and the random
  deviations of the model's and camera's recoil are taken from one seed, and
  each shot has its own stream. The distributions are the same. With the same
  seed (`-Dntmgunfeel.seed=<number>`) marks and recoil repeat from run to run;
  without it the seed is new at every launch, as before.
- A block's wear from bullets on the server is forgotten after 400 ticks (20 s
  at 20 TPS), not after 20 s of real time: on pause and with slowed ticks the
  cracks no longer vanish before their time.
- For port checks: `-Dntmgunfeel.trace` writes a trace of the run (events of
  bullets, marks, recoil, hands and sway with exact numbers and game time), and
  `tools/trace_diff.py` compares two traces. Off by default and does not affect
  the game.

## X372

- Exact mob hitboxes load the game less, even without F3+B: the set of model
  parts is no longer walked every frame, and the pose checks hardly allocate
  memory. With 64 mobs the mod takes 0.17 ms of a frame instead of 0.43 ms.
- F3+B: the outlines of all mobs are drawn in one call. The new outline of an
  animated mob is finished in the background, and until it is ready the
  previous one is shown, so the outline of limbs may lag by a frame. With 64
  mobs the FPS with F3+B grew about one and a half times.
- Bullet holes cost less when there are thousands: a hole on a moving part of a
  machine does not look for its position again until the part has moved, and
  baked holes are not walked a second time per frame. With 13 thousand holes
  the frame became about 10% shorter.

## X371

- F3+B loads the game less with a large number of mobs. Model outlines are
  cached, not rebuilt every frame, and are drawn in one pass.
- The outlines of animated mobs are built faster and in parallel; the look of
  the outline did not change.
- The cracks of an iron golem no longer get separate hitbox lines and do not
  add parts to the hit shape.

## X369

- Added a left hand movement for the G3 inspect: it takes the magazine out,
  tosses it, catches it and puts it back in.
- The moment the magazine is let go can be set in the hand movement editor:
  from 350 to 1000 ms, 550 by default. The sounds and the length of the inspect
  follow it.

## X368

- Hits on moving mobs, including to the head and limbs, are counted by the pose
  the shooter saw. You no longer need to lead into empty space in front of a
  fast mob.
- The tracer ends where the server stopped the bullet in the target, and the
  marks past that point are removed.
- ⚠ Breaks compatibility: the network protocol is raised to 8. The client and
  the server must be updated together.

## X366

- Fixed bullets flying through the visible parts of copper and iron bars. For
  narrow blocks with a flat mask the client gets the exact faces and UV of the
  model; explicit path rules keep priority.
- The mod now includes the server shapes of all 288 states of iron bars and
  eight copper variants, including connections and water filling. Hits on the
  slats and flights through the gaps were checked against the real models.

## X365

- Fixed extra marks on neighbouring scaffold posts. A mark is carried across
  connected faces, unfolded around the shared edges; the distance travelled
  over the surface is counted in the mark's size. A separate parallel face no
  longer gets a repeated texture centre.
- The calculation is done when the mark is created. For dense models the search
  for neighbouring faces uses a spatial index; drawing finished marks stays in
  the cache.

## X364

- Fixed the clipping of holes on flat meshes and fences. The fallback path no
  longer picks the back face and does not merge the masks of opposite sides.
  For ordinary textures it uses an exact pixel grid, as in the main path of
  making marks.
- A mark on a cut-out texture is seen from the side of the matching face: the
  different UV of the two sides no longer lay a foreign pattern. Ordinary and
  explosive marks were checked on both sides of NTM's metal fence.

## X362

- Saving of block shapes is moved from the render thread to a background
  thread.
- The capture of machine geometry is spread across frames to reduce freezes.

## X361

- The direct damage of explosive ammo counts the head, body and limbs.
- Rockets and 40 mm grenades use the shared system of blast marks.
- The network protocol is raised to 6: the client and the server are updated
  together.

## X360

- Fixed the change of the side of the weapon's lag at a sharp turn of the
  camera.

## X359

- The weapon's lag when aiming and firing from the hip uses the calculation
  from Superb Warfare. The authorship and the GPL terms are kept in
  `third-party/`.

## X358

- Changing the hand's position, its rotation and its contact keeps the chosen
  preview time.

## X357

- Added a choice of the wrist's edge for contact with a weapon part.

## X356

- Added contact by the middle of the wrist's plane.

## X355

- The hand movement editor uses ready-made actions with position and rotation
  corrections.
