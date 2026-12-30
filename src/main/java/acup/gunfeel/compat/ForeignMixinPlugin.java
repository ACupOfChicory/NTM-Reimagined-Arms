package acup.gunfeel.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The plugin of the configs that have mixins into other mods: Flywheel and Vanillin (CrankShaft), Sodium, Punchy Moves,
 * Alex's Caves. Any version of theirs may be installed. @Pseudo forgives only a class that is not there; a method, a
 * field or an argument that changed ends the game when the class is first loaded, and require = 0 forgives only a
 * missing method. So each of these mixins is read against the class it goes into before Mixin takes it, and one that
 * does not fit is left out whole, with a line in the log: the player is without one small thing (WITHOUT), not
 * without the game. The mixins into Minecraft and NTM are not looked at here.
 */
public final class ForeignMixinPlugin implements IMixinConfigPlugin {
    // what is missing without each of them, for the log
    static final Map<String, String> WITHOUT = Map.ofEntries(
            Map.entry("VanillateEntityAccess", "exact hitboxes of mobs drawn by Flywheel, and a mob just added may fly in from afar"),
            Map.entry("MixinVanillateModelHit", "exact hitboxes of the mobs Vanillin draws"),
            Map.entry("MixinGpuInstancerModel", "hitboxes from the models Flywheel has on the graphics card"),
            Map.entry("MixinGpuPoseShadow", "hitboxes from the models Flywheel has on the graphics card"),
            Map.entry("MixinSkinLayerVisualizer", "3D Skin Layers on players drawn by Flywheel"),
            Map.entry("MixinBotVisualizer", "the bots' poses on the mobs Flywheel draws"),
            Map.entry("MixinBotFlywheelHand", "the bots' poses for the guns Flywheel draws in their hands"),
            Map.entry("MixinSpawnLerp", "the fix for a mob just added, which may fly in from afar"),
            Map.entry("MixinFlywheelFrame", "Flywheel's part in the mod's frame times"),
            Map.entry("MixinParticleStandFlywheel", "Flywheel's part in the particle stand's times"),
            Map.entry("MixinPunchyMovesEngine", "the pose of the arms on NTM's guns while Punchy Moves moves the player"),
            Map.entry("MixinFireSodiumLight", "the light of fires in Sodium's smooth lighting"),
            Map.entry("MixinFireGpuLightSodium", "the light of fires on the world's blocks with Sodium (1.21.1)"),
            Map.entry("MixinIrisHand", "a gun in hand that hides a block's cracks with a shader pack (1.21.1)"),
            Map.entry("MixinNtmCloudsIndirect", "the fire and the tracers seen behind NTM's explosion clouds (1.21.1)"),
            Map.entry("MixinNtmCloudsInstancing", "the fire and the tracers seen behind NTM's explosion clouds (1.21.1)"),
            Map.entry("MixinNtmCloudsComposite", "the glass and water seen behind NTM's explosion clouds (1.21.1)"),
            Map.entry("MixinSodiumRebuilds", "the count of Sodium's rebuilt sections on the stand"),
            Map.entry("MixinAlexRenderSetup", "the workaround for a drawing error of Alex's Caves"),
            Map.entry("MixinAlexPostEffects", "the workaround for a drawing error of Alex's Caves"));
    // the mod's own measurements: a method they miss is no news to the player (Flywheel for 1.21.1 has no renderOit)
    private static final Set<String> MEASURES = Set.of("MixinFlywheelFrame", "MixinParticleStandFlywheel", "MixinSodiumRebuilds");
    // whose classes are not another mod's here: Minecraft's, NeoForge's, NTM's (HbmMixinPlugin's)
    private static final List<String> NOT_FOREIGN = List.of("net/minecraft/", "com/mojang/", "net/neoforged/", "com/hbm/");

    // by the mixin's class name: whether it is applied; only the ones into other mods are here
    private static final Map<String, Boolean> FITS = new ConcurrentHashMap<>();

    @Override
    public void onLoad(String mixinPackage) {
        Mixins.registerErrorHandlerClass(HbmMixinErrors.class.getName());
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        Boolean known = FITS.get(mixinClassName);
        if (known != null) return known;
        List<String> problems, missing = new ArrayList<>();
        try {
            ClassLoader cl = ForeignMixinPlugin.class.getClassLoader();
            ClassNode mixin = HbmMixinPlugin.read(cl, mixinClassName.replace('.', '/'));
            if (mixin == null || !foreign(mixin)) return true;
            Map<String, ClassNode> cache = new HashMap<>();
            problems = problems(mixin, n -> cache.computeIfAbsent(n, k -> HbmMixinPlugin.read(cl, k)), missing);
        } catch (Throwable t) {
            // the check itself went wrong: as without it
            HbmMixinPlugin.LOG.error("Could not check {} against {}, it is applied as it is", mixinClassName, targetClassName, t);
            return true;
        }
        FITS.put(mixinClassName, problems.isEmpty());
        if (!problems.isEmpty()) {
            leftOut(mixinClassName, targetClassName, "is not applied", first(problems));
            return false;
        }
        if (!missing.isEmpty() && !MEASURES.contains(simple(mixinClassName))) leftOut(mixinClassName, targetClassName, "is applied in part", first(missing));
        return true;
    }

