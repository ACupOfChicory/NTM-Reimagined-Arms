package acup.ntmarms.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.Quality;
import acup.ntmarms.settings.Setting.Row;

/**
 * Every setting there is, the player's and the server's: the files (SettingsText), their check, the screen in the mods'
 * menu and the README's tables are made of these rows. What is not here is the mod's own and no file changes it: the
 * hands, the hold, the recoil, a gun's own keys, the numbers behind each switch.
 *
 * <p>A row says what one of its values means in the mod's own keys; the code reads those keys as ever. A setting's name
 * says what there is with it on. No switch of the player's may take away what tells of a shot, a fire or a cloud to
 * others: fire changes its look only, smoke is always drawn.
 */
public final class SettingsTable {
    private static final String LOOKS = "Looks", GUN = "Gun in hand", SCREEN = "On the screen", SOUND = "Sound";
    private static final String FIGHT = "Damage and guns", BULLETS = "Bullets", CLOUDS = "Fire, gas and smoke", BODY = "On the move",
            HIT = "Under fire", BOTS = "AI soldiers", GUARD = "Protection";

    /** The player's own: config/ntmarms/player.properties. */
    public static final List<Setting> PLAYER = rows(
            new Row(LOOKS, "quality", "Quality").choice(Quality.HIGH.id, qualities()).slider().as("quality")
                    .about("How much detail the mod draws; the low steps are for a weak computer. No step hides smoke, gas or fire."),
            new Row(LOOKS, "voxelFire", "Voxel fire").on().when("off", "voxelFire", "false")
                    .about("NTM's fire drawn as glowing cubes. Off: NTM's own flames. Damage and burning are the same."),
            new Row(LOOKS, "bulletHoles", "Bullet holes").on().when("off", "bulletHoles", "false")
                    .about("Holes and soot marks where bullets hit blocks."),
            new Row(LOOKS, "tracers", "Tracers").on().when("off", "tracers", "false")
                    .about("Thin tracers in the bullet's colours. Off: NTM's wide ones."),
            new Row(LOOKS, "hitParticles", "Hit particles").on().when("off", "particleScale", "0")
                    .old(f -> no(f, "bulletFx") || zero(f.get("particleScale")) ? "off" : null, "bulletFx", "particleScale")
                    .about("Crumbs, dust and sparks where bullets hit blocks. The sounds of hits stay."),

            new Row(GUN, "arms", "Arms on guns").on().when("off", "arms", "false")
                    .about("Your arms hold the gun with both hands. Off: the gun alone, as in NTM."),
            new Row(GUN, "cameraShake", "Camera shake").number(1F, 0F, 1F, 0.05F).percent().as("cameraShake")
                    .about("How much the view rolls from side to side with each shot. The recoil itself is not a setting."),
            new Row(GUN, "aimOnRightButton", "Aim: right button").on().when("off", "aimOnRightButton", "false")
                    .about("The right mouse button aims and the middle one is the gun's second action. Off: the other way round, as in NTM."),

            new Row(SCREEN, "hitMarker", "Hit marker").on().when("off", "hitMarker", "false")
                    .about("A mark round the crosshair and a quiet sound when your shot hurts someone: red for the head, a bell for a kill."),
            new Row(SCREEN, "damageIndicator", "Damage direction").on().when("off", "damageIndicator", "false")
                    .about("An arc round the crosshair towards where the damage you take came from."),
            new Row(SCREEN, "ammoCounter", "Ammo counter").on().when("off", "cornerHud", "false")
                    .about("The mod's ammo counter in the corner. Off: NTM's."),

            new Row(SOUND, "hitVolume", "Hit sounds").number(2F, 0F, 4F, 0.1F).percent().as("hitVolume")
                    .about("How loud bullets hitting blocks are."),
            new Row(SOUND, "botVoiceVolume", "Soldiers' voices").number(1F, 0F, 1F, 0.05F).percent().as("aiVoiceVolume")
                    .old(f -> no(f, "aiVoice") ? "0" : f.get("aiVoiceVolume"), "aiVoice")
                    .about("How loud AI soldiers' voices are, on top of the game's Voice/Speech slider."));

