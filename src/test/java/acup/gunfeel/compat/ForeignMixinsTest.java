package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.gunfeel.VisualEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.logging.LoggerAdapterConsole;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.IMixinTransformerFactory;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.IMixinServiceBootstrap;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.service.MixinServiceAbstract;

/**
 * The mixins into other mods' classes (Flywheel, Vanillin, Sodium, Punchy Moves, Alex's Caves), put in by Mixin itself:
 * as those mods are, and with each thing a mixin goes by changed in turn. A changed one leaves out that mixin with a
 * line in the log, and the game's class is still made. CrankShaft's classes are the tested version's own; the three
 * other mods are not on the tests' class path, so their classes here are made from what the mixins name.
 */
class ForeignMixinsTest {
    private static final String CONFIG = "ntmgunfeel.mixins.json", PACKAGE = "acup/gunfeel/mixin/mc/";
    private static final Set<String> CRANKSHAFT = Set.of("VanillateEntityAccess", "MixinVanillateModelHit", "MixinSkinLayerVisualizer",
            "MixinGpuInstancerModel", "MixinGpuPoseShadow", "MixinFlywheelFrame", "MixinParticleStandFlywheel", "MixinSpawnLerp", "MixinBotVisualizer",
            "MixinBotFlywheelHand");
    private static final Set<String> OTHERS = Set.of("MixinPunchyMovesEngine", "MixinFireSodiumLight", "MixinSodiumRebuilds", "MixinAlexRenderSetup",
            "MixinAlexPostEffects");
    // in 1.21.1's own configs only
    private static final Set<String> ON_1211 = Set.of("MixinFireGpuLightSodium", "MixinIrisHand", "MixinNtmCloudsIndirect", "MixinNtmCloudsInstancing",
            "MixinNtmCloudsComposite");

    // by name: the mixins into other mods, and those mods' classes the mixins go by
    static final Map<String, ClassNode> mixins = new TreeMap<>();
    static final Map<String, byte[]> mods = new HashMap<>();

    @BeforeAll
    static void read() throws IOException {
        for (String m : CompatTest.listed(CONFIG)) {
            ClassNode node = HbmMixinPlugin.read(ForeignMixinsTest.class.getClassLoader(), PACKAGE + m);
            if (ForeignMixinPlugin.foreign(node)) mixins.put(m, node);
        }
        nested();
        for (String m : OTHERS) {
            ClassNode made = made(mixins.get(m));
            mods.put(made.name, bytes(made));
        }
    }

    @Test
    void eachMixinIntoAnotherModIsKnown() {
        Set<String> all = new TreeSet<>(CRANKSHAFT);
        all.addAll(OTHERS);
        assertEquals(all, mixins.keySet());
        all.addAll(ON_1211);
        assertEquals(all, new TreeSet<>(ForeignMixinPlugin.WITHOUT.keySet()), "what the player is without");
    }

    @Test
    void asTheModsAreEachIsApplied() throws Exception {
        Run run = run(Map.of());
        assertEquals(Map.of(), run.failed);
        assertEquals(mixins.keySet(), run.applied);
        assertEquals(List.of(), run.log);
    }

    @Test
    void withoutTheModsNothingIsSaid() throws Exception {
        Map<String, byte[]> none = new HashMap<>();
        for (ClassNode m : mixins.values()) none.put(MixinProbe.targets(m).get(0), null);
        Run run = run(none);
        assertEquals(Map.of(), run.failed);
        assertEquals(Set.of(), run.applied);
        assertEquals(List.of(), run.log);
    }

