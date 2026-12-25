package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

// The arm editor has no dead control: in every state of every gun, each control that can be pressed changes
// something (and a change of the gun's settings can be undone), each one that cannot says why, and nothing on
// it speaks English.
class ArmEditorTest {
    // guns seen as a variant too (the parts they do not draw), and without a measured model
    static final Map<String, String> VARIANTS = Map.of("hbm:gun_double_barrel", "-Barrel", "hbm:gun_maresleg", "-Stock-Barrel",
            "hbm:gun_autoshotgun_heretic", "-Barrel", "hbm:gun_g3", "-Mag_Paddle-Scope-Silencer");

    // presses the action when it can be pressed
    private static void tap(ArmEditor e, String id) {
        var a = e.action(id);
        if (a != null && a.active()) a.run().run();
    }

    // every setting of the gun made its own: lengths and bases 0 first (the thickness that grows with the arm), then
    // each number a step, each part and switch once, each variant its own grip
    // each number of the page a step (down, else up)
    private static void stepAll(ArmEditor e) {
        for (var a : e.actions()) {
            String id = a.id();
            if (!id.startsWith("set.") || id.contains("armBase") || id.contains("armLength") || !id.endsWith(".minus")) continue;
            String plus = id.substring(0, id.length() - 6) + ".plus";
            if (a.active()) a.run().run();
            else tap(e, plus);
        }
    }

    private static void ownEverything(ArmEditor e) {
        for (String k : List.of("armBaseRight", "armBaseLeft", "armLength", "armPathMinLength", "armPistolScale"))
            Grips.put(e.gun, k, k.equals("armPistolScale") ? "true" : "0", false);
        Config.select(e.gun);
        for (var p : List.of(ArmEditor.Page.GRIP, ArmEditor.Page.ARM, ArmEditor.Page.BOTH))
            for (int h = 0; h < 2; h++) {
                e.page = p;
                e.hand = h;
                stepAll(e);
                tap(e, "grip.part.next");
                tap(e, "grip.variant.own");
                tap(e, "set.armSlideNearest.toggle");
                tap(e, "set.armSlide.toggle");
            }
        // the key page's track settings: a moment of its own, something carried (a second part too, its own on the
        // reload), a part the hand lets go at, the magazine in the inspect
        e.page = ArmEditor.Page.KEY;
        e.keyView = ArmEditor.KeyView.TRACK;
        for (int h = 0; h < 2; h++) {
            e.hand = h;
            e.track = ArmEditor.Track.PATH;
            e.time = e.duration() / 2F;
            if (h == 1) tap(e, "moment.add");
            // over 0, or its minus is grey on every gun once none in the jar has it set
            tap(e, "set.armPathMinLength.plus");
            tap(e, h == 0 ? "set.armRightPathAimed.toggle" : "set.armLeftPathAimed.toggle");
            if (h == 1) tap(e, "set.armPathOwnSize.toggle");
            e.track = ArmEditor.Track.CARRY;
            tap(e, "carry.add");
            tap(e, "carry.bus.add");
            tap(e, "carry.reload.own");
            e.keyView = ArmEditor.KeyView.HOLD;
            stepAll(e);
            e.keyView = ArmEditor.KeyView.TRACK;
            e.track = ArmEditor.Track.RELEASE;
            tap(e, "release.next");
            stepAll(e);
            e.track = ArmEditor.Track.AROUND;
            stepAll(e);
        }
        e.time = 0F;
        e.keyView = ArmEditor.KeyView.WHERE;
        // a key copied: pasting is there to press
        e.track = ArmEditor.Track.PATH;
        e.hand = 1;
        if (!e.keys(e.track).isEmpty()) e.time = e.keys(e.track).get(0);
        tap(e, "key.copy");
        e.time = 0F;
        e.page = ArmEditor.Page.ARM;
        tap(e, "set.armInspectReleaseMs.toggle");
        e.page = ArmEditor.Page.TIME;
        e.hand = 1;
    }

