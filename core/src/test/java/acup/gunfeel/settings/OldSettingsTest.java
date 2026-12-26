package acup.gunfeel.settings;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The files of the mod before config/ntmgunfeel/: what is a setting still is carried over, the rest does not count. */
class OldSettingsTest {
    private static final String PLAYER = "ntm-gunfeel.properties", SERVER = "ntm-gunfeel-server.properties", GUNS = "ntm-gunfeel-guns.properties",
            RECOIL = "ntm-gunfeel-recoil.properties";

    @TempDir
    Path config;

    @AfterEach
    void asItWas() {
        SettingsGame.end();
    }

    private void write(String name, String... lines) throws IOException {
        Files.writeString(config.resolve(name), String.join("\n", lines) + "\n");
    }

    // what is not at its default
    private static Map<String, String> set(SettingsStore store) {
        Map<String, String> out = new TreeMap<>();
        for (Setting s : SettingsTable.shown(store.table())) if (!store.get(s).equals(s.def)) out.put(s.id, store.get(s));
        return out;
    }

    private List<Path> kept() throws IOException {
        Path old = config.resolve("ntmgunfeel/old");
        if (!Files.exists(old)) return List.of();
        List<Path> out = new ArrayList<>();
        try (Stream<Path> all = Files.walk(old)) {
            all.filter(Files::isRegularFile).sorted().forEach(out::add);
        }
        return out;
    }

    private List<String> names() throws IOException {
        List<String> out = new ArrayList<>();
        for (Path p : kept()) out.add(p.getFileName().toString());
        return out;
    }

    @Test
    void nothingOldNothingCarried() throws Exception {
        SettingsGame.start(config, false);
        assertEquals(Map.of(), set(GameSettings.PLAYER));
        assertEquals(Map.of(), set(GameSettings.SERVER));
        assertTrue(Files.exists(config.resolve("ntmgunfeel/player.properties")));
        assertTrue(Files.exists(config.resolve("ntmgunfeel/server.properties")));
        assertFalse(Files.exists(config.resolve("ntmgunfeel/old")));
        assertFalse(Files.exists(config.resolve(PLAYER)), "the old file is not made any more");
    }

    @Test
    void valuesInEverySpelling() throws Exception {
        write(PLAYER, "quality=Realism", "tracers = off", "bulletHoles: no", "arms=0", "hitMarker=FALSE", "damageIndicator=yes", "cornerHud=on",
                "aimOnRightButton=false", "cameraShake=0.50", "hitVolume=1", "aiVoiceVolume=0.4", "bulletFx=no");
        write(SERVER, "balance=NTM", "gunMechanismRecipes=no", "modelHitboxes=0", "damageCap=off", "bulletSpeed=1", "prone=No", "suppression=false",
                "gunOverheat=0", "gunHitKnockback=1", "aiSkill=Veteran", "aiGrenades=5", "smoke=off", "bulletPierceMachines=yes", "waterBallistics=false");
        byte[] player = Files.readAllBytes(config.resolve(PLAYER)), server = Files.readAllBytes(config.resolve(SERVER));
        SettingsGame.start(config, false);
        assertEquals(new TreeMap<>(Map.of("quality", "realism", "tracers", "off", "bulletHoles", "off", "arms", "off", "hitMarker", "off", "aimOnRightButton", "off",
                "cameraShake", "0.5", "hitVolume", "1", "botVoiceVolume", "0.4", "hitParticles", "off")), set(GameSettings.PLAYER));
        assertEquals(new TreeMap<>(Map.ofEntries(Map.entry("balance", "ntm"), Map.entry("gunRecipes", "ntm"), Map.entry("modelHitboxes", "off"),
                Map.entry("damageCap", "off"), Map.entry("bulletSpeed", "1"), Map.entry("prone", "off"), Map.entry("suppression", "off"),
                Map.entry("gunOverheat", "off"), Map.entry("hitKnockback", "on"), Map.entry("botSkill", "veteran"), Map.entry("botGrenades", "5"),
                Map.entry("smoke", "off"), Map.entry("gas", "off"), Map.entry("bulletsPierceMachines", "on"), Map.entry("water", "ntm"))), set(GameSettings.SERVER));
        // copies, and the old files as they were
        assertEquals(List.of(SERVER, PLAYER), names());
        assertArrayEquals(server, Files.readAllBytes(kept().get(0)));
        assertArrayEquals(player, Files.readAllBytes(kept().get(1)));
        assertArrayEquals(player, Files.readAllBytes(config.resolve(PLAYER)));
        assertArrayEquals(server, Files.readAllBytes(config.resolve(SERVER)));
        assertEquals(List.of(), GameSettings.PLAYER.problems());
        assertEquals(List.of(), GameSettings.SERVER.problems());
    }

