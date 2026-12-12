package acup.gunfeel;

import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.util.Vec3;

/** What the test log (TestLog, core) takes from 1.7.10: the game's own values as a line shows them. */
public final class TestLogPrint implements TestLog.Printer {
    @Override
    public String print(Object v, boolean exact) {
        if (v instanceof Vec3 p)
            return exact ? Trace.vec(p.xCoord, p.yCoord, p.zCoord) : String.format(Locale.ROOT, "%.3f,%.3f,%.3f", p.xCoord, p.yCoord, p.zCoord);
        if (v instanceof BlockAt p) return p.x() + "," + p.y() + "," + p.z();
        if (v instanceof BlockStates.State s) return exact ? BlockStates.key(s) : name(s.block());
        if (v instanceof Block b) return name(b);
        return null;
    }

    private static String name(Block b) {
        return BlockIds.canonical(Block.blockRegistry.getNameForObject(b));
    }
}
