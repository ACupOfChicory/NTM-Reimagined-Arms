package acup.gunfeel.reach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * No method a dedicated server can run names a class it does not have: Minecraft's and NeoForge's client, LWJGL. Such a
 * class is missed only when the method runs (a tick, a click, a packet), so loading the mod does not show it, and the dev
 * server has LWJGL on its classpath. Both versions' builds run this on their own classes.
 *
 * <p>The mod's bytecode is followed from what the server starts with (the mod's class, the common event subscribers, the
 * common mixins, Wiring(false)): calls, lambdas, static initializers of the classes used, and for a call that may be
 * overridden every override in a class made on the way. Left out: the client's branch of Dist.isClient,
 * Level.isClientSide and Wiring.client, and the handlers of packets sent to the client.
 */
class ServerReachTest {
    private static final String[] CLIENT = {"net/minecraft/client/", "com/mojang/blaze3d/", "net/neoforged/neoforge/client/", "org/lwjgl/", "com/hbm/client/"};
    private static final String MOD = "acup/gunfeel/";

    private record Call(String owner, String name, String desc) {
        @Override
        public String toString() {
            return owner.replace(MOD, "") + "." + name;
        }
    }

    private static final Call START = new Call("the server", "start", "");
    private final Map<String, ClassNode> classes = new HashMap<>();
    // each method reached and what reached it first
    private final Map<Call, Call> from = new LinkedHashMap<>();
    private final Deque<Call> todo = new ArrayDeque<>();
    private final Set<String> made = new LinkedHashSet<>();
    private final Map<String, Set<String>> called = new HashMap<>();
    private final Map<String, Set<String>> hits = new TreeMap<>();

    @Test
    void nothingTheServerRunsNamesTheClientsClasses() throws Exception {
        Path root = root(MOD + "GunFeelMod.class");
        try (var files = Files.walk(root.resolve(MOD))) {
            for (Path f : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                ClassNode n = new ClassNode();
                new ClassReader(Files.readAllBytes(f)).accept(n, ClassReader.SKIP_DEBUG);
                classes.put(n.name, n);
            }
        }
        start();
        while (!todo.isEmpty()) follow(todo.poll());
        // the walk did walk: a drop of burning fuel on the server's tick, a click in the magazine's window
        for (String m : List.of("fire/FireLumps.fall", "fire/FireLumpsMotion.step", "gl54/MagMenu.clicked", "gl54/MagSession.write"))
            assertTrue(from.keySet().stream().anyMatch(c -> c.toString().equals(m)), "not reached: " + m);
        assertTrue(from.size() > 5000, "methods reached: " + from.size());
        assertEquals("", report(), "methods a dedicated server reaches that name classes it does not have");
    }

    private static Path root(String resource) throws Exception {
        Path at = Path.of(ServerReachTest.class.getClassLoader().getResource(resource).toURI());
        for (int i = resource.split("/").length; i > 0; i--) at = at.getParent();
        return at;
    }

    private void start() throws Exception {
        for (ClassNode n : List.copyOf(classes.values())) {
            for (AnnotationNode a : annotations(n.visibleAnnotations)) {
                boolean mod = a.desc.equals("Lnet/neoforged/fml/common/Mod;"), bus = a.desc.equals("Lnet/neoforged/fml/common/EventBusSubscriber;");
                if (!mod && !bus || clientOnly(a)) continue;
                for (MethodNode m : n.methods)
                    if (mod ? m.name.equals("<init>") : annotations(m.visibleAnnotations).stream().anyMatch(x -> x.desc.endsWith("/SubscribeEvent;")))
                        reach(new Call(n.name, m.name, m.desc), START);
            }
        }
        List<String> common = new ArrayList<>();
        try (var configs = Files.newDirectoryStream(root("ntmgunfeel-heads.json"), "*.mixins.json")) {
            for (Path config : configs) common.addAll(commonMixins(Files.readString(config)));
        }
        int mixins = 0;
        for (String c : common) {
            ClassNode n = classes.get(c);
            // a mixin named and not built: the config's own checks tell
            if (n == null) continue;
            mixins++;
            made.add(c);
            for (MethodNode m : n.methods) reach(new Call(c, m.name, m.desc), START);
        }
        assertTrue(mixins > 50, "common mixins: " + mixins);
        make(MOD + "Wiring", START);
        for (MethodNode m : classes.get(MOD + "Wiring").methods) if (m.name.equals("<init>")) reach(new Call(MOD + "Wiring", m.name, m.desc), START);
    }

    private static List<AnnotationNode> annotations(List<AnnotationNode> of) {
        return of == null ? List.of() : of;
    }

