package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.loader.GroupObject;
import com.hbm.render.loader.ObjMesh;
import org.junit.jupiter.api.Test;

// Every arm path the jar ships (armLeftPath / armRightPath) is read by the game whole: no entry skipped, no two at one
// time, named times from the gun's armPathTimes, each animation one NTM plays, and each part a hand goes to (and armPartLeft / armPartRight of those guns) a
// group of the gun's model, so the hand has a part to follow and does not fly off to the model's origin.
class ArmPathPartsTest {
    // the gun's model (assets/hbm/models/weapons/<name>.hbm_mesh, the mod's own GL-54 in assets/ntmgunfeel) its paths are on, "+" the second one it is drawn with
    private static final Map<String, String> MESH = Map.ofEntries(
            Map.entry("hbm:gun_aberrator", "aberrator"), Map.entry("hbm:gun_am180", "am180"), Map.entry("hbm:gun_amat", "amat"),
            Map.entry("hbm:gun_amat_penance", "amat"), Map.entry("hbm:gun_amat_subtlety", "amat"), Map.entry("hbm:gun_autoshotgun_sexy", "sexy"),
            Map.entry("hbm:gun_bolter", "bolter"), Map.entry("hbm:gun_carbine", "carbine"),
            Map.entry("hbm:gun_charge_thrower", "charge_thrower"), Map.entry("hbm:gun_congolake", "congolake"), Map.entry("hbm:gun_fatman", "fatman"),
            Map.entry("hbm:gun_debug", "lilmac"), Map.entry("hbm:gun_double_barrel", "sacred_dragon"),
            Map.entry("hbm:gun_flamer", "flamethrower"), Map.entry("hbm:gun_flamer_daybreaker", "flamethrower"),
            Map.entry("hbm:gun_flaregun", "flaregun"), Map.entry("hbm:gun_folly", "folly"),
            Map.entry("hbm:gun_fliegerfaust", "fliegerfaust"), Map.entry("hbm:gun_g3", "g3"), Map.entry("hbm:gun_greasegun", "greasegun"),
            Map.entry("hbm:gun_hangman", "hangman"), Map.entry("hbm:gun_henry", "henry"), Map.entry("hbm:gun_henry_lincoln", "henry"),
            Map.entry("hbm:gun_heavy_revolver", "lilmac"), Map.entry("hbm:gun_heavy_revolver_lilmac", "lilmac"),
            Map.entry("hbm:gun_heavy_revolver_protege", "lilmac"), Map.entry("hbm:gun_lag", "mike_hawk"),
            Map.entry("hbm:gun_laser_pistol", "laser_pistol"), Map.entry("hbm:gun_laser_pistol_morning_glory", "laser_pistol"),
            Map.entry("hbm:gun_laser_pistol_pew_pew", "laser_pistol"), Map.entry("hbm:gun_lasrifle", "lasrifle"), Map.entry("hbm:gun_light_revolver", "bio_revolver"), Map.entry("hbm:gun_light_revolver_atlas", "bio_revolver"),
            Map.entry("hbm:gun_maresleg", "maresleg"), Map.entry("hbm:gun_maresleg_broken", "maresleg"),
            Map.entry("hbm:gun_mas36", "mas36"),
            Map.entry("hbm:gun_missile_launcher", "missile_launcher"), Map.entry("hbm:gun_mk108", "mk108"),
            Map.entry("hbm:gun_panzerschreck", "panzerschreck"), Map.entry("hbm:gun_pepperbox", "pepperbox"),
            Map.entry("hbm:gun_quadro", "quadro"), Map.entry("hbm:gun_star_f", "star_f"),
            Map.entry("hbm:gun_stg77", "stg77"),
            Map.entry("hbm:gun_stinger", "stinger+panzerschreck"), Map.entry("hbm:gun_uzi", "uzi"), Map.entry("ntmgunfeel:gun_gl54", "gl54"),
            // 1.21.1's own guns
            Map.entry("ntmgunfeel:gun_mandrake", "mandrake"), Map.entry("ntmgunfeel:gun_nauseator", "nauseator"));
    private static final Set<String> OF_1211 = Set.of("mandrake", "nauseator");

