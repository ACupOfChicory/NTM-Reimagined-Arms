package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

// AiHatch's facades on 26.2 (N17): offLadder both and wayUp keep the descriptors AiSoldier calls (static, the level,
// the mob or the bot, a packed long back) and only pass on to AiHatchBase with the level's staff and the mob's body;
// the grenade's fall reads the very numbers AiGrenades flies by
class HatchFacades26Test {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        WANT.put("offLadder(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)J",
                List.of("acup/gunfeel/ai/AiHatch.STAFF", "acup/gunfeel/EntityBody.of(Lnet/minecraft/world/entity/Entity;)Lacup/gunfeel/host/Body;",
                        "acup/gunfeel/ai/AiHatchBase.offLadder(Lacup/gunfeel/ai/AiHatchBase$Staff;Ljava/lang/Object;Lacup/gunfeel/host/Body;)J"));
        WANT.put("offLadder(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;II)J",
                List.of("acup/gunfeel/ai/AiHatch.STAFF", "acup/gunfeel/EntityBody.of(Lnet/minecraft/world/entity/Entity;)Lacup/gunfeel/host/Body;",
                        "acup/gunfeel/ai/AiHatchBase.offLadder(Lacup/gunfeel/ai/AiHatchBase$Staff;Ljava/lang/Object;Lacup/gunfeel/host/Body;II)J"));
        WANT.put("wayUp(Lnet/minecraft/server/level/ServerLevel;Lacup/gunfeel/ai/AiBot;Lacup/gunfeel/ai/TargetMemory$Contact;)J",
                List.of("acup/gunfeel/ai/AiHatch.STAFF", "acup/gunfeel/ai/AiBot.body", "acup/gunfeel/ai/AiHatchBase.wayUp(Lacup/gunfeel/ai/AiHatchBase$Staff;Ljava/lang/Object;Lacup/gunfeel/host/Body;Lacup/gunfeel/ai/TargetMemory$Contact;)J"));
    }

    static ClassNode node(Class<?> type) throws Exception {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            assertNotNull(in);
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

    @Test
    void theFacadesKeepTheirDescriptorsAndPassOnToCore() throws Exception {
        Map<String, List<String>> got = new TreeMap<>();
        for (MethodNode m : node(AiHatch.class).methods) {
            if (!m.name.equals("offLadder") && !m.name.equals("wayUp")) continue;
            assertNotEquals(0, m.access & Opcodes.ACC_STATIC, m.name + m.desc);
            List<String> calls = new ArrayList<>();
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                if (i instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
                else if (i instanceof FieldInsnNode f) calls.add(f.owner + "." + f.name);
            }
            got.put(m.name + m.desc, calls);
        }
        assertEquals(WANT, got);
    }

    @Test
    void aGrenadesFallReadsTheNumbersItFliesBy() {
        // AiHatchBase.fallTicks reads AiGrenadesBase's; 26.2's AiGrenades flies by its own, the same bits
        assertEquals(Double.doubleToRawLongBits(0.03), Double.doubleToRawLongBits(AiGrenades.GRAVITY));
        assertEquals(Double.doubleToRawLongBits(0.99), Double.doubleToRawLongBits(AiGrenades.DRAG));
        assertEquals(Double.doubleToRawLongBits(AiGrenades.GRAVITY), Double.doubleToRawLongBits(AiGrenadesBase.GRAVITY));
        assertEquals(Double.doubleToRawLongBits(AiGrenades.DRAG), Double.doubleToRawLongBits(AiGrenadesBase.DRAG));
        // core's AiHatchRunTest holds the fuse left at the foot as 26.2's AiHatch does
        assertEquals(10, AiHatch.FUSE_LEFT);
        assertEquals(AiGrenades.FUSE, AiGrenadesBase.FUSE);
    }
}
