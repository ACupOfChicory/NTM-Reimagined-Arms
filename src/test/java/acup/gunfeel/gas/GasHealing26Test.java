package acup.gunfeel.gas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// What a mustard dose does to the healing on 26.2: the hunger bar's and a peaceful world's are shut, the regeneration
// effect's held back, each where the game does it. Everything heals through the same heal(): the hunger's alone is asked of
// there (FoodHealReplacedTest), and a potion of healing, a stimpak and NTM's medicine go through (GasServerBaseTest: from
// what dose on; GasRegenerationTest: how far the effect is held back)
class GasHealing26Test {
    private static final String PLAYER = "net/minecraft/server/level/ServerPlayer", LIVING = "net/minecraft/world/entity/LivingEntity";
    /** Our mixin, and the game's class and method it is in, whose heal() it wraps, and how many of them there are. */
    private static final Map<String, List<Object>> WHERE = Map.of(
            "MixinGasPeacefulHeal", List.of(PLAYER, "tickRegeneration", PLAYER, 1),
            "MixinGasRegeneration", List.of("net/minecraft/world/effect/RegenerationMobEffect", "applyEffectTick", LIVING, 1));

    private static String asked(String mixin) {
        return mixin.equals("MixinGasRegeneration") ? "regenerates" : "noRegen";
    }

    private static ClassNode node(String type) throws IOException {
        try (var in = GasHealing26Test.class.getResourceAsStream("/" + type + ".class")) {
            assertNotNull(in, type);
            ClassNode n = new ClassNode();
            new ClassReader(in).accept(n, 0);
            return n;
        }
    }

    private static long calls(MethodNode m, String owner, String name) {
        long n = 0;
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode x && x.owner.equals(owner) && x.name.equals(name)) n++;
        return n;
    }

    @Test
    void theTwoAreAskedWhereTheGameHeals() throws IOException {
        for (var e : WHERE.entrySet()) {
            String game = (String) e.getValue().get(0), method = (String) e.getValue().get(1), owner = (String) e.getValue().get(2);
            List<MethodNode> in = node(game).methods.stream().filter(m -> m.name.equals(method) && (m.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) == 0).toList();
            assertEquals(1, in.size(), game + "." + method);
            assertEquals((long) (int) e.getValue().get(3), calls(in.getFirst(), owner, "heal"), game + "." + method + " heals");
            ClassNode ours = node("acup/gunfeel/mixin/mc/" + e.getKey());
            MethodNode wrap = ours.methods.stream().filter(m -> m.name.startsWith("gunfeel$")).findFirst().orElseThrow();
            for (String s : List.of("noRegen", "regenerates")) assertEquals(s.equals(asked(e.getKey())) ? 1 : 0, calls(wrap, "acup/gunfeel/gas/GasServer", s), e.getKey() + " " + s);
            AnnotationNode at = wrap.visibleAnnotations.stream().filter(a -> a.desc.endsWith("/WrapOperation;")).findFirst().orElseThrow();
            assertEquals(List.of(method), at.values.get(at.values.indexOf("method") + 1));
            assertEquals("L" + owner + ";heal(F)V", target(at), e.getKey());
        }
    }

    // whose hunger is counted is said around the game's whole method, and asked where everything heals
    @Test
    void theHungersIsKnownByItsPlayer() throws IOException {
        MethodNode fed = ours("MixinGasFoodHeal"), heal = ours("MixinGasHeal");
        assertTrue(fed.visibleAnnotations.stream().anyMatch(a -> a.desc.endsWith("/WrapMethod;")));
        assertTrue(calls(fed, "acup/gunfeel/gas/GasServer", "hungerOf") >= 2, "said and taken back");
        assertEquals(1, calls(heal, "acup/gunfeel/gas/GasServer", "hungerShut"));
        for (String s : List.of("noRegen", "regenerates")) assertEquals(0, calls(heal, "acup/gunfeel/gas/GasServer", s), s);
        MethodNode shut = node("acup/gunfeel/gas/GasServer").methods.stream().filter(m -> m.name.equals("hungerShut")).findFirst().orElseThrow();
        assertEquals(1, calls(shut, "acup/gunfeel/gas/GasServer", "noRegen"));
    }

    private static MethodNode ours(String mixin) throws IOException {
        return node("acup/gunfeel/mixin/mc/" + mixin).methods.stream().filter(m -> m.name.startsWith("gunfeel$")).findFirst().orElseThrow();
    }

    private static String target(AnnotationNode wrap) {
        AnnotationNode at = (AnnotationNode) ((List<?>) wrap.values.get(wrap.values.indexOf("at") + 1)).getFirst();
        return (String) at.values.get(at.values.indexOf("target") + 1);
    }

    @Test
    void nothingElseIsAsked() throws IOException {
        // no listener on the event every heal() sends
        ClassNode setup = node("acup/gunfeel/gas/GasSetup");
        for (MethodNode m : setup.methods) {
            assertFalse(m.desc.contains("LivingHealEvent"), m.name);
            for (String s : List.of("noRegen", "regenerates")) assertEquals(0, calls(m, "acup/gunfeel/gas/GasServer", s), m.name);
        }
    }

    // the effect as GasRegenerationTest has it: 1 HP each 50 >> amplifier ticks
    @Test
    void theGamesEffectIsAsTheTestHasIt() throws IOException {
        ClassNode effect = node("net/minecraft/world/effect/RegenerationMobEffect");
        MethodNode when = effect.methods.stream().filter(m -> m.name.equals("shouldApplyEffectTickThisTick")).findFirst().orElseThrow();
        List<AbstractInsnNode> code = java.util.Arrays.stream(when.instructions.toArray()).filter(i -> i.getOpcode() >= 0).toList();
        assertEquals(50, ((org.objectweb.asm.tree.IntInsnNode) code.get(0)).operand);
        assertEquals(List.of(org.objectweb.asm.Opcodes.BIPUSH, org.objectweb.asm.Opcodes.ILOAD, org.objectweb.asm.Opcodes.ISHR), code.subList(0, 3).stream().map(AbstractInsnNode::getOpcode).toList());
        MethodNode tick = effect.methods.stream().filter(m -> m.name.equals("applyEffectTick")).findFirst().orElseThrow();
        for (AbstractInsnNode i : tick.instructions) if (i instanceof MethodInsnNode x && x.name.equals("heal")) assertEquals(org.objectweb.asm.Opcodes.FCONST_1, x.getPrevious().getOpcode());
    }

    @Test
    void theMixinsAreInTheirConfig() throws IOException {
        try (var in = GasHealing26Test.class.getResourceAsStream("/ntmgunfeel.mixins.json")) {
            assertNotNull(in);
            String config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (String m : WHERE.keySet()) assertTrue(config.contains(m + "\""), m);
            for (String m : List.of("MixinGasFoodHeal", "MixinGasHeal")) assertTrue(config.contains("\"" + m + "\""), m);
        }
    }
}
