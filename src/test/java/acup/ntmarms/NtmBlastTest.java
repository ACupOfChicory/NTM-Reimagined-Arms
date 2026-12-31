package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;

import acup.ntmarms.gas.GasSetup;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;

// NTM's blast is the game's explosion since 1.0.5 and sends its event: the suppression, the gas and the smoke are told of
// it once, by the mixins in ComposableExplosion.explode, and the listeners of the event leave it out
public class NtmBlastTest {
    private static final String SUPPRESSION = "acup/ntmarms/SuppressionServer", GAS = "acup/ntmarms/gas/GasStir", SMOKE = "acup/ntmarms/smoke/SmokeHole";

    /** an NTM blast at a point, in no world */
    public static ComposableExplosion blast(double x, double y, double z) throws Exception {
        ComposableExplosion e = made(ComposableExplosion.class);
        double[] at = {x, y, z};
        for (int i = 0; i < 3; i++) {
            Field f = ComposableExplosion.class.getDeclaredField(String.valueOf("xyz".charAt(i)));
            f.setAccessible(true);
            f.setDouble(e, at[i]);
        }
        return e;
    }

    // with no constructor run: it asks the world
    private static <T> T made(Class<T> type) throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) f.get(null)).allocateInstance(type));
    }

    @Test
    void ntmsBlastIsToldFromTheGames() throws Exception {
        assertTrue(NtmBlast.own(blast(0, 0, 0)));
        assertFalse(NtmBlast.own(made(ServerExplosion.class)));
        assertFalse(NtmBlast.own(null));
        assertEquals(new Vec3(1.5, -2, 3), NtmBlast.at(blast(1.5, -2, 3)));
    }

    // the balance's table counts a weapon's blast from this: its own number, less with the distance over the range, none
    // for one who is an eighth in sight or less
    @Test
    void aWeaponsBlastHurtsByItsOwnNumber() throws Exception {
        var damage = WeaponExplosionEntityProcessor.class.getDeclaredMethod("damage", double.class, float.class, double.class, float.class);
        damage.setAccessible(true);
        var weapon = new WeaponExplosionEntityProcessor(1.0, 37F);
        for (double distance : new double[] {0, 0.1, 0.5, 0.93, 1}) for (float seen : new float[] {0.125F, 0.4F, 1F})
            assertEquals((float) (37F * (1 - distance)), damage.invoke(weapon, distance, seen, (1 - distance) * seen, 10F));
        assertEquals(0F, damage.invoke(weapon, 0.1, 0.12F, 0.1, 10F));
    }

    @Test
    void theListenersLeaveNtmsBlastOut() throws Exception {
        leavesOut(SuppressionServer.class, "(Lnet/minecraft/world/level/Explosion;)V", List.of(SUPPRESSION));
        leavesOut(GasSetup.class, "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/Explosion;)V", List.of(GAS, SMOKE));
    }

    @Test
    void theMixinsTellOfItOnce() throws Exception {
        List<String> told = new ArrayList<>();
        for (String mixin : List.of("MixinSuppressionBlast", "MixinExplosionContext"))
            for (MethodNode m : node("/acup/ntmarms/mixin/" + mixin + ".class").methods) told.addAll(told(m));
        assertEquals(List.of(SUPPRESSION, GAS, SMOKE), told);
    }

    // a listener's method asks NtmBlast.own and returns on it before it tells anyone, then tells each once
    private static void leavesOut(Class<?> listener, String desc, List<String> tells) throws Exception {
        MethodNode m = node("/" + listener.getName().replace('.', '/') + ".class").methods.stream()
                .filter(x -> x.name.equals("blast") && x.desc.equals(desc)).findFirst().orElseThrow();
        assertEquals(tells, told(m));
        for (AbstractInsnNode i : m.instructions) {
            if (!(i instanceof MethodInsnNode c)) continue;
            assertFalse(tells.contains(c.owner) && c.name.equals("blast"), "told before it asked whose blast it is");
            if (!c.owner.equals("acup/ntmarms/NtmBlast") || !c.name.equals("own")) continue;
            JumpInsnNode jump = (JumpInsnNode) i.getNext();
            assertEquals(org.objectweb.asm.Opcodes.IFEQ, jump.getOpcode());
            AbstractInsnNode next = jump.getNext();
            while (next.getOpcode() < 0) next = next.getNext();
            assertEquals(org.objectweb.asm.Opcodes.RETURN, next.getOpcode());
            return;
        }
        throw new AssertionError(listener + " does not ask whose blast it is");
    }

    // whom a method tells of a blast, in order
    private static List<String> told(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions)
            if (i instanceof MethodInsnNode c && c.name.equals("blast") && List.of(SUPPRESSION, GAS, SMOKE).contains(c.owner)) out.add(c.owner);
        return out;
    }

    private static ClassNode node(String path) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = NtmBlastTest.class.getResourceAsStream(path)) {
            new ClassReader(in).accept(n, 0);
        }
        return n;
    }
}