    // slips: the default counts for the one, the others are carried; the list names what was not understood
    @Test
    void slipsCostOnlyThemselves() throws Exception {
        write(PLAYER, "tracers=flase", "cameraShake=0,5", "hitVolume=loud", "arms=false", "just words", "path=C:\\users\\nobody", "=", "quality=best");
        write(SERVER, "bulletSpeed=fast", "aiSkill=elite", "prone=off", "aiGrenades=99");
        SettingsGame.start(config, false);
        assertEquals(Map.of("arms", "off"), set(GameSettings.PLAYER));
        assertEquals(Map.of("prone", "off"), set(GameSettings.SERVER));
        assertEquals(1, GameSettings.PLAYER.problems().size());
        assertEquals(SettingsProblem.Kind.LEFT, GameSettings.PLAYER.problems().get(0).kind());
        String list = "";
        for (Path p : kept()) if (p.getFileName().toString().startsWith("not-carried")) list += Files.readString(p);
        for (String slip : new String[] {"tracers = flase", "cameraShake = 0,5", "hitVolume = loud", "quality = best", "bulletSpeed = fast", "aiSkill = elite", "aiGrenades = 99"})
            assertTrue(list.contains(slip), slip + " in\n" + list);
        assertFalse(list.contains("arms ="), list);
    }

    @Test
    void anyLetters() throws Exception {
        String text = "# громкость попаданий\nhitVolume=3\n# руки\narms=no\n";
        int n = 0;
        for (Charset c : new Charset[] {Charset.forName("windows-1251"), StandardCharsets.UTF_8, StandardCharsets.UTF_16}) for (String mark : new String[] {"", "\uFEFF"}) {
            if (c == StandardCharsets.UTF_16 && !mark.isEmpty() || c == Charset.forName("windows-1251") && !mark.isEmpty()) continue;
            Path dir = Files.createDirectories(config.resolve("game" + n++));
            Files.write(dir.resolve(PLAYER), (mark + text).getBytes(c));
            SettingsGame.start(dir, false);
            assertEquals(Map.of("hitVolume", "3", "arms", "off"), set(GameSettings.PLAYER), c + mark);
        }
    }

    // once: the player's changes in the new file are not undone by the old one, and a new file taken away starts anew
    @Test
    void carriedOnce() throws Exception {
        write(PLAYER, "arms=false");
        SettingsGame.start(config, false);
        GameSettings.PLAYER.set(SettingsTable.find(SettingsTable.PLAYER, "arms"), "on");
        SettingsGame.start(config, false);
        assertEquals(Map.of(), set(GameSettings.PLAYER));
        assertEquals(1, kept().size());
        Files.delete(config.resolve("ntmgunfeel/player.properties"));
        SettingsGame.start(config, false);
        assertEquals(Map.of(), set(GameSettings.PLAYER), "the same old file twice");
        // another old file is another matter, and its copy does not write over the first one's
        write(PLAYER, "tracers=false");
        Files.delete(config.resolve("ntmgunfeel/player.properties"));
        SettingsGame.start(config, false);
        assertEquals(Map.of("tracers", "off"), set(GameSettings.PLAYER));
        assertEquals(2, kept().size());
    }

    // no old file moves the hands, the hold, the recoil or a gun's own keys, nor the numbers behind the quality
    @Test
    void theHandsAreTheModsOwn() throws Exception {
        SettingsGame.end();
        var before = SettingsGame.players();
        String gun = "hbm:gun_maresleg";
        String key = "hbm\\:gun_maresleg";
        write(GUNS, key + ".right=9,9,9", key + ".leftAt=5,5,5", key + ".hipX=3", key + ".cameraShake=0", key + ".cameraClimb=0", key + ".armScale=3");
        write(RECOIL, "mine.kickPitch=90,1,1,1,1,1", "levershot.kickPitch=90,1,1,1,1,1", "levershot.kickPosZ=90,1,1,1,1,1");
        write(PLAYER, "hipZ=5", "modelKick=0", "cameraScale=0", "adsRecoil=0", "modelTilt=90", "armScale=2", "armStretch=9", "suppressionDarken=0", "shockGlitch=0", "smokeMaxClouds=0", "smokeDistance=8", "smokeQuality=off", "holeMax=9", "particleScale=0.1",
                "waterBodyMax=9", "enabled=false", "clickAim=false", "quality=high");
        SettingsGame.start(config, false);
        var now = SettingsGame.players();
        for (String g : before.keySet()) assertEquals(List.of(), SettingsGame.diff(before.get(g), now.get(g)), g);
        assertEquals(1, GameSettings.PLAYER.problems().size());
        assertTrue(names().containsAll(List.of(PLAYER, GUNS, RECOIL, "not-carried-ntm-gunfeel.txt")), names().toString());

        // a developer's game goes by them as ever: the editor and the stands write them
        SettingsGame.start(config, true);
        assertNotEquals(before.get(gun).get("grip"), SettingsGame.player(gun).get("grip"));
        assertEquals("5.0", SettingsGame.player(null).get("hipZ"));
        assertEquals("3.0", SettingsGame.player(gun).get("hipX"));
        assertNotEquals(before.get(gun).get("recoil kickPitch"), SettingsGame.player(gun).get("recoil kickPitch"));
    }

