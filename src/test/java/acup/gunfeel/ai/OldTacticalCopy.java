package acup.gunfeel.ai;

import acup.gunfeel.ai.TerrainMapContract.ServerLevel;
import acup.gunfeel.ai.TerrainMapContract.LevelChunk;
import acup.gunfeel.ai.TerrainMapContract.LevelChunkSection;
import acup.gunfeel.ai.TerrainMapContract.BlockState;
import acup.gunfeel.ai.TerrainMapContract.BlockClasses;
import acup.gunfeel.ai.TerrainMapContract.AiBlockKinds;

// Эталон c6ab042: исходный метод, окружение сокращено до его полей.
final class OldTacticalCopy {
 final ServerLevel level;
 long snapshots,snapshotNanos;
 OldTacticalCopy(ServerLevel level) { this.level=level; }
     SectionSnapshot copy(long key, int sx, int sy, int sz, int version) {
        if (!(level.getChunkSource().getChunkNow(sx, sz) instanceof LevelChunk chunk)) return null;
        long t0 = System.nanoTime();
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
        SectionSnapshot snap;
        if (section.hasOnlyAir()) snap = SectionSnapshot.air(key, version);
        else {
            byte[] v = new byte[SectionSnapshot.SIZE], kinds = new byte[SectionSnapshot.SIZE / 4];
            AiBlockKinds.refresh();
            BlockState last = null;
            byte lastV = 0, lastK = 0;
            int i = 0, mixed = 0, firstK = -1;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState st = section.getBlockState(x, y, z);
                        if (st != last) {
                            last = st;
                            lastV = BlockClasses.of(st);
                            lastK = AiBlockKinds.of(st);
                            if (firstK < 0) firstK = lastK;
                            mixed |= lastK ^ firstK;
                        }
                        kinds[i >> 2] |= (byte) (lastK << ((i & 3) << 1));
                        v[i++] = lastV;
                    }
            snap = mixed != 0 ? SectionSnapshot.of(key, version, v, kinds, (byte) 0) : SectionSnapshot.of(key, version, v, null, (byte) firstK);
        }
        snapshots++;
        snapshotNanos += System.nanoTime() - t0;
        return snap;
    }
}
