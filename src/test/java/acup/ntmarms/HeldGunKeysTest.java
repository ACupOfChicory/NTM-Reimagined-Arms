package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

// NTM's own Keybinds.GameplayKey.refresh, taken from its jar and run over a player, a menu and a window made here, with
// and without the mod's hook (put where MixinHeldGunKeys puts it), step by step beside what NTM NEXT 1.0.3 did: the
// fire and aim keys were down while they were held with a gun in the hand, no menu open and the window active
class HeldGunKeysTest {
    private static final int FIRE = 0, SECOND = 1, THIRD = 2, RELOAD = 3;

    // ---- what the key asks about, by the names NTM and the game use
    public static class Game {
        static final Game IT = new Game();
        public Player player = new Player();
        public Gui gui = new Gui();
        boolean active = true;

        public static Game getInstance() {
            return IT;
        }

        public boolean isWindowActive() {
            return active;
        }
    }

    public static class Player {
    }

    public static class Gui {
        Object open;

        public Object screen() {
            return open;
        }
    }

    public enum Action { PLAYER, TOOL, CRANE, GUN, ABILITY, CALCULATOR }

    public static class Keys {
        static boolean gun;
        static final List<Boolean> SENT = new ArrayList<>();

        public static boolean isGunHeld() {
            return gun;
        }

        public static void gunChanged(int index, boolean down) {
            SENT.add(down);
        }
    }

    public static class Beam {
        static boolean armed;

        public static boolean armed(Player player) {
            return armed;
        }
    }

    public static class Mapping {
        private boolean down;

        public String getKey() {
            return "key";
        }

        public boolean isUnbound() {
            return false;
        }

        public boolean isDown() {
            return down;
        }

        public void setDown(boolean down) {
            this.down = down;
        }

        public static boolean hook(boolean before, int index) {
            return HeldGunKeys.wasDown(before, index <= THIRD, Keys.isGunHeld());
        }