    // @Mod(dist = ...) or @EventBusSubscriber(value = ...) with the client alone
    private static boolean clientOnly(AnnotationNode a) {
        if (a.values == null) return false;
        for (int i = 0; i < a.values.size(); i += 2) {
            if (!(a.values.get(i + 1) instanceof List<?> sides) || sides.isEmpty() || !(sides.get(0) instanceof String[] first) || !first[0].endsWith("/Dist;")) continue;
            return sides.stream().noneMatch(s -> ((String[]) s)[1].equals("DEDICATED_SERVER"));
        }
        return false;
    }

    private static List<String> commonMixins(String config) throws IOException {
        List<String> out = new ArrayList<>();
        Matcher p = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"").matcher(config);
        assertTrue(p.find());
        Matcher m = Pattern.compile("\"(?:mixins|server)\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(config);
        while (m.find()) for (String name : m.group(1).split(",")) {
            String c = name.replaceAll("[\\s\"]", "");
            if (!c.isEmpty()) out.add((p.group(1) + "." + c).replace('.', '/'));
        }
        return out;
    }

    private void follow(Call at) {
        MethodNode m = method(at.owner, at.name, at.desc);
        Set<AbstractInsnNode> runs = runs(m);
        Set<AbstractInsnNode> clients = packetsToTheClient(m);
        for (AbstractInsnNode i : m.instructions) {
            if (!runs.contains(i) || clients.contains(i)) continue;
            if (i instanceof MethodInsnNode x) {
                if (names(at, x.owner)) continue;
                Call to = new Call(x.owner, x.name, x.desc);
                if (x.getOpcode() == Opcodes.INVOKEVIRTUAL || x.getOpcode() == Opcodes.INVOKEINTERFACE) call(to, at);
                else reach(to, at);
            } else if (i instanceof FieldInsnNode x) {
                if (!names(at, x.owner) && (x.getOpcode() == Opcodes.GETSTATIC || x.getOpcode() == Opcodes.PUTSTATIC)) use(x.owner, at);
            } else if (i instanceof TypeInsnNode x) {
                if (!names(at, x.desc.replaceAll("^\\[+L?|;$", "")) && x.getOpcode() == Opcodes.NEW) make(x.desc, at);
            } else if (i instanceof LdcInsnNode x) {
                if (x.cst instanceof Type t && t.getSort() == Type.OBJECT) names(at, t.getInternalName());
            } else if (i instanceof InvokeDynamicInsnNode x) {
                for (Object arg : x.bsmArgs) if (arg instanceof Handle h && !names(at, h.getOwner())) {
                    if (h.getTag() == Opcodes.H_NEWINVOKESPECIAL) make(h.getOwner(), at);
                    call(new Call(h.getOwner(), h.getName(), h.getDesc()), at);
                }
            }
        }
    }

    // is it a class the server does not have (noted then)
    private boolean names(Call at, String type) {
        for (String c : CLIENT) if (type.startsWith(c)) {
            hits.computeIfAbsent(path(at), k -> new TreeSet<>()).add(type);
            return true;
        }
        return false;
    }

    private String path(Call at) {
        StringBuilder out = new StringBuilder();
        for (Call c = at; c != null; c = from.get(c)) out.append(out.isEmpty() ? "" : " < ").append(c);
        return out.toString();
    }

    private String report() {
        StringBuilder out = new StringBuilder();
        hits.forEach((path, types) -> out.append(types).append(" in ").append(path).append('\n'));
        return out.toString();
    }

    private MethodNode method(String owner, String name, String desc) {
        ClassNode c = classes.get(owner);
        if (c != null) for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private void reach(Call to, Call by) {
        if (!classes.containsKey(to.owner)) return;
        use(to.owner, by);
        String o = to.owner;
        while (classes.containsKey(o) && method(o, to.name, to.desc) == null) o = classes.get(o).superName;
        if (classes.containsKey(o)) add(new Call(o, to.name, to.desc), by);
    }

    private void add(Call c, Call by) {
        if (from.containsKey(c)) return;
        from.put(c, by);
        todo.add(c);
    }

    // a class used: loaded with what it extends, its static initializers run
    private void use(String type, Call by) {
        for (ClassNode n = classes.get(type); n != null; n = classes.get(n.superName)) {
            if (by != START) {
                names(by, n.superName);
                for (String i : n.interfaces) names(by, i);
            }
            if (method(n.name, "<clinit>", "()V") != null) add(new Call(n.name, "<clinit>", "()V"), by);
        }
    }

    // a call that may be overridden: in the classes made so far, and in those made later (make)
    private void call(Call to, Call by) {
        reach(to, by);
        if (!called.computeIfAbsent(to.name + to.desc, k -> new LinkedHashSet<>()).add(to.owner)) return;
        for (String c : List.copyOf(made)) if (extend(c, to.owner)) reach(new Call(c, to.name, to.desc), by);
    }

    private void make(String type, Call by) {
        if (!classes.containsKey(type) || !made.add(type)) return;
        use(type, by);
        boolean outside = extendsTheGames(type);
        for (ClassNode n = classes.get(type); n != null; n = classes.get(n.superName)) for (MethodNode m : n.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0 || m.name.startsWith("<")) continue;
            // of a class of the game's or a library's: they may call any of its methods
            if (outside || called.getOrDefault(m.name + m.desc, Set.of()).stream().anyMatch(o -> extend(type, o))) reach(new Call(type, m.name, m.desc), by);
        }
    }