    // the guns of the quick run (test): the cheapest that between them show every control of the list at the end of
    // sweep(), a gun with no animations among them; one of them (G3 Zebra) shares its arms with another gun,
    // one (the double barrel) is seen as a variant too. Some 35 s of the six minutes the run of every gun takes
    static final Set<String> QUICK = Set.of("gunfeel:no_animations", "hbm:gun_henry", "hbm:gun_double_barrel", "hbm:gun_g3_zebra");

    // the quick run cut in QUICK_SHARDS (this and ArmEditorQuick1Test) for the test task's JVMs side by side
    static final int QUICK_SHARDS = 2;

    @Test
    void everyControlDoesSomethingOrSaysWhyNot() throws Exception {
        sweepShard(QUICK, "quick", 0, QUICK_SHARDS);
    }

    // every gun of the jar (some six minutes in one JVM) is ArmEditorAllGunsTest's, in ALL_SHARDS of the slowTest's JVMs
    // side by side; the one that finishes last checks what only the run of every gun knows
    static final int ALL_SHARDS = 6;

    // what a sweep went through and found
    record Swept(int states, int pressed, int grey, Set<String> seen, Set<String> shown, Set<String> guns) {
    }

    // shard k of n of the guns of only (null = all of them). With the sweep folder (ntmgunfeel.armSweepDir, each test
    // task's own, emptied at its start) the n JVMs share the guns as they go: heaviest first, each takes the next gun no
    // one has claimed (a file of the folder made at most once), so they end together whatever a gun costs; then each
    // writes its findings there, and the last one checks them together: every gun gone through once, the controls of
    // the list shown, and with every gun each shown control pressable somewhere. Without the folder (one shard run from
    // an IDE) the shard takes its fixed share (shardOf) and nothing is checked together.
    static void sweepShard(Set<String> only, String name, int k, int n) throws Exception {
        String dir = System.getProperty("ntmgunfeel.armSweepDir");
        var folder = dir == null ? null : java.nio.file.Path.of(dir);
        if (folder != null) java.nio.file.Files.createDirectories(folder);
        Swept s = sweep(only, k, n, folder == null ? null : folder.resolve(name + "-claims"));
        if (folder == null) return;
        List<String> lines = new ArrayList<>(List.of(s.states() + " " + s.pressed() + " " + s.grey()));
        for (String id : s.seen()) lines.add("seen " + id);
        for (String id : s.shown()) lines.add("shown " + id);
        for (String gun : s.guns()) lines.add("gun " + gun);
        var tmp = folder.resolve(name + "-" + k + "-of-" + n + ".tmp");
        java.nio.file.Files.write(tmp, lines);
        java.nio.file.Files.move(tmp, folder.resolve(name + "-" + k + "-of-" + n + ".txt"), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        int states = 0, pressed = 0, grey = 0;
        Set<String> seen = new TreeSet<>(), shown = new TreeSet<>();
        List<String> guns = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            var f = folder.resolve(name + "-" + i + "-of-" + n + ".txt");
            // not every shard done yet: the last one checks
            if (!java.nio.file.Files.exists(f)) return;
            var all = java.nio.file.Files.readAllLines(f);
            String[] c = all.get(0).split(" ");
            states += Integer.parseInt(c[0]);
            pressed += Integer.parseInt(c[1]);
            grey += Integer.parseInt(c[2]);
            for (String l : all.subList(1, all.size())) {
                String v = l.substring(l.indexOf(' ') + 1);
                if (l.startsWith("seen ")) seen.add(v);
                else if (l.startsWith("shown ")) shown.add(v);
                else guns.add(v);
            }
        }
        Collections.sort(guns);
        assertEquals(new ArrayList<>(guns(only).keySet()), guns, "the shards went through every gun once");
        System.out.println("ARMEDITOR " + name + ", all " + n + " shards: states " + states + " pressed " + pressed + " grey " + grey
                + " controls " + shown.size());
        if (only == null) checkAll(new Swept(states, pressed, grey, seen, shown, Set.copyOf(guns)));
        else {
            checkShown(shown);
            assertTrue(seen.contains("set.armPathMinLength.minus"), "the setup steps armPathMinLength up");
            assertTrue(seen.contains("set.armRightPathAimed.reset"), "the setup switches armRightPathAimed");
            assertTrue(seen.contains("set.armLeftPathAimed.reset"), "the setup switches armLeftPathAimed");
            assertTrue(seen.contains("set.armPathOwnSize.reset"), "the setup switches armPathOwnSize");
        }
    }

