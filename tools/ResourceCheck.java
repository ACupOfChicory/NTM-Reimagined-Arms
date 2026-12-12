import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Checks that what the mod's code reads from the resources is in the jar, without starting the game: the 1.21.1 node
 * built its jar without the smoke's shaders its SmokeRender reads (12-12), and only a player's ERROR said so.
 *
 * usage: java -cp <asm jars> tools/ResourceCheck.java <compiled jar dir> <class path jars, ':'-separated> [allow file]
 *
 * Every class under acup/ is read, every call that names a resource by constants:
 * - ResourceLocation.fromNamespaceAndPath / parse / tryParse / withDefaultNamespace, and the mod's own one-argument
 *   helpers around fromNamespaceAndPath (ShockHud.id and the like);
 * - Class.getResource(AsStream), ClassLoader.getResource(AsStream): a path of the jar (a leading / is the jar's root).
 * Then by what the name is:
 * - a path with a file's extension (.png, .json, .fsh...): assets/ns/path or data/ns/path is in the jar, or for
 *   another namespace than the mod's in one of the class path jars (NTM's, Minecraft's resources);
 * - a shader by name: "ntmgunfeel:core/x" (26.2's pipelines) has shaders/core/x.json or its .vsh and .fsh; the name a
 *   1.21.1 ShaderInstance is made with, shaders/core/<name>.json; a constant "core/x.fsh" or "include/y.glsl" (a
 *   shader's file a class reads by "shaders/" + it, the node's SmokeRender) is in assets/ntmgunfeel/shaders/;
 * - a sound event (the name goes to SoundEvent.create..., or is looked up in BuiltInRegistries.SOUND_EVENT): a key of
 *   the namespace's sounds.json (NTM's and Minecraft's in their jars);
 * - anything else (an item's, a payload's, a component's name): a registry's name, not a file, not checked.
 * A name put together at run time (a variable, a concatenation) cannot be checked: listed as such, not an error.
 * Besides: a constant "/ntmgunfeel-x.txt" or "/assets/ntmgunfeel/..." (a path of the jar a loader takes through a
 * variable) is in the jar; the mod's shaders' "#moj_import <ntmgunfeel:x>" have shaders/include/x.
 * The jar's sounds.json: each sound file it names is in the jar.
 * The allow file: "<namespace>:<path>\treason" lines for a name a class has that this jar never reads (# comments).
 * A miss is an error (exit code 1).
 */
public final class ResourceCheck {
    private static final String RL = "net/minecraft/resources/ResourceLocation";
    private static final String ID = "net/minecraft/resources/Identifier";
    private static final String RL1710 = "net/minecraft/util/ResourceLocation";
    // a whole id kept as a constant: "ns:path.ext" a file, "ns:core/x" a shader, "ns:a.b" a sound event (an id with a
    // dot and no slash: the mod's registry names have none, 12-12)
    private static final Pattern ID_FILE = Pattern.compile("([a-z0-9_.-]+):([a-z0-9_./-]+\\.(png|json|fsh|vsh|glsl|ogg|obj|mcmeta))");
    private static final Pattern ID_SHADER = Pattern.compile("([a-z0-9_.-]+):(core/[a-z0-9_]+)");
    private static final Pattern ID_SOUND = Pattern.compile("([a-z0-9_-]+):([a-z0-9_-]+(\\.[a-z0-9_-]+)+)");
    private static final Pattern SHADER_FILE = Pattern.compile("(core|include)/[A-Za-z0-9_./-]+\\.(vsh|fsh|glsl)");
    private static final Pattern JAR_FILE = Pattern.compile("/(ntmgunfeel-[A-Za-z0-9_.-]+|assets/ntmgunfeel/[A-Za-z0-9_./-]+)\\.[a-z]+");
    private static final Pattern IMPORT = Pattern.compile("#moj_import\\s*<ntmgunfeel:([^>]+)>");
    private static final Pattern FILE = Pattern.compile(".*\\.(png|json|fsh|vsh|glsl|ogg|obj|tsv|txt|properties|bin|mcmeta|nbt|pack|xz)$");

    private final Set<String> own = new HashSet<>();
    private final Set<String> others = new HashSet<>();
    private final Set<String> namespaces = new HashSet<>();
    private final Map<String, Set<String>> soundKeys = new HashMap<>();
    private final Map<String, String> helpers = new HashMap<>();
    private final Map<String, String> allowed = new HashMap<>();
    private final Set<String> usedAllow = new HashSet<>();
    private final Set<String> errors = new java.util.LinkedHashSet<>();
    private final Set<String> dynamic = new TreeSet<>();
    private final Path classes;
    private int files, shaders, sounds, names;

    private ResourceCheck(Path classes) {
        this.classes = classes;
    }

    public static void main(String[] args) throws IOException {
        ResourceCheck c = new ResourceCheck(Path.of(args[0]));
        try (Stream<Path> all = Files.walk(c.classes)) {
            all.filter(Files::isRegularFile).forEach(p -> c.own.add(c.classes.relativize(p).toString().replace('\\', '/')));
        }
        if (args.length > 1 && !args[1].isEmpty()) {
            for (String jar : args[1].split(":")) {
                if (!jar.endsWith(".jar") || !Files.isRegularFile(Path.of(jar))) continue;
                try (ZipFile z = new ZipFile(jar)) {
                    for (var en = z.entries(); en.hasMoreElements(); ) {
                        ZipEntry e = en.nextElement();
                        String n = e.getName();
                        if (n.startsWith("assets/") || n.startsWith("data/")) {
                            c.others.add(n);
                            String[] parts = n.split("/");
                            if (parts.length > 2) c.namespaces.add(parts[1]);
                        }
                        if (n.matches("assets/[^/]+/sounds\\.json")) c.soundKeys(n, z.getInputStream(e));
                    }
                }
            }
        }
        for (String n : new TreeSet<>(c.own)) if (n.matches("assets/[^/]+/sounds\\.json")) {
            try (InputStream in = Files.newInputStream(c.classes.resolve(n))) {
                c.soundKeys(n, in);
            }
            c.soundFiles(n, Files.readString(c.classes.resolve(n)));
        }
        if (args.length > 2) {
            for (String line : Files.readAllLines(Path.of(args[2]))) {
                String t = line.strip();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] kv = t.split("\t", 2);
                c.allowed.put(kv[0].strip(), kv.length > 1 ? kv[1].strip() : "");
            }
        }
        List<ClassNode> nodes = new ArrayList<>();
        for (String n : new TreeSet<>(c.own)) {
            if (!n.startsWith("acup/") || !n.endsWith(".class")) continue;
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(c.classes.resolve(n))).accept(node, ClassReader.SKIP_FRAMES);
            nodes.add(node);
        }
        for (ClassNode node : nodes) for (MethodNode m : node.methods) c.helper(node, m);
        for (ClassNode node : nodes) for (MethodNode m : node.methods) c.scan(node, m);
        // the mod's shaders' own imports: shaders/include/<file>
        for (String n : new TreeSet<>(c.own)) {
            if (!n.startsWith("assets/ntmgunfeel/shaders/") || !n.matches(".*\\.(vsh|fsh|glsl)")) continue;
            Matcher im = IMPORT.matcher(Files.readString(c.classes.resolve(n)));
            while (im.find()) {
                c.shaders++;
                if (!c.own.contains("assets/ntmgunfeel/shaders/include/" + im.group(1)))
                    c.errors.add(n + ": imports ntmgunfeel:" + im.group(1) + ", the jar has no assets/ntmgunfeel/shaders/include/" + im.group(1));
            }
        }
        for (String a : c.allowed.keySet()) if (!c.usedAllow.contains(a)) c.errors.add("allowed, but no class names it: " + a);

        System.out.println("ResourceCheck: " + c.files + " files, " + c.shaders + " shaders, " + c.sounds
                + " sound events checked; " + c.names + " registry names not files; " + c.allowed.size() + " allowed");
        if (!c.dynamic.isEmpty()) {
            System.out.println("ResourceCheck: put together at run time, not checked (" + c.dynamic.size() + "):");
            for (String d : c.dynamic) System.out.println("  " + d);
        }
        for (String e : c.errors) System.out.println("ERROR " + e);
        if (!c.errors.isEmpty()) {
            System.out.println("ResourceCheck: " + c.errors.size() + " error(s)");
            System.exit(1);
        }
    }

    // the keys of a sounds.json, read plainly: its top-level "name": { ... } entries
    private void soundKeys(String entry, InputStream in) throws IOException {
        String ns = entry.split("/")[1];
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        Set<String> keys = soundKeys.computeIfAbsent(ns, k -> new HashSet<>());
        int depth = 0;
        Matcher m = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:|[{}]").matcher(text);
        while (m.find()) {
            String g = m.group();
            if (g.equals("{")) depth++;
            else if (g.equals("}")) depth--;
            else if (depth == 1) keys.add(m.group(1));
        }
    }

    // the jar's sounds.json: every sound file it names is in the jar (sounds/<path>.ogg); "type": "event" ones are names
    private void soundFiles(String entry, String text) {
        String ns = entry.split("/")[1];
        Matcher list = Pattern.compile("\"sounds\"\\s*:\\s*\\[([^\\]]*)]").matcher(text);
        while (list.find()) {
            Matcher one = Pattern.compile("\\{[^}]*}|\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(list.group(1));
            while (one.find()) {
                String name;
                if (one.group().startsWith("{")) {
                    if (one.group().matches("(?s).*\"type\"\\s*:\\s*\"event\".*")) continue;
                    Matcher nm = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(one.group());
                    if (!nm.find()) continue;
                    name = nm.group(1);
                } else {
                    name = one.group(1);
                }
                int colon = name.indexOf(':');
                String file = "assets/" + (colon < 0 ? ns : name.substring(0, colon)) + "/sounds/" + name.substring(colon + 1) + ".ogg";
                files++;
                if (!own.contains(file) && !others.contains(file)) errors.add(entry + ": names " + name + ", no " + file);
            }
        }
    }

    // a static (String) -> ResourceLocation that builds fromNamespaceAndPath(<constant>, <its argument>)
    private void helper(ClassNode owner, MethodNode m) {
        if ((m.access & Opcodes.ACC_STATIC) == 0) return;
        if (!m.desc.equals("(Ljava/lang/String;)L" + RL + ";") && !m.desc.equals("(Ljava/lang/String;)L" + ID + ";")) return;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode call && isRl(call.owner) && call.name.equals("fromNamespaceAndPath")) {
                AbstractInsnNode path = real(call.getPrevious());
                AbstractInsnNode ns = path == null ? null : real(path.getPrevious());
                if (path instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == 0
                        && ns instanceof LdcInsnNode l && l.cst instanceof String s)
                    helpers.put(owner.name + "." + m.name, s);
            }
        }
    }

    private void scan(ClassNode owner, MethodNode m) {
        String where = owner.name.replace('/', '.') + "." + m.name;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            // a shader's own file by its path under shaders/ ("core/x.fsh", "include/y.glsl"): the node's SmokeRender
            // keeps them as constants and reads "shaders/" + one at run time
            if (i instanceof LdcInsnNode l && l.cst instanceof String s && SHADER_FILE.matcher(s).matches()) {
                shaders++;
                if (!own.contains("assets/ntmgunfeel/shaders/" + s) && !allow("ntmgunfeel:shaders/" + s))
                    errors.add(where + ": the jar has no assets/ntmgunfeel/shaders/" + s);
                continue;
            }
            // a whole id kept as a constant (core's MaterialSpec texture and program, a sound's name to a 1.7.10 play)
            if (i instanceof LdcInsnNode l && l.cst instanceof String s && constantId(s, where)) continue;
            // a path of the jar kept as a constant and read through a variable ("/ntmgunfeel-bullets.txt" to a loader)
            if (i instanceof LdcInsnNode l && l.cst instanceof String s && JAR_FILE.matcher(s).matches()) {
                files++;
                if (!own.contains(s.substring(1)) && !allow("jar:" + s.substring(1))) errors.add(where + ": the jar has no " + s.substring(1));
                continue;
            }
            if (!(i instanceof MethodInsnNode call)) continue;
            AbstractInsnNode a1 = real(call.getPrevious());
            if (isRl(call.owner) && (call.name.equals("fromNamespaceAndPath")
                    || call.name.equals("<init>") && call.desc.equals("(Ljava/lang/String;Ljava/lang/String;)V"))) {
                AbstractInsnNode a2 = a1 == null ? null : real(a1.getPrevious());
                String ns = constant(a2), path = constant(a1);
                if (ns != null && path != null) name(ns, path, call, where);
                else if (helpers.containsKey(owner.name + "." + m.name)) continue; // the helper itself
                else dynamic.add(where + ": " + (ns == null ? "?" : ns) + ":" + (path == null ? described(a1) : path));
            } else if (isRl(call.owner) && (call.name.equals("parse") || call.name.equals("tryParse")
                    || call.name.equals("<init>") && call.desc.equals("(Ljava/lang/String;)V"))
                    && call.desc.startsWith("(Ljava/lang/String;)")) {
                String id = constant(a1);
                if (id == null) {
                    dynamic.add(where + ": " + described(a1));
                    continue;
                }
                int colon = id.indexOf(':');
                name(colon < 0 ? "minecraft" : id.substring(0, colon), colon < 0 ? id : id.substring(colon + 1), call, where);
            } else if (isRl(call.owner) && call.name.equals("withDefaultNamespace")) {
                String path = constant(a1);
                if (path != null) name("minecraft", path, call, where);
                else dynamic.add(where + ": minecraft:" + described(a1));
            } else if (helpers.containsKey(call.owner + "." + call.name) && call.getOpcode() == Opcodes.INVOKESTATIC) {
                String ns = helpers.get(call.owner + "." + call.name), path = constant(a1);
                if (path != null) name(ns, path, call, where);
                else dynamic.add(where + ": " + ns + ":" + described(a1));
            } else if ((call.owner.equals("java/lang/Class") || call.owner.equals("java/lang/ClassLoader"))
                    && (call.name.equals("getResourceAsStream") || call.name.equals("getResource"))) {
                String path = constant(a1);
                if (path == null) {
                    dynamic.add(where + ": the jar's " + described(a1));
                    continue;
                }
                if (call.owner.equals("java/lang/Class") && !path.startsWith("/")) {
                    // relative to the class's package
                    int slash = owner.name.lastIndexOf('/');
                    path = (slash < 0 ? "" : owner.name.substring(0, slash + 1)) + path;
                }
                path = path.startsWith("/") ? path.substring(1) : path;
                files++;
                if (!own.contains(path) && !allow("jar:" + path)) errors.add(where + ": the jar has no " + path);
            }
        }
    }

    // an id constant of one of the three shapes, checked as such; false for any other string
    private boolean constantId(String s, String where) {
        Matcher f = ID_FILE.matcher(s), sh = ID_SHADER.matcher(s), so = ID_SOUND.matcher(s);
        if (f.matches()) {
            file(f.group(1), f.group(2), where);
        } else if (sh.matches()) {
            shader(sh.group(1), sh.group(2), where);
        } else if (so.matches()) {
            sound(so.group(1), so.group(2), where);
        } else {
            return false;
        }
        return true;
    }

    private void file(String ns, String path, String where) {
        boolean mod = ns.equals("ntmgunfeel");
        if (path.startsWith("textures/atlas/")) { // an atlas the game stitches, not a file
            names++;
            return;
        }
        if (path.endsWith(".glsl") && !path.contains("/")) path = "shaders/include/" + path; // a shader's import
        if (!mod && !namespaces.contains(ns)) {
            dynamic.add(where + ": " + ns + ":" + path + " (no jar of " + ns + " on the class path)");
            return;
        }
        files++;
        if (!has(mod, "assets/" + ns + "/" + path) && !has(mod, "data/" + ns + "/" + path) && !allow(ns + ":" + path))
            errors.add(where + ": no assets/" + ns + "/" + path + (mod ? " in the jar" : " in the jar nor its class path"));
    }

    private void shader(String ns, String path, String where) {
        shaders++;
        boolean mod = ns.equals("ntmgunfeel");
        String base = "assets/" + ns + "/shaders/" + path;
        if (!has(mod, base + ".json") && !(has(mod, base + ".vsh") && has(mod, base + ".fsh")) && !allow(ns + ":" + path))
            errors.add(where + ": the shader " + ns + ":" + path + " has neither " + base + ".json nor its .vsh and .fsh");
    }

    private void sound(String ns, String path, String where) {
        boolean mod = ns.equals("ntmgunfeel");
        if (!mod && !soundKeys.containsKey(ns)) {
            dynamic.add(where + ": the sound " + ns + ":" + path + " (no sounds.json of " + ns + " on the class path)");
            return;
        }
        sounds++;
        if (!soundKeys.getOrDefault(ns, Set.of()).contains(path) && !allow(ns + ":" + path))
            errors.add(where + ": the sound event " + ns + ":" + path + " is not in assets/" + ns + "/sounds.json");
    }

    // a name by constants: a file, a shader, a sound event or a registry's name
    private void name(String ns, String path, MethodInsnNode made, String where) {
        boolean mod = ns.equals("ntmgunfeel");
        String id = ns + ":" + path;
        if (FILE.matcher(path).matches()) {
            file(ns, path, where);
            return;
        }
        if (path.startsWith("core/") || path.startsWith("program/")) {
            shader(ns, path, where);
            return;
        }
        AbstractInsnNode next = made.getNext();
        while (next != null && next.getOpcode() < 0) next = next.getNext();
        // 1.21.1's new ShaderInstance(provider, name, format): shaders/core/<name>.json
        AbstractInsnNode ahead = next;
        for (int k = 0; k < 4 && ahead != null; k++, ahead = ahead.getNext()) {
            while (ahead != null && ahead.getOpcode() < 0) ahead = ahead.getNext();
            if (ahead instanceof MethodInsnNode n && n.owner.equals("net/minecraft/client/renderer/ShaderInstance") && n.name.equals("<init>")) {
                shaders++;
                String json = "assets/" + ns + "/shaders/core/" + path + ".json";
                if (!has(mod, json) && !allow(id)) errors.add(where + ": the shader " + id + " has no " + json);
                return;
            }
        }
        if (next instanceof MethodInsnNode n && n.owner.equals("net/minecraft/sounds/SoundEvent") && n.name.startsWith("create")
                || soundRegistry(made) || ID_SOUND.matcher(id).matches()) {
            sound(ns, path, where);
            return;
        }
        names++;
    }

    // the name is made right after BuiltInRegistries.SOUND_EVENT is taken: a sound looked up by it
    private static boolean soundRegistry(MethodInsnNode made) {
        AbstractInsnNode i = made.getPrevious();
        for (int k = 0; k < 6 && i != null; i = i.getPrevious()) {
            if (i.getOpcode() < 0) continue;
            k++;
            if (i instanceof org.objectweb.asm.tree.FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC
                    && f.owner.equals("net/minecraft/core/registries/BuiltInRegistries")) return f.name.equals("SOUND_EVENT");
        }
        return false;
    }

    private boolean has(boolean mod, String path) {
        return mod ? own.contains(path) : own.contains(path) || others.contains(path);
    }

    private boolean allow(String id) {
        if (!allowed.containsKey(id)) return false;
        usedAllow.add(id);
        return true;
    }

    private static boolean isRl(String owner) {
        return owner.equals(RL) || owner.equals(ID) || owner.equals(RL1710);
    }

    private static String constant(AbstractInsnNode i) {
        return i instanceof LdcInsnNode l && l.cst instanceof String s ? s : null;
    }

    // what a name was put together from, for the list of those not checked
    private static String described(AbstractInsnNode i) {
        if (i instanceof InvokeDynamicInsnNode d && d.name.equals("makeConcatWithConstants") && d.bsmArgs.length > 0
                && d.bsmArgs[0] instanceof String recipe)
            return "\"" + recipe.replace('\u0001', '*') + "\"";
        if (i instanceof MethodInsnNode c) return "(" + c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + ")";
        if (i instanceof VarInsnNode) return "(a variable)";
        if (i instanceof InvokeDynamicInsnNode d && d.bsm instanceof Handle) return "(" + d.name + ")";
        return "(" + (i == null ? "?" : i.getClass().getSimpleName()) + ")";
    }

    // the instruction itself, or the nearest real one before it (labels, lines and frames are not)
    private static AbstractInsnNode real(AbstractInsnNode i) {
        while (i != null && i.getOpcode() < 0) i = i.getPrevious();
        return i;
    }
}