    /** The server's: config/ntmarms/server.properties; the players on it get them. */
    public static final List<Setting> SERVER = rows(
            new Row(FIGHT, "balance", "Balance").ours().as("balance")
                    .about("arms: guns, armour and blasts by the mod's tiers. ntm: NTM's own damage and armour. The recipes follow after /reload or a restart."),
            new Row(FIGHT, "gunRecipes", "Gun recipes").ours().when("ntm", "gunMechanismRecipes", "false")
                    .about("arms: a gun takes the mechanism of its tier. ntm: NTM's recipes. Counts after /reload or a restart."),
            new Row(FIGHT, "moreGuns", "Three more guns").off().when("on", "moreGuns", "true")
                    .about("The Mandrake, the Self-Charger and the Nauseator: their recipes and their place in the creative list. With the MechHBM mod they are there all the same. Counts when the world or the server starts again."),
            new Row(FIGHT, "modelHitboxes", "Exact hitboxes").on().when("off", "modelHitboxes", "false")
                    .about("Shots hit the model as it is drawn, the head and the limbs apart. Off: the game's plain box."),
            new Row(FIGHT, "damageCap", "Damage cap").on().when("off", "damageCap", "false")
                    .about("A shot or a blast of up to 17 HP takes all of that off a player. One of 17 to 40 takes at most 17 to 20, little by little more, so whoever is at full health lives and can answer; 40 and up kills. All that hits within a second counts together. A shot in the head has no limit. Off: nothing has one, only FAU and DNS keep their own. It is of the mod's balance: with balance = ntm it does nothing."),

            new Row(BULLETS, "bulletSpeed", "Bullet speed").number(1.6F, 0.5F, 3F, 0.1F).times().as("bulletSpeed")
                    .about("Times NTM's bullet speed."),
            new Row(BULLETS, "spread", "Spread").number(1F, 0F, 3F, 0.1F).times().as("spreadScale")
                    .about("Times the guns' spread, whatever the shooter does. 0: every shot goes straight."),
            new Row(BULLETS, "bulletsPierceMachines", "Shots through machines").off().when("on", "bulletPierceMachines", "true")
                    .about("Bullets go through machines. Off: a machine stops them."),
            new Row(BULLETS, "bulletsBreakConcrete", "Shots break concrete").off().when("on", "bulletBreakConcrete", "true")
                    .about("Heavy bullets wear concrete down until it breaks."),
            new Row(BULLETS, "water", "Shots in water").ours()
                    .when("ntm", "waterBallistics", "false", "waterFuze", "false", "waterMuffle", "false", "beamWater", "false")
                    .about("arms: water slows, stops and skips bullets and takes a beam's damage. ntm: it does nothing to them."),

            new Row(CLOUDS, "stickyNapalm", "Sticky napalm").on().when("off", "stickyNapalm", "false")
                    .about("Napalm and balefire stick to whoever they hit and to blocks, and go on burning there."),
            new Row(CLOUDS, "gas", "Gas clouds").on().when("off", "gasClouds", "false", "gasPoison", "false", "gasStir", "false")
                    .old(f -> no(f, "smoke") ? "off" : null, "smoke")
                    .about("Gas spreads as a cloud, drifts, and poisons the ground it lies on for long. Off: the GL-54's gas grenades let none out, NTM's gas is NTM's own."),
            new Row(CLOUDS, "smoke", "Smoke clouds").on().when("off", "smokeClouds", "false")
                    .old(f -> no(f, "smoke") ? "off" : null, "smoke")
                    .about("Smoke grenades and white phosphorus fill the place with thick smoke. Off: the smoke grenades let none out, NTM's phosphorus is NTM's own."),

            new Row(BODY, "prone", "Lying down").on().when("off", "prone", "false")
                    .about("Players lie down on the prone key (X)."),
            new Row(BODY, "gunWeight", "Gun weight").on().when("off", "gunWeightSlow", "false")
                    .about("Heavy guns in hand slow a player down a little."),
            new Row(BODY, "sprintFireDelay", "Delay after a sprint").on().when("off", "sprintFireDelay", "false")
                    .about("A gun needs a moment after a sprint before it fires. Off: it fires at once."),

            new Row(HIT, "suppression", "Suppression").on().when("off", "suppression", "false")
                    .about("Bullets and blasts close by darken a player's screen and muffle the other sounds."),
            new Row(HIT, "shockShells", "Shock shells").on().when("off", "shock", "false")
                    .about("The electroshock shell shakes the view and the screen of whoever it hits. Off: it only hurts."),
            new Row(HIT, "gunOverheat", "Overheating").on().when("off", "gunOverheat", "0")
                    .old(f -> no(f, "gunOverheat") || zero(f.get("gunOverheat")) ? "off" : null, "gunOverheat")
                    .about("The barrels of the M2 and the AM180 heat up from long bursts."),
            new Row(HIT, "hitKnockback", "Knockback from hits").off().when("on", "gunHitKnockback", "true")
                    .about("A gun's hit throws a player back."),
            // both ways spelled out: the default counts whatever the mod's own file of defaults has
            new Row(HIT, "hitTilt", "Tilt from hits").on().when("on", "gunHitTilt", "true").when("off", "gunHitTilt", "false")
                    .about("A gun's hit tilts a player's view."),

            new Row(BOTS, "botSkill", "Soldiers' aim").choice("regular", "recruit", "regular", "veteran").as("aiSkill")
                    .about("How well AI soldiers shoot."),
            new Row(BOTS, "botGrenades", "Soldiers' grenades").number(2F, 0F, 8F, 1F).as("aiGrenades")
                    .about("How many frag grenades an AI soldier carries."),
            new Row(BOTS, "botVoices", "Soldiers' calls").on().when("off", "aiVoices", "false")
                    .about("AI soldiers call out to each other."),
            new Row(BOTS, "aiRaidBots", "Modpack bots in the world").number(48F, 0F, 1000F, 8F).as("aiRaidBots").fileOnly()
                    .about("The most bots of a modpack's groups alive at once in the whole world. Each costs the server more than an ordinary mob."),
            new Row(BOTS, "aiRaidBotsPlayer", "Modpack bots on one player").number(24F, 0F, 1000F, 8F).as("aiRaidBotsPlayer").fileOnly()
                    .about("The most of them in the raids on one player. A raid that does not fit waits until there is room for all of it."),

            new Row(GUARD, "anticheat", "Anti-cheat").on().when("off", "anticheat", "false")
                    .about("The server checks what players' games tell it of their shots."));