    // the fire's sliders: a form of its own, copied as it is and named; the player's stays where it was
    @Test
    void theFiresSlidersAreNamed() throws Exception {
        String fire = "Дизель: width=0.5 many=1\nLOD костёр: on=0\n";
        Files.writeString(config.resolve(GameSettings.FIRE_TUNE), fire);
        SettingsGame.start(config, false);
        assertEquals(Map.of(), set(GameSettings.PLAYER));
        assertEquals(List.of("not-carried-ntm-gunfeel.txt", GameSettings.FIRE_TUNE), names());
        assertEquals(fire, Files.readString(kept().get(1)));
        assertEquals(fire, Files.readString(config.resolve(GameSettings.FIRE_TUNE)));
        assertTrue(Files.readString(kept().get(0)).contains(GameSettings.FIRE_TUNE));
        assertEquals("1", GameSettings.PLAYER.problems().get(0).found());
    }

    // files that say what the mod says itself: nothing to tell the player
    @Test
    void theModsOwnValuesAreNoNews() throws Exception {
        write(RECOIL, "levershot.kickPitch = 12,0.05,0.4,0.12,0,0", "levershot.kickPosY = 1,0.045,0.35,0,0,0", "levershot.kickYaw = 4.5,0.05,0.38,0.09,0,4.5");
        write(GUNS, "hbm\\:gun_maresleg.armScale = 0.80");
        StringBuilder all = new StringBuilder();
        for (String k : acup.gunfeel.Config.keys()) all.append(k).append('=').append(acup.gunfeel.Config.codeValue(k).replace("\\", "\\\\")).append('\n');
        Files.writeString(config.resolve(PLAYER), all);
        SettingsGame.start(config, false);
        assertEquals(List.of(), GameSettings.PLAYER.problems());
        assertEquals(Map.of(), set(GameSettings.PLAYER));
        assertEquals(List.of(GUNS, RECOIL, PLAYER), names());
        // one of them changed: that one is named
        write(RECOIL, "levershot.kickPitch = 12,0.05,0.4,0.12,0,1", "levershot.kickPosY = 1,0.045,0.35,0,0,0");
        Files.delete(config.resolve("ntmgunfeel/player.properties"));
        SettingsGame.start(config, false);
        assertEquals("1", GameSettings.PLAYER.problems().get(0).found());
    }

    // the switches of the server the files do not have any more are the mod's own
    @Test
    void theServersOldFileDoesNotCount() throws Exception {
        SettingsGame.end();
        var keys = SettingsDefaultsTest.serverKeys();
        Map<String, String> before = SettingsGame.server(keys);
        List<String> lines = new ArrayList<>();
        java.util.Set<String> carried = new java.util.HashSet<>();
        for (Setting s : SettingsTable.SERVER) {
            carried.addAll(s.oldKeys);
            for (String v : SettingsTableTest.values(s)) carried.addAll(s.keys(v).keySet());
        }
        for (String k : keys) if (!carried.contains(k)) lines.add(k.replace(":", "\\:") + "=7");
        assertTrue(lines.size() > 150, lines.size() + " keys");
        write(SERVER, lines.toArray(new String[0]));
        SettingsGame.start(config, false);
        before.put("gunHitTilt", "true 1.0");
        assertEquals(List.of(), SettingsGame.diff(before, SettingsGame.server(keys)));
        SettingsGame.start(config, true);
        assertTrue(SettingsGame.diff(before, SettingsGame.server(keys)).size() > 150, "a developer's file counts");
    }
}
