package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimation;
import com.hbm.render.item.weapon.sedna.GunAnimationChannels;

// NTM refuses a clip with a bus the gun's drawing does not know as the animation starts, in the game: here it is the build
class GunClips26Test {
    private static final String GUNS = "com.hbm.render.item.weapon.sedna.";

    static GunAnimationChannels channels(String type) throws Exception {
        var rig = Class.forName(GUNS + type).getDeclaredField("RIG");
        rig.setAccessible(true);
        return (GunAnimationChannels) rig.get(null);
    }

    static double[] at(BusAnimation clip, String bus, int ms) {
        AnimationSequence s = clip.getBus(bus);
        return new double[] {s.getValue(0, ms), s.getValue(1, ms), s.getValue(2, ms)};
    }

    @Test
    void theG3TakesTheThrownMagazine() throws Exception {
        for (int r = MagazineInspect.MIN_RELEASE; r <= MagazineInspect.MAX_RELEASE; r += 50) {
            BusAnimation clip = GunClips.magazineInspect(new BusAnimation(), r);
            assertDoesNotThrow(() -> channels("G3ItemRenderer$Rig").bind(clip));
            assertEquals(r + 1350, clip.getDuration());
            assertArrayEquals(new double[] {0, 0, 0}, at(clip, "MAG", MagazineInspect.PREPARE), 1e-9);
            assertArrayEquals(new double[] {2, -1, 0}, at(clip, "MAG", r), 1e-9);
            assertArrayEquals(new double[] {2, 8, 0}, at(clip, "MAG", r + 350), 1e-6);
        }
    }

    @Test
    void theSexyTakesTheBottle() throws Exception {
        BusAnimation clip = GunClips.bottleInspect();
        assertDoesNotThrow(() -> channels("SexyItemRenderer$Rig").bind(clip));
        assertEquals(3750, clip.getDuration());
        assertArrayEquals(new double[] {8, -11, -2}, at(clip, "BOTTLE", GunClips.SEXY_BOTTLE_WAIT_MS), 1e-9);
        assertArrayEquals(new double[] {3, -3, -5}, at(clip, "BOTTLE", 1250), 1e-6);
    }

    // the hand has the magazine until 1250 ms, the slide goes back after that and shuts with NTM's sound (1500 ms)
    @Test
    void theTargetPistolsSlideWaitsForTheMagazine() throws Exception {
        BusAnimation clip = GunClips.starFReload(new BusAnimation().addBus("SLIDE", new GunMotion().to(0, 0, -1, 250).bus()));
        assertDoesNotThrow(() -> channels("StarFGunModel").bind(clip));
        for (int ms = 0; ms <= GunClips.STAR_F_SLIDE_MS; ms += 50) assertArrayEquals(new double[] {0, 0, 0}, at(clip, "SLIDE", ms), 1e-9);
        assertArrayEquals(new double[] {0, 0, -1}, at(clip, "SLIDE", 1495), 1e-6);
        assertArrayEquals(new double[] {0, 0, 0}, at(clip, "SLIDE", 1580), 1e-6);
        assertEquals(1575, clip.getDuration());
    }

    // aimed, the sawn-off Maresleg and the Broken play the full-length gun's shot (MixinGunConfigAnims)
    @Test
    void theSawnOffTakesTheFullLengthGunsShot() throws Exception {
        List<String> buses = strings("com/hbm/items/weapon/sedna/factory/XFactory12ga", "LAMBDA_MARESLEG_ANIMS");
        assertFalse(buses.isEmpty());
        BusAnimation clip = new BusAnimation();
        for (String bus : buses) clip.addBus(bus, new AnimationSequence());
        assertDoesNotThrow(() -> channels("MareslegGunModel").bind(clip));
    }

    @Test
    void anotherBusIsRefused() {
        BusAnimation clip = new BusAnimation().addBus("NOT_A_BUS", new AnimationSequence());
        assertThrows(IllegalArgumentException.class, () -> channels("G3ItemRenderer$Rig").bind(clip));
    }

    // the strings of the lambda a static field is set to: an animation's are the names of its buses
    static List<String> strings(String type, String field) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = GunClips26Test.class.getClassLoader().getResourceAsStream(type + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        String lambda = null;
        for (MethodNode m : n.methods) if (m.name.equals("<clinit>")) for (var i : m.instructions) {
            if (i instanceof FieldInsnNode f && f.name.equals(field) && f.getPrevious() instanceof InvokeDynamicInsnNode d)
                lambda = ((Handle) d.bsmArgs[1]).getName();
        }
        List<String> out = new ArrayList<>();
        for (MethodNode m : n.methods) if (m.name.equals(lambda)) for (var i : m.instructions) {
            if (i instanceof LdcInsnNode c && c.cst instanceof String s) out.add(s);
        }
        return out;
    }
}