        public void poll() {
        }
    }

    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("net/minecraft/client/Minecraft", in("Game")), Map.entry("net/minecraft/client/player/LocalPlayer", in("Player")),
            Map.entry("net/minecraft/world/entity/player/Player", in("Player")), Map.entry("net/minecraft/client/gui/Gui", in("Gui")),
            Map.entry("net/minecraft/client/gui/screens/Screen", "java/lang/Object"), Map.entry("net/minecraft/client/KeyMapping", in("Mapping")),
            Map.entry("com/mojang/blaze3d/platform/InputConstants$Key", "java/lang/String"), Map.entry("com/hbm/client/Keybinds", in("Keys")),
            Map.entry("com/hbm/client/Keybinds$Action", in("Action")), Map.entry("com/hbm/items/weapon/sedna/SwordBeam", in("Beam")));

    private static String in(String name) {
        return "acup/ntmarms/HeldGunKeysTest$" + name;
    }

    private static int made;

    // NTM's key with setDown and refresh as they are in the jar, a constructor of its own and poll() for refresh()
    static Class<?> key(InputStream jarClass, boolean hooked) throws Exception {
        ClassNode ntm = new ClassNode();
        try (jarClass) {
            new ClassReader(jarClass).accept(ntm, ClassReader.SKIP_DEBUG);
        }
        String own = ntm.name, name = in("Key" + made++);
        ntm.methods.removeIf(m -> !m.name.equals("refresh") && !(m.name.equals("setDown") && m.desc.equals("(Z)V")));
        assertEquals(2, ntm.methods.size(), "refresh and setDown of NTM's key");
        for (var f : ntm.fields) f.access = Opcodes.ACC_PUBLIC;
        ntm.innerClasses.clear();
        ntm.nestHostClass = null;
        ntm.outerClass = null;
        if (hooked) {
            int reads = 0;
            for (MethodNode m : ntm.methods) if (m.name.equals("refresh")) for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof FieldInsnNode f) || f.getOpcode() != Opcodes.GETFIELD || !f.name.equals("heldDown")) continue;
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new FieldInsnNode(Opcodes.GETFIELD, own, "index", "I"));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, in("Mapping"), "hook", "(ZI)Z"));
                m.instructions.insert(i, call);
                reads++;
            }
            assertEquals(1, reads, "places NTM's refresh reads heldDown at");
        }
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, ntm.superName, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        MethodNode poll = new MethodNode(Opcodes.ACC_PUBLIC, "poll", "()V", null, null);
        poll.visitVarInsn(Opcodes.ALOAD, 0);
        poll.visitMethodInsn(Opcodes.INVOKESPECIAL, own, "refresh", "()V", false);
        poll.visitInsn(Opcodes.RETURN);
        ntm.methods.add(init);
        ntm.methods.add(poll);
        ntm.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        var names = new java.util.HashMap<>(NAMES);
        names.put(own, name);
        rename(ntm, names);
        ntm.accept(out);
        return MethodHandles.lookup().defineClass(out.toByteArray());
    }

    // the types named in the class, one name for another
    private static void rename(ClassNode c, Map<String, String> names) {
        c.name = names.get(c.name);
        c.superName = names.get(c.superName);
        for (var f : c.fields) f.desc = desc(f.desc, names);
        for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) {
            if (i instanceof FieldInsnNode f) {
                f.owner = names.getOrDefault(f.owner, f.owner);
                f.desc = desc(f.desc, names);
            } else if (i instanceof MethodInsnNode call) {
                call.owner = names.getOrDefault(call.owner, call.owner);
                call.desc = desc(call.desc, names);
            } else if (i instanceof TypeInsnNode type) {
                type.desc = names.getOrDefault(type.desc, type.desc);
            } else if (i instanceof FrameNode frame) {
                if (frame.local != null) frame.local.replaceAll(x -> names.containsKey(x) ? names.get(x) : x);
                if (frame.stack != null) frame.stack.replaceAll(x -> names.containsKey(x) ? names.get(x) : x);
            }
        }
    }

    private static String desc(String desc, Map<String, String> names) {
        for (var e : names.entrySet()) desc = desc.replace("L" + e.getKey() + ";", "L" + e.getValue() + ";");
        return desc;
    }

    static InputStream installed() {
        return HeldGunKeysTest.class.getResourceAsStream("/com/hbm/client/Keybinds$GameplayKey.class");
    }

    static Mapping make(Class<?> type, int index) throws Exception {
        Mapping key = (Mapping) type.getDeclaredConstructor().newInstance();
        type.getField("action").set(key, Action.GUN);
        type.getField("index").setInt(key, index);
        type.getField("downKey").set(key, key.getKey());
        Keys.SENT.clear();
        Keys.gun = true;
        Beam.armed = false;
        Game.IT.gui.open = null;
        Game.IT.active = true;
        return key;
    }

    // 1.0.3's rule: a press or a release is sent as the answer changes
    private static final class Before {
        boolean down;
        final List<Boolean> sent = new ArrayList<>();

        void look(boolean held) {
            boolean now = held && Keys.gun && Game.IT.gui.open == null && Game.IT.active;
            if (now != down) sent.add(now);
            down = now;
        }
    }

    // a player's steps drawn at random: the button, the item in the hand, a menu (the game lets every key go as it opens
    // and presses a keyboard key still held again as it closes, not a mouse button), the window; a tick after each
    static String run(Class<?> type, int index, long seed, int steps) throws Exception {
        Random random = new Random(seed);
        Mapping key = make(type, index);
        Before before = new Before();
        boolean keyboard = random.nextBoolean(), finger = false;
        StringBuilder story = new StringBuilder(keyboard ? "keyboard" : "mouse");
        for (int i = 0; i < steps; i++) {
            Game game = Game.IT;
            switch (random.nextInt(4)) {
                case 0 -> {
                    finger = !finger;
                    story.append(finger ? ", press" : ", let go");
                    if (game.gui.open == null) {
                        key.setDown(finger);
                        before.look(key.isDown());
                    }
                }
                case 1 -> {
                    Keys.gun = !Keys.gun;
                    story.append(Keys.gun ? ", gun" : ", block");
                }
                case 2 -> {
                    boolean opens = game.gui.open == null;
                    game.gui.open = opens ? "menu" : null;
                    story.append(opens ? ", menu" : ", menu closed");
                    if (opens || keyboard) key.setDown(!opens && finger);
                    before.look(key.isDown());
                }
                default -> {
                    game.active = !game.active;
                    story.append(game.active ? ", window back" : ", window away");
                }
            }
            key.poll();
            before.look(key.isDown());
            if (!before.sent.equals(Keys.SENT)) return "key " + index + ": " + story + ": 1.0.3 sent " + before.sent + ", now " + Keys.SENT;
        }
        return null;
    }

    private static String runs(Class<?> type, int index) throws Exception {
        for (long seed = 0; seed < 2000; seed++) {
            String wrong = run(type, index, seed, 14);
            if (wrong != null) return wrong;
        }
        return null;
    }

    @Test
    void theKeysThatFireAndAimAreAsIn103() throws Exception {
        Class<?> hooked = key(installed(), true);
        for (int index = FIRE; index <= THIRD; index++) assertEquals(null, runs(hooked, index));
    }

    // without the hook they are not; the day this fails NTM does it itself and MixinHeldGunKeys can go
    @Test
    void ntmAloneWantsANewPress() throws Exception {
        Class<?> ntm = key(installed(), false);
        for (int index = FIRE; index <= THIRD; index++) assertNotEquals(null, runs(ntm, index));
    }

    private static List<Boolean> blockAndBack(Class<?> type, int index) throws Exception {
        Mapping key = make(type, index);
        key.setDown(true);
        Keys.gun = false;
        key.poll();
        Keys.gun = true;
        key.poll();
        key.poll();
        return List.copyOf(Keys.SENT);
    }

    @Test
    void aGunABlockAndTheGunAgain() throws Exception {
        assertEquals(List.of(true, false, true), blockAndBack(key(installed(), true), THIRD));
        assertEquals(List.of(true, false), blockAndBack(key(installed(), false), THIRD));
    }

    @Test
    void fromGunToGunNothingIsSent() throws Exception {
        Mapping key = make(key(installed(), true), THIRD);
        key.setDown(true);
        for (int i = 0; i < 5; i++) key.poll();
        assertEquals(List.of(true), Keys.SENT);
    }

    @Test
    void theReloadKeyIsLeftToNtm() throws Exception {
        assertEquals(List.of(true, false), blockAndBack(key(installed(), true), RELOAD));
    }

    // the sword's beam: the fire key held as the sword comes into the hand does not swing it, a press does
    @Test
    void theSwordBeamWantsAPress() throws Exception {
        Mapping key = make(key(installed(), true), FIRE);
        Keys.gun = false;
        key.setDown(true);
        key.poll();
        Beam.armed = true;
        key.poll();
        assertEquals(List.of(), Keys.SENT);
        key.setDown(false);
        key.setDown(true);
        assertEquals(List.of(true), Keys.SENT);
    }
}
