package acup.gunfeel.ai;

/** A section copied for the tactical map (26.2: {@code TacticalMap.copy}). The states are the version's own, told apart by reference. */
public final class TacticalSnapshots {
    public interface Section<S> {
        boolean hasOnlyAir(Object section);
        void refresh();
        S state(Object section, int x, int y, int z);
        byte voxel(S state);
        byte kind(S state);
    }

    private TacticalSnapshots() { }

    public static <S> SectionSnapshot copy(long key, int version, Object section, Section<S> staff) {
        if (staff.hasOnlyAir(section)) return SectionSnapshot.air(key, version);
        byte[] v = new byte[SectionSnapshot.SIZE], kinds = new byte[SectionSnapshot.SIZE / 4];
        staff.refresh();
        S last = null;
        byte lastV = 0, lastK = 0;
        int i = 0, mixed = 0, firstK = -1;
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    S st = staff.state(section, x, y, z);
                    if (st != last) {
                        last = st;
                        lastV = staff.voxel(st);
                        lastK = staff.kind(st);
                        if (firstK < 0) firstK = lastK;
                        mixed |= lastK ^ firstK;
                    }
                    kinds[i >> 2] |= (byte) (lastK << ((i & 3) << 1));
                    v[i++] = lastV;
                }
        return mixed != 0 ? SectionSnapshot.of(key, version, v, kinds, (byte) 0) : SectionSnapshot.of(key, version, v, null, (byte) firstK);
    }
}