    // a mixin that passed the check and still failed (HbmMixinErrors): true when it is one of these, then it is left out
    static boolean failedLate(String mixinClassName, String targetClassName, String reason) {
        if (!FITS.containsKey(mixinClassName)) return false;
        leftOut(mixinClassName, targetClassName, "failed", reason);
        return true;
    }

    private static void leftOut(String mixin, String target, String what, String why) {
        try {
            HbmMixinPlugin.setupLog();
        } catch (Throwable ignored) {
            // the line then goes to the game's own log
        }
        HbmMixinPlugin.LOG.warn("{} of the installed version is not what the mod knows, the game goes on without {}. {} {}: {}",
                target, WITHOUT.getOrDefault(simple(mixin), "what the mod does there"), simple(mixin), what, why);
    }

    private static String first(List<String> of) {
        return of.get(0) + (of.size() > 1 ? " (+" + (of.size() - 1) + ")" : "");
    }

    private static String simple(String mixin) {
        return mixin.substring(mixin.lastIndexOf('.') + 1);
    }

    /** the mixin goes into another mod's class */
    static boolean foreign(ClassNode mixin) {
        return MixinProbe.pseudo(mixin) && MixinProbe.targets(mixin).stream().noneMatch(t -> NOT_FOREIGN.stream().anyMatch(t::startsWith));
    }

    // what does not fit the classes the mixin goes into and the ones of the same mod its own code calls; a class that is
    // not there at all is that mod's absence, and Mixin passes it over (@Pseudo). missing: the methods that are not there
    // and that the mixin does without (require = 0)
    static List<String> problems(ClassNode mixin, MixinProbe.Classes classes, List<String> missing) {
        List<String> out = new ArrayList<>();
        List<String> targets = MixinProbe.targets(mixin).stream().filter(t -> classes.get(t) != null).toList();
        if (targets.isEmpty()) return out;
        for (MixinProbe.Problem p : new MixinProbe(classes).check(mixin, 1)) {
            if (!p.soft()) out.add(p.toString());
            else if (!p.text().startsWith("@Pseudo target")) missing.add(p.toString());
        }
        for (String t : targets) {
            ClassNode target = classes.get(t);
            if ((target.access & Opcodes.ACC_INTERFACE) != 0 && (mixin.access & Opcodes.ACC_INTERFACE) == 0) out.add(MixinProbe.simple(t) + " is an interface now");
            for (MethodNode h : mixin.methods) for (String kind : MixinProbe.INJECTORS) {
                AnnotationNode a = MixinProbe.methodAnn(h, "injection/" + kind + ";");
                if (a != null) handlers(kind, h, a, target, out);
            }
        }
        for (String t : targets) called(mixin, home(t), classes, out);
        return out;
    }

    // the arguments; of several methods of that name an @Inject passes over the ones it does not fit
    private static void handlers(String kind, MethodNode h, AnnotationNode a, ClassNode target, List<String> out) {
        List<String> misfits = new ArrayList<>();
        boolean fits = false;
        for (Object selector : MixinProbe.list(MixinProbe.value(a, "method"))) for (MethodNode into : MixinProbe.select(target, (String) selector)) {
            List<String> p = MixinProbe.handler(kind, h, a, into, MixinProbe.simple(target.name) + "." + into.name + into.desc);
            fits |= p.isEmpty();
            for (String text : p) misfits.add(h.name + ": " + text);
        }
        if (!fits || !kind.equals("Inject")) out.addAll(misfits);
    }

    // the calls of the mixin's own code into the same mod: a missing one would only show as an error in the frame
    private static void called(ClassNode mixin, String home, MixinProbe.Classes classes, List<String> out) {
        for (MethodNode m : mixin.methods) for (AbstractInsnNode i : m.instructions) {
            String[] line = switch (i) {
                case MethodInsnNode c -> new String[] {"", "method", c.owner, c.name, c.desc};
                case FieldInsnNode f -> new String[] {"", "field", f.owner, f.name, f.desc};
                case TypeInsnNode t -> new String[] {"", "class", t.desc};
                default -> null;
            };
            if (line == null || !line[2].startsWith(home)) continue;
            String gone = ApiProbe.check(line, classes);
            if (gone != null) out.add(m.name + ": no " + gone);
        }
    }

    // "dev/engine_room/" of "dev/engine_room/flywheel/lib/..."
    private static String home(String target) {
        int second = target.indexOf('/', target.indexOf('/') + 1);
        return second < 0 ? target : target.substring(0, second + 1);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
