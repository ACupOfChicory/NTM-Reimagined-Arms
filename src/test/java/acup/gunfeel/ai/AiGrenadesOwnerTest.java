package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;

class AiGrenadesOwnerTest {
    private static long calls(String type, String method, String owner, String name) throws Exception {
        ClassNode node = new ClassNode();
        try (var in = AiGrenadesOwnerTest.class.getClassLoader().getResourceAsStream(type + ".class")) {
            assertNotNull(in);
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        long count = 0;
        for (var m : node.methods) if (m.name.equals(method))
            for (var instruction : m.instructions)
                if (instruction instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(name)) count++;
        return count;
    }

    @Test void ownerReadsKeepTheOriginalCallSites() throws Exception {
        assertEquals(1, calls("acup/gunfeel/EntityBody", "owner", "net/minecraft/world/entity/projectile/Projectile", "getOwner"));
        assertEquals(1, calls("acup/gunfeel/ai/AiGrenadesBase", "oldest", "acup/gunfeel/host/Body", "owner"));
        for (var site : Map.of("dangerNow", 2, "ownSide", 1).entrySet())
            assertEquals(site.getValue().longValue(), calls("acup/gunfeel/ai/AiGrenadesBase", site.getKey(),
                    "acup/gunfeel/host/Body", "owner"));
    }

    @Test void launchHasOneSpawnAndTheReplayHasNone() throws Exception {
        assertEquals(1, calls("acup/gunfeel/ai/AiGrenades", "launch", "net/minecraft/server/level/ServerLevel", "addFreshEntity"));
        assertEquals(0, calls("acup/gunfeel/ai/AiGrenadesOld", "replayToss", "net/minecraft/server/level/ServerLevel", "addFreshEntity"));
    }

    @Test void decisionsReadOneWorldAndPassBurstCoordinatesWithoutCopies() throws Exception {
        assertEquals(1, calls("acup/gunfeel/ai/AiGrenadesBase", "dangerNow", "acup/gunfeel/host/Worlds", "of"));
        assertEquals(1, calls("acup/gunfeel/ai/AiGrenadesBase", "dangerNow", "acup/gunfeel/host/WorldView", "gameTime"));
        for (String method : new String[] {"refugeNow", "othersReach", "behind"})
            assertEquals(0, calls("acup/gunfeel/ai/AiGrenades", method, "acup/gunfeel/Vecs", "of"));
    }

    @Test void dangerFactoryIsOneCaptureFreeLambdaAndStaffHasNoOwnNearBridge() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = getClass().getClassLoader().getResourceAsStream("acup/gunfeel/ai/AiGrenades.class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        int makers = 0;
        for (var method : node.methods) for (var instruction : method.instructions)
            if (instruction instanceof InvokeDynamicInsnNode lambda && lambda.desc.endsWith("AiGrenadesBase$DangerMaker;")) {
                assertEquals("()Lacup/gunfeel/ai/AiGrenadesBase$DangerMaker;", lambda.desc);
                assertEquals("<clinit>", method.name);
                makers++;
            }
        assertEquals(1, makers);
        assertEquals(0, AiGrenadesBase.Staff.class.getTypeParameters().length);
        for (var method : AiGrenadesBase.Staff.class.getDeclaredMethods()) assertNotEquals("ownNear", method.getName());
        for (String name : new String[] {"dangerNow", "ownSide"})
            assertEquals(0, calls("acup/gunfeel/ai/AiGrenades", name, "net/minecraft/world/entity/projectile/Projectile", "getOwner"));
    }
}
