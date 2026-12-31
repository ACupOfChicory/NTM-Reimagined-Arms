package acup.ntmarms.gas;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import acup.ntmarms.CoreServices;
import acup.ntmarms.host.GasGround;
import net.minecraft.core.QuartPos;

// The poisoned ground's reads on 26.2 (GasPoison.Reads): each one the game call GasPoison's tick made in its place before
// the sums went to core (6fffc73; notes/ports-base/codex-runs/bravo/g3-chains), and core's quart is QuartPos.fromBlock
class GasPoisonReads26Test {
    static ClassNode node(Class<?> type) throws Exception {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            assertNotNull(in);
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

    static List<String> accesses(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) out.add(x.owner + "." + x.name + x.desc);
            if (i instanceof FieldInsnNode x) out.add(x.owner + "." + x.name + ":" + x.desc);
        }
        return out;
    }

    static MethodNode own(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name) && (m.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) == 0).findFirst().orElseThrow();
    }

    @Test
    void eachReadIsItsGameCall() throws Exception {
        Class<?> reads = CoreServices.root().port(GasGround.class).getClass();
        assertEquals("acup.ntmarms.gas.GasPoison$Reads", reads.getName());
        ClassNode n = node(reads);
        String L = "net/minecraft/world/level/Level.";
        Map<String, List<String>> expected = new TreeMap<>(Map.of(
                "clouds", List.of("acup/ntmarms/smoke/SmokeClouds.get(Lnet/minecraft/world/level/Level;)Lacup/ntmarms/smoke/SmokeClouds;"),
                "dry", List.of("net/minecraft/core/BlockPos.<init>(III)V", L + "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
                        "net/minecraft/world/level/material/FluidState.isEmpty()Z"),
                "paint", List.of("acup/ntmarms/gas/GasPoison.paint(Lnet/minecraft/server/level/ServerLevel;JI)Z"),
                "poisoned", List.of("net/minecraft/core/QuartPos.toBlock(I)I", "net/minecraft/core/QuartPos.toBlock(I)I", "net/minecraft/core/BlockPos.<init>(III)V",
                        "acup/ntmarms/gas/GasPoison.poisoned(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"),
                // G4: GasStir's and GasGrenades' (and ChemClouds' since G2) calls of the smoke
                "stir", List.of("acup/ntmarms/smoke/SmokeClouds$Stir.<init>(IZDDDDDDFF)V",
                        "acup/ntmarms/smoke/SmokeClouds.stir(Lnet/minecraft/server/level/ServerLevel;Lacup/ntmarms/smoke/SmokeClouds$Stir;Ljava/util/function/Predicate;)I"),
                "spawn", List.of("net/minecraft/world/phys/Vec3.<init>(DDD)V", "net/minecraft/world/phys/Vec3.<init>(DDD)V",
                        "acup/ntmarms/smoke/SmokeClouds.spawn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lacup/ntmarms/smoke/SmokeKind;F)I")));
        Map<String, List<String>> actual = new TreeMap<>();
        for (String m : expected.keySet()) actual.put(m, accesses(own(n, m)));
        assertEquals(expected, actual);
    }

    // a turned cell is painted with the game's calls of the old paint, in its order, less the grouping by chunk
    @Test
    void paintIsTheOldPaintOfOneCell() throws Exception {
        List<String> calls = accesses(own(node(GasPoison.class), "paint")).stream()
                .filter(s -> s.startsWith("net/minecraft/") && !s.contains("QuartPos")).toList();
        assertEquals(List.of(
                "net/minecraft/server/level/ServerLevel.registryAccess()Lnet/minecraft/core/RegistryAccess;",
                "net/minecraft/core/registries/Registries.BIOME:Lnet/minecraft/resources/ResourceKey;",
                "net/minecraft/core/RegistryAccess.lookupOrThrow(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Registry;",
                "net/minecraft/core/Registry.get(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;",
                "net/minecraft/world/level/chunk/status/ChunkStatus.FULL:Lnet/minecraft/world/level/chunk/status/ChunkStatus;",
                "net/minecraft/server/level/ServerLevel.getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
                "net/minecraft/server/level/ServerLevel.getChunkSource()Lnet/minecraft/server/level/ServerChunkCache;",
                "net/minecraft/server/level/ServerChunkCache.randomState()Lnet/minecraft/world/level/levelgen/RandomState;",
                "net/minecraft/world/level/levelgen/RandomState.sampler()Lnet/minecraft/world/level/biome/Climate$Sampler;",
                "net/minecraft/world/level/chunk/ChunkAccess.fillBiomesFromNoise(Lnet/minecraft/world/level/biome/BiomeResolver;Lnet/minecraft/world/level/biome/Climate$Sampler;)V",
                "net/minecraft/world/level/chunk/ChunkAccess.markUnsaved()V",
                "net/minecraft/server/level/ServerLevel.getChunkSource()Lnet/minecraft/server/level/ServerChunkCache;",
                "net/minecraft/server/level/ServerChunkCache.chunkMap:Lnet/minecraft/server/level/ChunkMap;",
                "net/minecraft/server/level/ChunkMap.resendBiomesForChunks(Ljava/util/List;)V"), calls);
    }

    // dry's whole code: the level, a new BlockPos of x, y, z as given, its fluid, empty
    @Test
    void dryAsksTheBlockItIsGiven() throws Exception {
        MethodNode m = own(node(GasPoison.Reads.class), "dry");
        StringBuilder b = new StringBuilder();
        for (AbstractInsnNode i : m.instructions) {
            if (i.getOpcode() < 0) continue;
            b.append(i.getOpcode());
            if (i instanceof org.objectweb.asm.tree.VarInsnNode v) b.append(':').append(v.var);
            if (i instanceof org.objectweb.asm.tree.TypeInsnNode t) b.append(':').append(t.desc);
            b.append(' ');
        }
        // aload 1, checkcast Level, new BlockPos, dup, iload 2 3 4, <init>, getFluidState, isEmpty, ireturn
        assertEquals("25:1 192:net/minecraft/world/level/Level 187:net/minecraft/core/BlockPos 89 21:2 21:3 21:4 183 182 182 172 ", b.toString());
    }

    // the old paint's numbers for its cell (6fffc73): x and z out of the key, the floor's range in biome cells
    @Test
    void aCellIsWhatTheOldPaintTookOutOfItsKey() {
        int[] qs = {Integer.MIN_VALUE, -500_001, -501, -1, 0, 1, 250, 499_999, Integer.MAX_VALUE};
        for (int qx : qs)
            for (int qz : qs)
                for (int y = -80; y <= 330; y += 7) {
                    long key = GasSoil.key(qx, qz);
                    long[] was = {(int) (key >> 32), (int) (long) key, QuartPos.fromBlock(y - GasPoison.BELOW), QuartPos.fromBlock(y + GasPoison.ABOVE)};
                    assertArrayEquals(was, java.util.Arrays.copyOf(GasPoison.cell(key, y), 4), qx + "," + qz + " y " + y);
                    assertEquals(qx, GasPoison.cell(key, y)[0]);
                    assertEquals(qz, GasPoison.cell(key, y)[1]);
                }
        assertEquals(4, GasPoison.BELOW);
        assertEquals(12, GasPoison.ABOVE);
    }

    // the old paint grouped the turned cells by chunk; a biome cell (4 by 4 at a multiple of 4) never crosses a chunk's
    // border, so its one chunk is the chunk of each of its 16 columns, and the chunk the new paint takes
    @Test
    void aCellIsInOneChunk() {
        for (int qx = -70; qx <= 70; qx++)
            for (int qz = -70; qz <= 70; qz += 3) {
                long[] q = GasPoison.cell(GasSoil.key(qx, qz), 64);
                for (int dx = 0; dx < 4; dx++)
                    for (int dz = 0; dz < 4; dz++) {
                        net.minecraft.core.BlockPos column = new net.minecraft.core.BlockPos(QuartPos.toBlock(qx) + dx, 64, QuartPos.toBlock(qz) + dz);
                        assertEquals(net.minecraft.core.SectionPos.blockToSectionCoord(column.getX()), q[4], qx + "," + qz + " x");
                        assertEquals(net.minecraft.core.SectionPos.blockToSectionCoord(column.getZ()), q[5], qx + "," + qz + " z");
                    }
                // and the old paint's own chunk of it: new ChunkPos(toBlock(qx) >> 4, toBlock(qz) >> 4)
                net.minecraft.world.level.ChunkPos old = net.minecraft.world.level.ChunkPos.unpack(new net.minecraft.world.level.ChunkPos(QuartPos.toBlock(qx) >> 4, QuartPos.toBlock(qz) >> 4).pack());
                assertEquals(old.x(), q[4]);
                assertEquals(old.z(), q[5]);
            }
    }

    // paint asks for the chunk the cell gives: getChunk's x from cell()[4], its z from cell()[5] (each local followed back
    // to the array index it was loaded from), not one for the other
    @Test
    void paintTakesTheCellsChunkXThenZ() throws Exception {
        MethodNode m = own(node(GasPoison.class), "paint");
        Map<Integer, Integer> fromIndex = new java.util.HashMap<>();
        List<AbstractInsnNode> code = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() >= 0) code.add(i);
        int call = -1;
        for (int k = 0; k < code.size(); k++) {
            AbstractInsnNode i = code.get(k);
            // aload a, iconst_n, laload, l2i, istore v: v is cell()[n]
            if (i.getOpcode() == org.objectweb.asm.Opcodes.ISTORE && k >= 3 && code.get(k - 1).getOpcode() == org.objectweb.asm.Opcodes.L2I
                    && code.get(k - 2).getOpcode() == org.objectweb.asm.Opcodes.LALOAD)
                fromIndex.put(((org.objectweb.asm.tree.VarInsnNode) i).var, code.get(k - 3).getOpcode() - org.objectweb.asm.Opcodes.ICONST_0);
            if (i instanceof MethodInsnNode x && x.name.equals("getChunk")) call = k;
        }
        assertTrue(call > 4, "getChunk");
        // getChunk(x, z, FULL, false): iload x, iload z, getstatic FULL, iconst_0, invoke
        var x = (org.objectweb.asm.tree.VarInsnNode) code.get(call - 4);
        var z = (org.objectweb.asm.tree.VarInsnNode) code.get(call - 3);
        assertEquals(4, fromIndex.get(x.var), "chunk x from cell()[4]");
        assertEquals(5, fromIndex.get(z.var), "chunk z from cell()[5]");
    }

    @Test
    void quartIsQuartPos() {
        int[] at = {Integer.MIN_VALUE, Integer.MIN_VALUE + 3, -1_000_001, -5, -4, -3, -1, 0, 1, 3, 4, 5, 1_000_003, Integer.MAX_VALUE - 2, Integer.MAX_VALUE};
        for (int x : at) assertEquals(QuartPos.fromBlock(x), GasPoisonBase.quart(x), "x=" + x);
        for (int x = -4096; x <= 4096; x++) assertEquals(QuartPos.fromBlock(x), GasPoisonBase.quart(x), "x=" + x);
    }

    // what the game asked of GasPoison by name keeps its type (GasSetup, MixinPoisonTick, GasSoilStand: descriptors as
    // before), the rest comes from the base
    @Test
    void theGameStillCallsGasPoison() throws Exception {
        ClassNode n = node(GasPoison.class);
        assertEquals("acup/ntmarms/gas/GasPoisonBase", n.superName);
        for (String[] m : new String[][] {{"tick", "(Lnet/minecraft/server/level/ServerLevel;)V"}, {"forget", "(Lnet/minecraft/world/level/Level;)V"},
                {"sumAt", "(Lnet/minecraft/world/level/Level;II)F"}})
            assertTrue(n.methods.stream().anyMatch(x -> x.name.equals(m[0]) && x.desc.equals(m[1])), m[0] + m[1]);
    }
}
