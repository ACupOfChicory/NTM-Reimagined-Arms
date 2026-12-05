package acup.gunfeel.ai;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** The legs' record (what it is: 26.2's {@code AiLegsLog}): its file, opened at the first tick, and its line. */
public final class AiLegsLogBase {
    public static final String PROPERTY = "ntmgunfeel.checkAiLegs";
    private PrintWriter out;
    private boolean opened;
    private int fight;

    public void begin() { fight++; }

    public boolean open() {
        if (!opened) {
            opened = true;
            String f = System.getProperty(PROPERTY);
            if (f != null && !f.isBlank()) try {
                Files.createDirectories(Path.of(f).toAbsolutePath().getParent());
                out = new PrintWriter(Files.newBufferedWriter(Path.of(f), StandardCharsets.UTF_8));
                out.println("fight\ttick\tid\tx\tz\tbodyYaw\tstance\tlean\tprevLean\tleanTick\tarms\taction\tactionTick\tactionTicks\tmode\tspot\twhy\tstage");
            } catch (IOException e) {
                out = null;
            }
        }
        return out != null;
    }

    public void row(long tick, int id, double x, double z, float bodyYaw, byte stance, byte lean, byte prevLean,
            long leanTick, byte arms, byte action, long actionTick, int actionTicks, String mode, double spot, String why, String stage) {
        out.printf(Locale.ROOT, "%d\t%d\t%d\t%.4f\t%.4f\t%.2f\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%s\t%.2f\t%s\t%s%n", fight, tick, id, x, z,
                bodyYaw, stance, lean, prevLean, leanTick, arms, action, actionTick, actionTicks, mode, spot, why, stage);
    }

    public void flush() { if (out != null) out.flush(); }
}