    private boolean extend(String type, String of) {
        for (ClassNode n = classes.get(type); n != null; n = classes.get(n.superName)) {
            if (n.name.equals(of) || of.equals(n.superName)) return true;
            for (String i : n.interfaces) if (i.equals(of) || extend(i, of)) return true;
        }
        return false;
    }

    private boolean extendsTheGames(String type) {
        for (ClassNode n = classes.get(type); n != null; n = classes.get(n.superName)) {
            if (!classes.containsKey(n.superName) && !Set.of("java/lang/Object", "java/lang/Record", "java/lang/Enum").contains(n.superName)) return true;
            for (String i : n.interfaces) if (!classes.containsKey(i) || extendsTheGames(i)) return true;
        }
        return false;
    }

    // the handlers given to playToClient: the lambda last made before each such call
    private static Set<AbstractInsnNode> packetsToTheClient(MethodNode m) {
        Set<AbstractInsnNode> out = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AbstractInsnNode i : m.instructions) {
            if (!(i instanceof MethodInsnNode x) || !x.name.equals("playToClient") || !x.desc.contains("IPayloadHandler")) continue;
            AbstractInsnNode h = i.getPrevious();
            while (h != null && !(h instanceof InvokeDynamicInsnNode) && !(h instanceof MethodInsnNode)) h = h.getPrevious();
            if (h instanceof InvokeDynamicInsnNode) out.add(h);
        }
        return out;
    }

    // the instructions a server can come to: at a question "is this the client" only its other branch
    private static Set<AbstractInsnNode> runs(MethodNode m) {
        Set<AbstractInsnNode> out = Collections.newSetFromMap(new IdentityHashMap<>());
        if (m.instructions.size() == 0) return out;
        Deque<AbstractInsnNode> next = new ArrayDeque<>(List.of(m.instructions.getFirst()));
        while (true) {
            while (!next.isEmpty()) {
                AbstractInsnNode i = next.poll();
                if (!out.add(i)) continue;
                int op = i.getOpcode();
                if (i instanceof JumpInsnNode j) {
                    Boolean jumps = op == Opcodes.GOTO ? Boolean.TRUE : onTheServer(m, j);
                    if (jumps == null || jumps) next.add(j.label);
                    if (jumps == null || !jumps) next.add(i.getNext());
                } else if (i instanceof TableSwitchInsnNode s) {
                    next.add(s.dflt);
                    next.addAll(s.labels);
                } else if (i instanceof LookupSwitchInsnNode s) {
                    next.add(s.dflt);
                    next.addAll(s.labels);
                } else if (op != Opcodes.ATHROW && !(op >= Opcodes.IRETURN && op <= Opcodes.RETURN) && i.getNext() != null) next.add(i.getNext());
            }
            for (TryCatchBlockNode b : m.tryCatchBlocks) {
                if (out.contains(b.handler)) continue;
                for (AbstractInsnNode i = b.start; i != b.end; i = i.getNext()) if (i.getOpcode() >= 0 && out.contains(i)) {
                    next.add(b.handler);
                    break;
                }
            }
            if (next.isEmpty()) return out;
        }
    }

    // does a dedicated server take this jump; null: it depends on something else than the side
    private static Boolean onTheServer(MethodNode m, JumpInsnNode j) {
        AbstractInsnNode asked = j.getPrevious();
        while (asked != null && asked.getOpcode() < 0) asked = asked.getPrevious();
        int op = j.getOpcode();
        if (asked instanceof FieldInsnNode f && f.owner.endsWith("/Dist") && (op == Opcodes.IF_ACMPEQ || op == Opcodes.IF_ACMPNE))
            return f.name.equals("DEDICATED_SERVER") == (op == Opcodes.IF_ACMPEQ);
        boolean client = asked instanceof MethodInsnNode c && (c.name.equals("isClient") && c.owner.endsWith("/Dist") || c.name.equals("isClientSide")
                || c.name.equals("client") && c.owner.equals(MOD + "Wiring"))
                || asked instanceof FieldInsnNode f && f.name.equals("isClientSide")
                // Wiring(boolean client)
                || asked instanceof VarInsnNode v && v.var == 1 && m.name.equals("<init>") && m.desc.equals("(Z)V");
        return client && (op == Opcodes.IFEQ || op == Opcodes.IFNE) ? op == Opcodes.IFEQ : null;
    }
}