    // everything a mixin names in the other mod, changed one at a time
    @Test
    void aChangedModCostsOnlyThatMixin() throws Exception {
        Map<String, Integer> tried = new TreeMap<>();
        List<String> wrong = new ArrayList<>();
        for (var e : mixins.entrySet()) for (Change c : changes(e.getValue())) {
            tried.merge(e.getKey(), 1, Integer::sum);
            Run run = run(Map.of(c.cls, bytes(c.changed)));
            String at = e.getKey() + ", " + c.what + ": ";
            if (!run.failed.isEmpty()) {
                wrong.add(at + run.failed);
                continue;
            }
            // a class shared by several mixins: each is judged by its own needs
            Set<String> out = new TreeSet<>(mixins.keySet());
            out.removeAll(run.applied);
            for (String m : out) if (run.log.stream().noneMatch(l -> l.contains(m + " is not applied"))) wrong.add(at + m + " is left out and nothing is said: " + run.log);
            for (String m : out) if (!MixinProbe.targets(mixins.get(m)).contains(c.cls) && !m.equals(e.getKey())) wrong.add(at + m + " is left out for nothing");
            if (c.needed && !out.contains(e.getKey())) wrong.add(at + "applied");
        }
        assertEquals(List.of(), wrong, wrong.size() + " wrong of " + tried);
        assertEquals(mixins.keySet(), tried.keySet());
    }

    // the mixins into NTM and into Vanillin's visuals ask for the entity past the accessor, which may be left out
    @Test
    void aVisualWithoutTheAccessorHasNoEntity() {
        assertNull(VisualEntity.of(new Object()));
        assertNull(VisualEntity.of(null));
        String accessor = PACKAGE + "VanillateEntityAccess";
        for (String m : List.of("MixinGpuEntityGeometry", "MixinMobModelHits", "MixinMobObjModelHits", "MixinGlyphidModelHits", "mc/MixinVanillateModelHit",
                "mc/MixinSpawnLerp")) {
            ClassNode node = HbmMixinPlugin.read(ForeignMixinsTest.class.getClassLoader(), "acup/gunfeel/mixin/" + m);
            assertNotNull(node, m);
            for (MethodNode h : node.methods) for (AbstractInsnNode i : h.instructions) {
                assertFalse(i instanceof org.objectweb.asm.tree.TypeInsnNode t && t.desc.equals(accessor), m + "." + h.name + " casts to the mixin");
                assertFalse(i instanceof MethodInsnNode c && c.owner.equals(accessor), m + "." + h.name + " calls the mixin");
            }
        }
    }

    // the hitboxes from the graphics card's models read Flywheel's insides, and NTM's mob mixins ask them each frame
    @Test
    void flywheelsInsidesGoneCostOnlyThoseHitboxes() throws Exception {
        String engine = "dev/engine_room/flywheel/backend/engine/", instance = "dev/engine_room/flywheel/lib/instance/TransformedInstance";
        Map<String, byte[]> none = new HashMap<>();
        none.put(engine + "InstanceHandleImpl", null);
        none.put(engine + "indirect/IndirectInstancer", null);
        ClassNode moved = node(mods.get(instance), 0);
        moved.fields.removeIf(f -> f.name.equals("OFF_POSE"));
        for (Map<String, byte[]> changed : List.of(none, Map.of(instance, bytes(moved)))) {
            Map<String, byte[]> files = new HashMap<>(mods);
            files.putAll(changed);
            List<String> log = new ArrayList<>();
            Object said = in(files, log, "hitboxes", new Class<?>[0]);
            assertEquals("not there", said, changed.keySet().toString());
            assertEquals(changed == none ? 0 : 1, log.stream().filter(l -> l.contains("no hitboxes from its models")).count(), log.toString());
        }
    }

    // ---------------------------------------------------------------- the changes

    // needed: the mixin cannot do without what changed
    record Change(String cls, ClassNode changed, String what, boolean needed) {
    }

    private static List<Change> changes(ClassNode mixin) {
        List<Change> out = new ArrayList<>();
        String target = MixinProbe.targets(mixin).get(0);
        for (FieldNode f : mixin.fields) if (has(f.invisibleAnnotations, f.visibleAnnotations, "Shadow;")) field(out, target, f.name);
        for (MethodNode h : mixin.methods) {
            AnnotationNode accessor = MixinProbe.methodAnn(h, "gen/Accessor;");
            if (accessor != null) field(out, target, (String) MixinProbe.value(accessor, "value"));
            for (String kind : MixinProbe.INJECTORS) {
                AnnotationNode a = MixinProbe.methodAnn(h, "injection/" + kind + ";");
                if (a != null) injector(out, target, h, a);
            }
            for (AbstractInsnNode i : h.instructions) if (i instanceof MethodInsnNode c && mods.containsKey(c.owner)) {
                out.add(change(c.owner, "no " + c.owner + "." + c.name, true, n -> method(n, c.name).name += "New"));
            }
        }
        // two injectors into one method ask for the same changes
        Set<String> seen = new TreeSet<>();
        out.removeIf(c -> !seen.add(c.what));
        return out;
    }