    // every control that was ever shown could be pressed somewhere: on some gun, so only the run of every gun knows
    private static void checkAll(Swept s) {
        var never = new TreeSet<>(s.shown());
        never.removeAll(s.seen());
        assertEquals(Set.of(), never, "shown but never pressable");
        checkShown(s.shown());
    }

    // the ways a gun is seen: as it is, as a variant, the SPAS-12 with its pump
    private static List<ArmEditor.Clips> looks(String gun, Set<String> clips) {
        List<ArmEditor.Clips> looks = new ArrayList<>(List.of(ArmClips.clips(clips)));
        if (VARIANTS.containsKey(gun)) looks.add(ArmClips.clips(clips, VARIANTS.get(gun), false));
        if (gun.equals("hbm:gun_spas12")) looks.add(ArmClips.clips(clips, "", true, true));
        return looks;
    }

    // the guns of only (null = all of them: the jar's and a gun with no animations), by id
    private static TreeMap<String, Set<String>> guns(Set<String> only) throws Exception {
        var guns = new TreeMap<>(ArmClips.jarGuns());
        guns.put("gunfeel:no_animations", Set.of());
        if (only != null) {
            guns.keySet().retainAll(only);
            assertEquals(only, guns.keySet(), "a gun of the quick run is gone from the jar");
        }
        return guns;
    }

    // the guns of shard k of n: heaviest first, each to the lightest shard so far (ties: the lower shard); the same cut
    // in every JVM
    static Set<String> shardOf(Map<String, Set<String>> guns, int k, int n) {
        if (n == 1) return guns.keySet();
        long[] load = new long[n];
        Set<String> mine = new HashSet<>();
        for (var w : heaviestFirst(guns)) {
            int least = 0;
            for (int i = 1; i < n; i++) if (load[i] < load[least]) least = i;
            load[least] += w.getValue();
            if (least == k) mine.add(w.getKey());
        }
        return mine;
    }