    private static Properties jar() throws Exception {
        var p = new Properties();
        try (var in = ArmPathPartsTest.class.getResourceAsStream("/ntmgunfeel-guns.properties")) {
            assertNotNull(in);
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    private static String gun(String key) {
        return key.substring(0, key.lastIndexOf('.')).split("-")[0];
    }

    private static Set<String> groups(String mesh) throws Exception {
        var out = new HashSet<String>();
        for (String m : mesh.split("\\+")) {
            String of = m.equals("gl54") ? "ntmgunfeel" : "hbm";
            try (var s = OF_1211.contains(m) ? java.nio.file.Files.newInputStream(java.nio.file.Path.of("versions/1.21.1-de/src/main/resources/assets/ntmgunfeel/models/weapons/" + m + ".hbm_mesh"))
                    : ArmPathPartsTest.class.getResourceAsStream("/assets/" + of + "/models/weapons/" + m + ".hbm_mesh")) {
                assertNotNull(s, m);
                for (GroupObject g : ObjMesh.read(s, m)) out.add(g.name);
            }
        }
        return out;
    }

    @Test
    void everyPathReadsWholeOnPartsOfItsModel() throws Exception {
        var p = jar();
        var animations = new HashSet<String>();
        for (GunAnimation a : GunAnimation.values()) animations.add(a.name());
        int paths = 0;
        for (String key : new TreeSet<>(p.stringPropertyNames())) {
            String setting = key.substring(key.lastIndexOf('.') + 1);
            if (!setting.equals("armLeftPath") && !setting.equals("armRightPath")) continue;
            String value = p.getProperty(key).trim();
            if (value.isEmpty()) continue;
            String mesh = MESH.get(gun(key));
            assertNotNull(mesh, key + ": a gun with a path needs its model here");
            var parts = groups(mesh);
            String timeSrc = p.getProperty(key.substring(0, key.lastIndexOf('.')) + ".armPathTimes", "");
            var times = ArmRig.pathTimes(timeSrc);
            int written = 0;
            for (var seg : ArmRig.path(value).segments) {
                String anim = ArmRig.animation(seg.head);
                assertTrue(animations.contains(anim.split("/")[0]), key + ": " + anim + " is not an NTM animation");
                for (var e : seg.entries) {
                    assertTrue(e.valid(), key + ": unreadable " + e.text());
                    var k = e.key(times);
                    assertNotNull(k, key + ": unreadable time " + e.text());
                    if (k.part() != null && !k.part().equals(ArmsFrame.REST)) assertTrue(parts.contains(k.part()), key + ": no part " + k.part() + " in " + mesh + " " + parts);
                    written++;
                }
            }
            int read = 0;
            for (var list : ArmRig.pathKeys(value, timeSrc).values()) read += list.size();
            assertEquals(written, read, key + ": entries skipped or at one time");
            paths++;
        }
        assertTrue(paths >= 10, "paths in the jar: " + paths);
    }

    // what a man unfolds as he draws the gun does not unfold by itself: the left hand is on it from before it moves until
    // it has stopped (ms of NTM's EQUIP), and back at its grip by the end. A bipod's legs, once down, spread by themselves
    // (the Uzi's and the Grease Gun's stocks do unfold by themselves: they do it before the eye, a hand there hides them)
    @Test
    void theLeftHandUnfoldsWhatTheDrawUnfolds() throws Exception {
        var p = jar();
        for (var c : List.of(new Draw("amat", "BipodLeft", 510, 860, 1000), new Draw("amat_penance", "BipodLeft", 510, 860, 1000),
                new Draw("amat_subtlety", "BipodLeft", 510, 860, 1000), new Draw("mas36", "Stock", 510, 1000, 1200))) {
            var keys = ArmRig.pathKeys(p.getProperty("hbm:gun_" + c.gun + ".armLeftPath"), "").get("EQUIP");
            assertNotNull(keys, c.gun);
            var on = keys.stream().filter(k -> c.part.equals(k.part())).toList();
            assertEquals(2, on.size(), c.gun);
            assertTrue(on.get(0).ms() <= c.from && on.get(1).ms() >= c.to, c.gun + ": " + on);
            var last = keys.get(keys.size() - 1);
            assertTrue(last.part() == null && last.ms() <= c.end, c.gun + ": " + last);
        }
    }

    // the Flare Gun's barrel closes at 960..1150 ms of NTM's RELOAD, and the left hand is on it then
    @Test
    void theLeftHandClosesTheFlareGun() throws Exception {
        var keys = ArmRig.pathKeys(jar().getProperty("hbm:gun_flaregun.armLeftPath"), "").get("RELOAD");
        var on = keys.stream().filter(k -> "Barrel".equals(k.part())).toList();
        assertEquals(2, on.size());
        assertTrue(on.get(0).ms() <= 1000 && on.get(1).ms() >= 1150, on.toString());
    }

    private record Draw(String gun, String part, float from, float to, float end) {
    }

    @Test
    void heldPartsOfPathGunsAreOnTheirModels() throws Exception {
        var p = jar();
        for (String key : p.stringPropertyNames()) {
            String setting = key.substring(key.lastIndexOf('.') + 1), mesh = MESH.get(gun(key));
            if (mesh == null || !setting.equals("armPartLeft") && !setting.equals("armPartRight")) continue;
            String part = p.getProperty(key).trim();
            if (part.isEmpty()) continue;
            assertTrue(groups(mesh).contains(part), key + ": no part " + part + " in " + mesh);
        }
    }

    // The Lever Action Shotgun turns back until its inspection ends: a hand back on the grip before that jumps (6 degrees in
    // a frame) from its path to the hold of a gun still turned.
    @Test
    void theMareslegsHandComesBackWithTheGun() throws Exception {
        String path = jar().getProperty("hbm:gun_maresleg.armLeftPath");
        var last = ArmRig.pathKeys(path, "").get("INSPECT").getLast();
        assertEquals(XFactory12ga.LAMBDA_MARESLEG_ANIMS.apply(null, GunAnimation.INSPECT).getDuration(), last.ms(), path);
    }

    // the test above would pass with no parts read: a wrong part is caught
    @Test
    void aWrongPartIsCaught() throws Exception {
        var k = ArmRig.path("RELOAD 0:grip 100:Mag@1,2,3").segments.get(0).entries.get(1).key(Map.of());
        assertEquals("Mag", k.part());
        assertFalse(groups("fatman").contains(k.part()));
    }
}