    private static void field(List<Change> out, String target, String name) {
        out.add(change(target, "field " + name + " renamed", true, n -> rename(n, name)));
        out.add(change(target, "field " + name + " of another type", true, n -> fieldOf(n, name).desc = "Ljava/util/BitSet;"));
    }

    private static void injector(List<Change> out, String target, MethodNode h, AnnotationNode a) {
        boolean optional = Integer.valueOf(0).equals(MixinProbe.value(a, "require"));
        String selector = (String) MixinProbe.list(MixinProbe.value(a, "method")).get(0), name = selector.replaceAll("\\(.*", "");
        boolean constructor = name.equals("<init>");
        // a method named without its arguments is found as before, and then the handler's own arguments must fit
        boolean needed = selector.contains("(") ? !optional : Type.getArgumentTypes(h.desc).length > 1 && MixinProbe.methodAnn(h, "injection/Redirect;") == null;
        if (!constructor) out.add(change(target, name + " renamed", !optional, n -> n.methods.stream().filter(m -> m.name.equals(name)).forEach(m -> m.name += "New")));
        out.add(change(target, name + " with one more argument", needed,
                n -> n.methods.stream().filter(m -> m.name.equals(name)).forEach(m -> {
                    m.desc = m.desc.replace("(", "(Ljava/util/BitSet;");
                    m.maxLocals++; // a short method has no local to spare for it
                })));
        for (AnnotationNode at : MixinProbe.ats(a)) if (MixinProbe.value(at, "target") instanceof String point) {
            MixinProbe.Member member = MixinProbe.Member.parse(point);
            out.add(change(target, name + " without its " + member.name(), true, n -> n.methods.stream().filter(m -> m.name.equals(name)).forEach(m -> {
                for (AbstractInsnNode i : m.instructions) {
                    if (i instanceof MethodInsnNode c && c.name.equals(member.name())) c.name += "New";
                    if (i instanceof FieldInsnNode f && f.name.equals(member.name())) f.name += "New";
                }
            })));
        }
    }

    private static Change change(String cls, String what, boolean needed, Consumer<ClassNode> edit) {
        ClassNode n = node(mods.get(cls), 0);
        edit.accept(n);
        return new Change(cls, n, what, needed);
    }