    // the guns with their weights, heaviest first (ties: by id): the states a fresh editor of the gun goes through
    // times its setups
    static List<Map.Entry<String, Long>> heaviestFirst(Map<String, Set<String>> guns) {
        List<Map.Entry<String, Long>> weights = new ArrayList<>();
        for (var g : guns.entrySet()) {
            long w = 0;
            for (var look : looks(g.getKey(), g.getValue())) {
                var e = new ArmEditor(g.getKey(), look);
                int setups = e.sharedWith() != null ? 4 : 2;
                long states = 0;
                for (var page : ArmEditor.Page.values()) {
                    e.page = page;
                    for (int c = 0; c < Math.max(1, e.clipList().size()); c++)
                        for (int h = 0; h < (page == ArmEditor.Page.BOTH || page == ArmEditor.Page.FILE ? 1 : 2); h++)
                            for (var t : lane(page) ? ArmEditor.Track.values() : new ArmEditor.Track[] {e.track}) {
                                e.clip = c;
                                e.hand = h;
                                e.track = t;
                                var times = new TreeSet<Float>(List.of(0F, e.duration() / 2F, (float) e.duration()));
                                if (lane(page)) times.addAll(e.keys(t));
                                states += (long) times.size() * (page == ArmEditor.Page.KEY ? ArmEditor.KeyView.values().length : 1) * 2;
                            }
                    if (!lane(page)) e.clip = 0;
                }
                w += states * setups;
            }
            weights.add(Map.entry(g.getKey(), w));
        }
        weights.sort(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        return weights;
    }

    // claims (null: shardOf's fixed share) is the folder whose files say which guns are taken
    private static Swept sweep(Set<String> only, int shard, int shards, java.nio.file.Path claims) throws Exception {
        var opened = Grips.snapshot();
        int pressed = 0, grey = 0, states = 0;
        Set<String> seen = new TreeSet<>(), shown = new TreeSet<>(), done = new TreeSet<>();
        // exports go to a folder of the test's own, all at one time; Sexy has an older file too
        ArmFiles.dir = java.nio.file.Files.createTempDirectory("arm-editor");
        var when = java.time.LocalDateTime.of(2026, 11, 5, 3, 0, 0);
        ArmEditor.clock = () -> when;
        ArmEditor.copied = null;
        String sexy = "hbm:gun_autoshotgun_sexy";
        ArmFiles.write(sexy, ArmFiles.text(sexy, sexy, sexy, "X0-dev", when.minusDays(1), Map.of()), when.minusDays(1));
        try {
            var guns = guns(only);
            Set<String> mine = claims == null ? shardOf(guns, shard, shards) : null;
            if (claims != null) java.nio.file.Files.createDirectories(claims);
            for (var w : heaviestFirst(guns)) {
                var g = Map.entry(w.getKey(), guns.get(w.getKey()));
                if (mine != null ? !mine.contains(g.getKey()) : !claim(claims, g.getKey())) continue;
                done.add(g.getKey());
                for (var look : looks(g.getKey(), g.getValue())) {
                    var e = new ArmEditor(g.getKey(), look);
                    List<java.util.function.Consumer<ArmEditor>> setups = new ArrayList<>();
                    setups.add(x -> {});
                    // an edit made: undo has something; then undone: redo has something
                    if (e.sharedWith() != null) {
                        setups.add(x -> assertTrue(x.press("arms.own")));
                        setups.add(x -> {
                            assertTrue(x.press("arms.own"));
                            assertTrue(x.press("undo"));
                        });
                    }
                    setups.add(ArmEditorTest::ownEverything);
                    for (var setup : setups) {
                        Grips.restoreUnsaved(opened);
                        var fresh = new ArmEditor(g.getKey(), look);
                        setup.accept(fresh);
                        for (var page : ArmEditor.Page.values()) {
                            fresh.page = page;
                            for (int c = 0; c < Math.max(1, fresh.clipList().size()); c++)
                                for (int h = 0; h < (page == ArmEditor.Page.BOTH || page == ArmEditor.Page.FILE ? 1 : 2); h++)
                                    for (var t : lane(page) ? ArmEditor.Track.values() : new ArmEditor.Track[] {fresh.track}) {
                                        fresh.clip = c;
                                        fresh.hand = h;
                                        fresh.track = t;
                                        var times = new TreeSet<Float>(List.of(0F, fresh.duration() / 2F, (float) fresh.duration()));
                                        if (lane(page)) times.addAll(fresh.keys(t));
                                        for (float time : times) {
                                            fresh.time = time;
                                            for (var view : page == ArmEditor.Page.KEY ? ArmEditor.KeyView.values() : new ArmEditor.KeyView[] {ArmEditor.KeyView.WHERE})
                                                for (boolean playing : new boolean[] {false, true}) {
                                                    fresh.keyView = view;
                                                    fresh.playing = playing;
                                                    states++;
                                                    int[] n = check(fresh, g.getKey(), seen, shown);
                                                    pressed += n[0];
                                                    grey += n[1];
                                                }
                                            fresh.keyView = ArmEditor.KeyView.WHERE;
                                        }
                                    }
                            // settings pages: the same for every animation, one is enough
                            if (!lane(page)) fresh.clip = 0;
                        }
                    }
                }
            }
        } finally {
            ArmEditor.copied = null;
            Grips.restoreUnsaved(opened);
            Config.select(null);
        }
        System.out.println("ARMEDITOR " + (shards > 1 ? "shard " + shard + " of " + shards + " " : "") + "states " + states + " pressed " + pressed
                + " grey " + grey + " controls " + shown.size());
        return new Swept(states, pressed, grey, seen, shown, done);
    }

    // the gun taken for this JVM, if no other took it before
    private static boolean claim(java.nio.file.Path claims, String gun) throws java.io.IOException {
        try {
            java.nio.file.Files.createFile(claims.resolve(gun.replace(':', '_')));
            return true;
        } catch (java.nio.file.FileAlreadyExistsException taken) {
            return false;
        }
    }

    // the controls every sweep must have shown
    private static void checkShown(Set<String> shown) {
        for (String id : List.of("clip.prev", "play", "time.start", "track.around", "key.next", "arms.own", "arms.shared", "undo", "redo", "reset", "close",
                "page.grip", "grip.mode", "grip.reset", "grip.part.next", "grip.variant.own", "grip.variant.common", "set.grip.2.plus",
                "set.armReachLeft.minus", "set.armMaxScale.plus", "set.armSlide.toggle", "set.armSlideNearest.reset", "set.armStretch.reset",
                "page.key", "key.add", "key.delete", "set.key.time.plus", "set.key.from.minus", "set.key.to.plus", "key.part.next", "key.nth",
                "set.key.point.0.plus", "key.contact.next", "set.key.roll.minus", "key.roll.reset", "key.view.approach", "key.view.where",
                "key.via", "key.side.next", "key.side.reset", "set.key.shoulder.2.plus", "key.follow", "set.key.weight.minus", "key.kind.next",
                "set.key.bus.plus", "set.key.angle.plus", "set.key.adjust.5.minus", "key.view.track", "key.view.hold", "moment.add", "set.moment.0.plus",
                "moment.0.delete", "key.moment.next", "set.armPathMinLength.plus", "set.armRightPathAimed.toggle", "set.armLeftPathAimed.toggle",
                "set.armPathBlend.toggle", "set.armPathOwnSize.toggle", "carry.add", "carry.delete", "carry.reload.own",
                "carry.reload.common", "carry.part.next", "carry.bus.next", "carry.bus.add", "carry.bus.delete", "set.carry.grab.plus", "set.carry.at.0.plus",
                "set.carry.dir.0.plus", "carry.dir.reset", "set.armCarryTurnLeft.plus", "set.armCarryKeepAngle.toggle", "release.next", "release.reset",
                "set.armReleaseMove.0.plus", "set.armAroundShiftReload.plus", "set.armLoadRollLeft.plus", "set.armLoadScaleLeft.reset",
                "set.armInspectReleaseMs.toggle", "set.armInspectReleaseMs.plus", "key.only.prev", "key.only.next", "page.file", "copy.from.next",
                "copy.from.take", "export.write", "load.next", "load.file", "key.copy", "key.paste"))
            assertTrue(shown.contains(id), id + " was never shown");
    }

    // the rows of buttons at the top of a settings page (ArmEditorScreen.settingsPage)
    static final Set<String> TOP = Set.of("clip.prev", "play", "clip.next", "speed", "hand.right", "hand.left", "undo", "redo", "reset", "arms.own",
            "arms.shared", "close", "key.prev", "key.next", "key.add", "key.delete", "key.view.where", "key.view.approach", "key.view.track", "key.view.hold");

    // the pages that go along the animation: every track, at every key
    private static boolean lane(ArmEditor.Page p) {
        return p == ArmEditor.Page.TIME || p == ArmEditor.Page.KEY;
    }

    // presses each control of one state; returns {pressed, grey}
    private static int[] check(ArmEditor e, String gun, Set<String> seen, Set<String> shown) {
        var before = e.state();
        var undo = e.undoCopy();
        var redo = e.redoCopy();
        var names = names(e);
        int pressed = 0, grey = 0;
        Set<String> ids = new HashSet<>();
        for (var a : e.actions()) {
            String where = gun + e.clips.variant() + " " + e.page + " " + e.clip() + " hand " + e.hand + " " + e.track + " t=" + e.time + " " + a.id();
            assertTrue(ids.add(a.id()), where + ": two controls with one id");
            shown.add(a.id());
            assertFalse(a.label().isBlank(), where + ": no label");
            assertFalse(a.hint().isBlank(), where + ": no hint");
            noEnglish(a.label(), names, where);
            noEnglish(a.hint(), names, where);
            if (!a.active()) {
                grey++;
                assertFalse(a.why().isBlank(), where + ": grey without a reason");
                noEnglish(a.why(), names, where);
                continue;
            }
            seen.add(a.id());
            a.run().run();
            pressed++;
            var after = e.state();
            assertNotEquals(before, after, where + ": pressing changed nothing");
            if (!after.data().equals(before.data())) {
                // the way back: undo, or for undo itself redo
                String back = a.id().equals("undo") ? "redo" : "undo";
                assertTrue(e.press(back), where + ": a change that cannot be undone");
                assertEquals(before.data(), e.state().data(), where + ": " + back + " did not bring the settings back");
            }
            e.restore(before, undo, redo);
            assertEquals(before, e.state(), where + ": the test could not go back");
        }
        // a settings page shows an action in its rows of buttons at the top, or in the row it belongs to
        if (e.page != ArmEditor.Page.TIME) {
            var placed = new HashSet<>(TOP);
            for (var r : e.rows()) placed.addAll(r.ids());
            for (String id : ids)
                assertTrue(id.startsWith("page.") || placed.contains(id), gun + " " + e.page + " " + e.track + " t=" + e.time + ": no place on the screen for " + id);
        }
        for (var r : e.rows()) {
            String where = gun + e.clips.variant() + " " + e.page + " hand " + e.hand + " row";
            String text = r.slider() != null ? r.slider().text() : r.text();
            assertFalse(text.isBlank() || r.hint().isBlank(), where + ": a row without text or hint");
            noEnglish(text, names, where);
            noEnglish(r.hint(), names, where);
            if (r.slider() != null && r.slider().why() != null) noEnglish(r.slider().why(), names, where);
            for (String id : r.ids()) assertTrue(ids.contains(id), where + ": a button of the row is no action: " + id);
        }
        return new int[] {pressed, grey};
    }

    // the names a text of this state may show in Latin letters; check() reads them once per state: every press there is
    // undone and checked to be, so the state, and with it these names, stays the same for every text it looks at
    record Names(String shared, List<java.util.regex.Pattern> parts) {
    }

    private static final java.util.regex.Pattern GUN_ID = java.util.regex.Pattern.compile("[a-z]+:[a-z0-9_]+"),
            PROPERTIES = java.util.regex.Pattern.compile("[A-Za-z0-9_.:-]+\\.properties"), LATIN = java.util.regex.Pattern.compile("(?s).*[A-Za-z].*");

    // no Latin letters, apart from names of guns (shown as the game names them)
    private static void noEnglish(String text, Names names, String where) {
        String t = text;
        if (names.shared() != null) t = t.replace(names.shared(), "");
        // guns (a stand-in names them by their ids) and the folder of the exports, as the game names them
        t = PROPERTIES.matcher(GUN_ID.matcher(t).replaceAll("").replace("config/" + ArmFiles.FOLDER, "")).replaceAll("");
        for (var part : names.parts()) t = part.matcher(t).replaceAll("");
        assertFalse(LATIN.matcher(t).matches(), where + ": English in «" + text + "»");
    }

    private static Names names(ArmEditor e) {
        String shared = e.sharedWith();
        // the model's part names, as the model names them, the longest first ("BarrelShort" before "Barrel")
        Config.select(e.gun);
        var parts = new ArrayList<String>(e.clips.parts());
        parts.addAll(List.of(e.clips.variant().split("-")));
        parts.addAll(List.of(Config.armPartRight, Config.armPartLeft));
        for (String src : List.of(Config.armRightPath, Config.armLeftPath))
            for (var seg : ArmRig.path(src).segments)
                for (var en : seg.entries) if (en.valid() && !en.grip()) parts.add(en.part);
        // named moments of the path ("release"), as the gun's data names them
        parts.addAll(ArmRig.pathTimes(Config.armPathTimes).keySet());
        // what the hands carry and let go at: the model's parts and NTM's buses, as they are named
        for (String src : List.of(Config.armRightCarry, Config.armLeftCarry, Config.armRightCarryReload, Config.armLeftCarryReload)) {
            var c = ArmRig.carry(src);
            if (c != null) {
                parts.add(c.part());
                parts.addAll(List.of(c.buses()));
            }
        }
        parts.addAll(List.of(Config.armReleaseRight, Config.armReleaseLeft));
        if (e.clip() != null) parts.addAll(e.clips.moves(e.clip().id()).keySet());
        parts.removeIf(String::isEmpty);
        parts.sort(Comparator.comparingInt(String::length).reversed());
        var patterns = new ArrayList<java.util.regex.Pattern>();
        for (String part : parts) patterns.add(java.util.regex.Pattern.compile("(?i)" + java.util.regex.Pattern.quote(part)));
        return new Names(shared == null ? null : e.clips.gunName(shared), patterns);
    }

    // G3's inspect: the left hand holds the magazine there, so a path the old editor wrote for it is never played
    @Test
    void aTrackTheGameNeverPlaysSaysWhatCoversIt() {
        var opened = Grips.snapshot();
        try {
            Grips.put("hbm:gun_g3", "armLeftPath", "INSPECT 0:grip 300:Rifle@0,0,0 600:grip", false);
            var e = new ArmEditor("hbm:gun_g3", ArmClips.clips(List.of("RELOAD", "INSPECT")));
            e.clip = 1;
            e.hand = 1;
            assertEquals(ArmRig.Driver.MAGAZINE, e.driver(300));
            assertEquals(3, e.keys(ArmEditor.Track.PATH).size());
            assertEquals("Всю эту дорожку перекрывает: рука держит магазин (осмотр).", e.trackNote(ArmEditor.Track.PATH));
            e.hand = 0;
            assertNull(e.trackNote(ArmEditor.Track.PATH));
            assertEquals("обходит деталь только левая рука", e.trackNote(ArmEditor.Track.AROUND));
        } finally {
            Grips.restoreUnsaved(opened);
            Config.select(null);
        }
    }

    // a gun that shares its arms (Heretic with Sexy): own arms copy the source's keys, edits then stay with the
    // gun, undo brings the shared arms back
    @Test
    void ownArmsStopWritingToTheSharedGun() {
        var opened = Grips.snapshot();
        String heretic = "hbm:gun_autoshotgun_heretic", sexy = "hbm:gun_autoshotgun_sexy";
        try {
            var e = new ArmEditor(heretic, ArmClips.clips(List.of("RELOAD")));
            assertEquals(sexy, e.sharedWith());
            String sexyPath = Grips.gunValue(sexy, "armLeftPath");
            assertNotNull(sexyPath);
            assertTrue(e.press("arms.own"));
            assertTrue(Grips.ownArms(heretic));
            Grips.put(heretic, "armLeftHide", "RELOAD 0-100", false);
            assertEquals("RELOAD 0-100", Grips.gunValue(heretic, "armLeftHide"));
            assertNotEquals("RELOAD 0-100", Grips.gunValue(sexy, "armLeftHide"), "the shared gun is untouched");
            assertEquals(sexyPath, Grips.gunValue(heretic, "armLeftPath"));
            assertTrue(e.press("undo"));
            assertFalse(Grips.ownArms(heretic));
            assertTrue(e.press("redo"));
            assertTrue(e.press("arms.shared"));
            assertFalse(Grips.ownArms(heretic));
        } finally {
            Grips.restoreUnsaved(opened);
            Config.select(null);
        }
    }
}