    private SettingsTable() {
    }

    private static String[] qualities() {
        Quality[] all = Quality.values();
        String[] out = new String[all.length];
        for (int i = 0; i < all.length; i++) out[i] = all[i].id;
        return out;
    }

    // an old file's "no"
    private static boolean no(Map<String, String> file, String key) {
        String v = file.get(key);
        return v != null && Boolean.FALSE.equals(Setting.bool(v));
    }

    private static boolean zero(@Nullable String text) {
        try {
            return text != null && Float.parseFloat(text.trim()) == 0F;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static List<Setting> rows(Row... rows) {
        List<Setting> out = new ArrayList<>();
        for (Row r : rows) out.add(r.row());
        return Collections.unmodifiableList(out);
    }

    /** the rows the screen has: those shown but for the file's own */
    public static List<Setting> onScreen(List<Setting> table) {
        List<Setting> out = new ArrayList<>();
        for (Setting s : table) if (s.ready && s.screen) out.add(s);
        return out;
    }

    /** the rows shown: those whose code is in the mod */
    public static List<Setting> shown(List<Setting> table) {
        List<Setting> out = new ArrayList<>();
        for (Setting s : table) if (s.ready) out.add(s);
        return out;
    }

    /** the row of that name, however the letters' case is; null: there is none */
    public static @Nullable Setting find(List<Setting> table, String id) {
        for (Setting s : table) if (s.ready && s.id.equalsIgnoreCase(id)) return s;
        return null;
    }
}
