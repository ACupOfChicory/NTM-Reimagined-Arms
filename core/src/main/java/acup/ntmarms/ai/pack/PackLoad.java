package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtNumbers;
import acup.ntmarms.ModLog;

/**
 * An author's files taken in with the server's data: the balance is read there and then, before the world's mobs come;
 * the bots at the first need after it on the server's thread (an item's stack cannot be made while the data loads).
 */
public final class PackLoad {
    /** the problems told in the chat at once; the rest are in the log */
    private static final int TOLD = 5;

    /** taken in and not yet read */
    private static volatile @Nullable PackFiles files;

    private PackLoad() {
    }

    /** the files of a load; mob: whether there is one of this id */
    public static void take(PackFiles found, Predicate<String> mob) {
        BalancePack balance = BalancePack.read(found, HurtNumbers.table(), mob::test);
        HurtNumbers.tune(balance.lines);
        if (!balance.changed.isEmpty()) ModLog.LOGGER.info("pack: {} lines of the balance changed", balance.changed.size());
        files = found;
    }

    /** some are taken in and not read yet */
    public static boolean fresh() {
        return files != null;
    }

    /** the author's records as the last load left them; server thread */
    public static BotPack current(PackKnown known) {
        PackFiles f = files;
        if (f != null) {
            files = null;
            BotPack pack = BotPack.read(f, known);
            BotPack.set(pack);
            for (PackProblem p : pack.problems) {
                if (p.error()) ModLog.LOGGER.error("pack: {}", p);
                else ModLog.LOGGER.warn("pack: {}", p);
            }
            ModLog.LOGGER.info("pack: {}", pack.counts());
        }
        return BotPack.current();
    }

    /** a line of the operators' chat; of: the problem it tells, null: how many more there are */
    public record Line(String text, @Nullable PackProblem of) {
    }

    public static String line(PackProblem p) {
        return "Arms pack: " + p;
    }

    /** what an operator is told of what is wrong; warnings too: as the files were just loaded */
    public static List<Line> told(BotPack pack, boolean warnings) {
        List<Line> out = new ArrayList<>();
        int more = 0;
        for (PackProblem p : pack.problems) {
            if (!warnings && !p.error()) continue;
            if (out.size() < TOLD) out.add(new Line(line(p), p));
            else more++;
        }
        if (more > 0) out.add(new Line(more + " more: /armsai pack check", null));
        return out;
    }
}