    private static MethodNode method(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    private static FieldNode fieldOf(ClassNode n, String name) {
        return n.fields.stream().filter(f -> f.name.equals(name)).findFirst().orElseThrow();
    }

    private static void rename(ClassNode n, String field) {
        fieldOf(n, field).name += "New";
        for (MethodNode m : n.methods) for (AbstractInsnNode i : m.instructions) if (i instanceof FieldInsnNode f && f.owner.equals(n.name) && f.name.equals(field)) f.name += "New";
    }

    private static boolean has(List<AnnotationNode> a, List<AnnotationNode> b, String suffix) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(a, b)) if (l != null) for (AnnotationNode x : l) if (x.desc.endsWith(suffix)) return true;
        return false;
    }

    // ---------------------------------------------------------------- the mods' classes

    // CrankShaft's classes, Vanillin's from the jar inside its jar
    private static void nested() throws IOException {
        URL in = ForeignMixinsTest.class.getClassLoader().getResource("dev/engine_room/flywheel/impl/visualization/VisualizationManagerImpl.class");
        assertNotNull(in, "CrankShaft is on the tests' class path");
        String path = in.getPath();
        try (ZipFile zip = new ZipFile(new File(java.net.URI.create(path.substring(0, path.indexOf('!')).replace("+", "%2B"))))) {
            for (ZipEntry e : java.util.Collections.list(zip.entries())) try (InputStream s = zip.getInputStream(e)) {
                if (e.getName().endsWith(".class")) mods.put(e.getName().replace(".class", ""), s.readAllBytes());
                if (!e.getName().endsWith(".jar")) continue;
                ZipInputStream inner = new ZipInputStream(s);
                for (ZipEntry i; (i = inner.getNextEntry()) != null; ) if (i.getName().endsWith(".class")) mods.putIfAbsent(i.getName().replace(".class", ""), inner.readAllBytes());
            }
        }
    }

    // a class with just the methods the mixin goes into and in them the calls it redirects
    private static ClassNode made(ClassNode mixin) {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MixinProbe.targets(mixin).get(0), null, "java/lang/Object", null);
        for (MethodNode h : mixin.methods) for (String kind : MixinProbe.INJECTORS) {
            AnnotationNode a = MixinProbe.methodAnn(h, "injection/" + kind + ";");
            if (a == null) continue;
            String selector = (String) MixinProbe.list(MixinProbe.value(a, "method")).get(0), name = selector.replaceAll("\\(.*", "");
            if (n.methods.stream().anyMatch(m -> m.name.equals(name))) continue;
            String desc = selector.contains("(") ? selector.substring(name.length()) : kind.equals("Redirect") ? "()V" : desc(h);
            MethodNode m = new MethodNode(h.access & Opcodes.ACC_STATIC | Opcodes.ACC_PUBLIC, name, desc, null, null);
            for (AnnotationNode at : MixinProbe.ats(a)) if (MixinProbe.value(at, "target") instanceof String point) {
                MixinProbe.Member c = MixinProbe.Member.parse(point);
                boolean isStatic = c.owner().endsWith("RenderSetup");
                if (!isStatic) m.visitInsn(Opcodes.ACONST_NULL);
                for (Type t : Type.getArgumentTypes(c.desc())) zero(m, t);
                m.visitMethodInsn(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKEVIRTUAL, c.owner(), c.name(), c.desc(), false);
                if (Type.getReturnType(c.desc()).getSize() > 0) m.visitInsn(Opcodes.POP);
            }
            Type ret = Type.getReturnType(desc);
            zero(m, ret);
            m.visitInsn(ret.getOpcode(Opcodes.IRETURN));
            m.visitMaxs(8, 16);
            n.methods.add(m);
        }
        return n;
    }

    // the target of an @Inject: its arguments without the callback
    private static String desc(MethodNode h) {
        Type[] args = Type.getArgumentTypes(h.desc);
        boolean returns = args[args.length - 1].getClassName().endsWith("Returnable");
        return Type.getMethodDescriptor(Type.getType(returns ? "Ljava/lang/Object;" : "V"), java.util.Arrays.copyOf(args, args.length - 1));
    }

    private static void zero(MethodNode m, Type t) {
        if (t.getSort() == Type.VOID) return;
        m.visitInsn(t.getSort() >= Type.ARRAY ? Opcodes.ACONST_NULL : t.getSort() == Type.FLOAT ? Opcodes.FCONST_0 : t.getSort() == Type.DOUBLE ? Opcodes.DCONST_0
                : t.getSort() == Type.LONG ? Opcodes.LCONST_0 : Opcodes.ICONST_0);
    }

    static ClassNode node(byte[] b, int flags) {
        ClassNode n = new ClassNode();
        new ClassReader(b).accept(n, flags);
        return n;
    }

    private static byte[] bytes(ClassNode n) {
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    // ---------------------------------------------------------------- Mixin itself

    // failed: class -> why the game could not make it; applied: the mixins that went in; log: the mod's lines
    record Run(Map<String, String> failed, Set<String> applied, List<String> log) {
    }

    // the mod's own config with only its mixins into other mods, over those mods with some classes changed (null: not there)
    private static Run run(Map<String, byte[]> changed) throws Exception {
        JsonObject config = JsonParser.parseString(Files.readString(CompatTest.RES.resolve(CONFIG))).getAsJsonObject();
        // all as common ones: Mixin has no side here
        JsonArray left = new JsonArray();
        mixins.keySet().forEach(left::add);
        config.remove("client");
        config.add("mixins", left);
        Map<String, byte[]> files = new HashMap<>(mods);
        files.putAll(changed);
        Set<String> targets = new TreeSet<>();
        for (ClassNode m : mixins.values()) targets.addAll(MixinProbe.targets(m));
        targets.removeIf(t -> files.get(t) == null);

        List<String> log = java.util.Collections.synchronizedList(new ArrayList<>());
        @SuppressWarnings("unchecked")
        Map<String, Map<String, String>> out = (Map<String, Map<String, String>>) in(files, log, "run", new Class<?>[] {String.class, Set.class}, config.toString(), targets);
        return new Run(out.get("failed"), new TreeSet<>(out.get("applied").keySet()), List.copyOf(log));
    }

    // a method of Game over those files of the other mods, with the mod's lines taken from the log
    private static Object in(Map<String, byte[]> files, List<String> log, String method, Class<?>[] types, Object... args) throws Exception {
        LoggerContext ctx = ((org.apache.logging.log4j.core.Logger) LogManager.getLogger("ntm-gunfeel")).getContext();
        LoggerConfig before = ctx.getConfiguration().getLoggers().get("ntm-gunfeel");
        AbstractAppender lines = new AbstractAppender("lines", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent e) {
                log.add(e.getMessage().getFormattedMessage() + (e.getThrown() == null ? "" : " " + e.getThrown()));
            }
        };
        lines.start();
        LoggerConfig own = new LoggerConfig("ntm-gunfeel", Level.INFO, false);
        own.addAppender(lines, null, null);
        ctx.getConfiguration().removeLogger("ntm-gunfeel");
        ctx.getConfiguration().addLogger("ntm-gunfeel", own);
        ctx.updateLoggers();
        Thread t = Thread.currentThread();
        ClassLoader old = t.getContextClassLoader();
        System.setProperty("mixin.service", Service.class.getName());
        System.setProperty("mixin.bootstrapService", Boot.class.getName());
        try (Loader loader = new Loader(files)) {
            t.setContextClassLoader(loader);
            var m = Class.forName(Game.class.getName(), true, loader).getDeclaredMethod(method, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } finally {
            t.setContextClassLoader(old);
            System.clearProperty("mixin.service");
            System.clearProperty("mixin.bootstrapService");
            ctx.getConfiguration().removeLogger("ntm-gunfeel");
            if (before != null) ctx.getConfiguration().addLogger("ntm-gunfeel", before);
            ctx.updateLoggers();
        }
    }

    /** Its own Mixin and its own copy of the mod for each run, with the given files of the other mods. */
    static final class Loader extends URLClassLoader {
        private final Map<String, byte[]> files;

        Loader(Map<String, byte[]> files) throws IOException {
            super(path(), ForeignMixinsTest.class.getClassLoader());
            this.files = files;
        }

        private static URL[] path() throws IOException {
            List<URL> out = new ArrayList<>();
            for (String p : System.getProperty("java.class.path").split(File.pathSeparator)) out.add(new File(p).toURI().toURL());
            return out.toArray(URL[]::new);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            boolean theirs = files.containsKey(name.replace('.', '/'));
            if (!theirs && !name.startsWith("org.spongepowered.") && !name.startsWith("acup.gunfeel.") && !name.startsWith("net.neoforged.fml.loading.mixin."))
                return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c != null) return c;
                if (!theirs) return findClass(name);
                byte[] b = files.get(name.replace('.', '/'));
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            String cls = name.endsWith(".class") ? name.substring(0, name.length() - 6) : name;
            if (!files.containsKey(cls)) return super.getResourceAsStream(name);
            byte[] b = files.get(cls);
            return b == null ? null : new ByteArrayInputStream(b);
        }
    }

    /** Runs in the test's loader: the game making the classes, as NeoForge's loader has Mixin do it. */
    static final class Game {
        static String config;
        static IMixinTransformer mixin;

        static Map<String, Map<String, String>> run(String config, Set<String> targets) throws Exception {
            Game.config = config;
            Map<String, String> failed = new LinkedHashMap<>(), applied = new LinkedHashMap<>();
            MixinBootstrap.init();
            Mixins.addConfiguration(CONFIG);
            var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
            phase.setAccessible(true);
            phase.invoke(null, MixinEnvironment.Phase.INIT);
            phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
            for (String t : targets) {
                try (InputStream in = Game.class.getClassLoader().getResourceAsStream(t + ".class")) {
                    byte[] b = mixin.transformClassBytes(t.replace('/', '.'), t.replace('/', '.'), in.readAllBytes());
                    ClassNode n = node(b, 0);
                    // what Mixin marks its merged methods with
                    for (MethodNode m : n.methods) if (m.visibleAnnotations != null) for (AnnotationNode a : m.visibleAnnotations)
                        if (a.desc.endsWith("MixinMerged;")) applied.put(simple(MixinProbe.value(a, "mixin").toString()), "");
                    for (String i : n.interfaces) if (i.startsWith(PACKAGE)) applied.put(simple(i.replace('/', '.')), "");
                } catch (Throwable e) {
                    Throwable why = e;
                    while (why.getCause() != null) why = why.getCause();
                    failed.put(t, why.toString());
                }
            }
            return Map.of("failed", failed, "applied", applied);
        }

        static String hitboxes() {
            acup.gunfeel.GpuModelHits.created();
            return acup.gunfeel.GpuModelHits.available(new Object()) ? "there" : "not there";
        }

        private static String simple(String cls) {
            return cls.substring(cls.lastIndexOf('.') + 1);
        }
    }

    public static final class Boot implements IMixinServiceBootstrap {
        @Override
        public String getName() {
            return "test";
        }

        @Override
        public String getServiceClassName() {
            return Service.class.getName();
        }

        @Override
        public void bootstrap() {
        }
    }

    public static final class Service extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
        @Override
        public String getName() {
            return "test";
        }

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public void offer(org.spongepowered.asm.service.IMixinInternal internal) {
            if (internal instanceof IMixinTransformerFactory f) Game.mixin = f.createTransformer();
        }

        @Override
        public IClassProvider getClassProvider() {
            return this;
        }

        @Override
        public IClassBytecodeProvider getBytecodeProvider() {
            return this;
        }

        @Override
        public ITransformerProvider getTransformerProvider() {
            return null;
        }

        @Override
        public IClassTracker getClassTracker() {
            return null;
        }

        @Override
        public IMixinAuditTrail getAuditTrail() {
            return null;
        }

        @Override
        public org.spongepowered.asm.service.IFeatureValidator getFeatureValidator() {
            return org.spongepowered.asm.service.IFeatureValidator.ALLOW_ALL;
        }

        @Override
        public org.spongepowered.asm.service.IAdviceProvider getAdviceProvider() {
            return org.spongepowered.asm.service.IAdviceProvider.GENERIC;
        }

        @Override
        public Collection<String> getPlatformAgents() {
            return List.of("org.spongepowered.asm.launch.platform.MixinPlatformAgentDefault");
        }

        @Override
        public IContainerHandle getPrimaryContainer() {
            return new ContainerHandleVirtual("test");
        }

        @Override
        public MixinEnvironment.CompatibilityLevel getMinCompatibilityLevel() {
            return MixinEnvironment.CompatibilityLevel.JAVA_21;
        }

        @Override
        protected ILogger createLogger(String name) {
            return new LoggerAdapterConsole(name);
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            return name.equals(CONFIG) ? new ByteArrayInputStream(Game.config.getBytes(StandardCharsets.UTF_8)) : Service.class.getClassLoader().getResourceAsStream(name);
        }

        @Override
        public URL[] getClassPath() {
            return new URL[0];
        }

        @Override
        public Class<?> findClass(String name) throws ClassNotFoundException {
            return Class.forName(name);
        }

        @Override
        public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
            return Class.forName(name, initialize, Service.class.getClassLoader());
        }

        @Override
        public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException {
            return findClass(name, initialize);
        }

        @Override
        public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException {
            return getClassNode(name, true);
        }

        @Override
        public ClassNode getClassNode(String name, boolean transform) throws ClassNotFoundException, IOException {
            return getClassNode(name, transform, 0);
        }

        @Override
        public ClassNode getClassNode(String name, boolean transform, int flags) throws ClassNotFoundException, IOException {
            try (InputStream in = Service.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (in == null) throw new ClassNotFoundException(name);
                return node(in.readAllBytes(), flags);
            }
        }
    }
}
