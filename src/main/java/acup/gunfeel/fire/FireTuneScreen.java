package acup.gunfeel.fire;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

/**
 * TEMPORARY, the owner's test jar (11-21): «сделай мне просто, чтобы я сам мог в игре настроить как лучше, для каждого
 * топлива отдельно»: F10 opens sliders for the stream's tongues and cone by fuel, at once in play, kept in the game's
 * config folder and shown as a line to be made constants. Goes with the F9 switch once he has his numbers.
 */
final class FireTuneScreen extends Screen {
    static final String FILE = "ntmgunfeel-fire-tune.txt";
    static final int[] FUELS = {FireStreamDrops.DIESEL, FireStreamDrops.GAS, FireStreamDrops.NAPALM, FireStreamDrops.BALEFIRE};
    static final String[] NAMES = {"Дизель", "Газ", "Напалм", "Balefire"};

    /** A setting: its key in the file, its label (%s: the value), its values by fuel, range, step, hint. */
    record Row(String key, String label, double[] values, double min, double max, double step, String hint) {
        String text(double v) {
            return label.formatted(number(v, step));
        }
    }

    static final Row[] ROWS = {
            new Row("tongue_full", "Языки полные с %s бл", FireStreamDrops.TUNE_TONGUE_FULL, 0.5, 8, 0.1,
                    "Языки: полная ширина к этому расстоянию. Дальше него от дула языки рождаются по всей ширине струи и отлетают как обычно; ближе — уже и спокойнее, плавно."),
            new Row("tongue_near", "Языки у дула: %s", FireStreamDrops.TUNE_TONGUE_NEAR, 0, 1, 0.01,
                    "Языки: радиус у дула. Как далеко от оси рождаются языки у самого дула, доля полной ширины: 0 — прямо в струе, 1 — как вдали."),
            new Row("tongue_drift", "Отлёт у дула: %s", FireStreamDrops.TUNE_TONGUE_DRIFT, 0, 1, 0.01,
                    "Языки: отлёт у дула. Как сильно языки у дула уходят вбок и вверх, доля обычного: 0 — летят вдоль струи, 1 — как вдали."),
            new Row("cone_from", "Конус с %s бл", FireStreamDrops.TUNE_CONE_FROM, 0, 5.5, 0.1,
                    "Конус: начало раскрытия. С какого расстояния от дула струя начинает расширяться. Ширина на 6 блоках при этом не меняется: раньше — значит плавнее."),
            new Row("cone_at6", "Конус на 6 бл: ×%s", FireStreamDrops.TUNE_CONE_AT6, 0.2, 3, 0.05,
                    "Конус: ширина на 6 блоках. Во сколько раз струя на 6 блоках шире (больше 1) или уже (меньше 1), чем в X2223."),
    };
    // X2223's, for «Сбросить»
    static final double[][] FIRST = new double[ROWS.length][];
    static {
        for (int r = 0; r < ROWS.length; r++) FIRST[r] = ROWS[r].values.clone();
    }

    FireTuneScreen() {
        super(Component.literal("Струя огнемёта: настройка по топливам"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        int cols = FUELS.length, gap = 6, w = Math.min(190, (width - 8 - gap * (cols - 1)) / cols), left = (width - w * cols - gap * (cols - 1)) / 2;
        for (int c = 0; c < cols; c++)
            for (int r = 0; r < ROWS.length; r++) addRenderableWidget(new Slider(ROWS[r], FUELS[c], left + c * (w + gap), 34 + r * 24, w, 20));
        int y = 34 + ROWS.length * 24 + 4;
        addRenderableWidget(Button.builder(Component.literal("Сбросить всё (как X2223)"), b -> {
            reset();
            save();
            rebuildWidgets();
        }).bounds(width / 2 - 154, y, 150, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Готово"), b -> onClose()).bounds(width / 2 + 4, y, 150, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
        // light: the stream behind stays seen
        g.fill(0, 0, width, height, 0x60101018);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractRenderState(g, mx, my, a);
        g.text(font, title, (width - font.width(title)) / 2, 6, 0xFFFFCC55);
        int cols = FUELS.length, gap = 6, w = Math.min(190, (width - 8 - gap * (cols - 1)) / cols), left = (width - w * cols - gap * (cols - 1)) / 2;
        for (int c = 0; c < cols; c++) g.text(font, NAMES[c], left + c * (w + gap) + (w - font.width(NAMES[c])) / 2, 22, 0xFFFFFFFF);
        int y = 34 + ROWS.length * 24 + 30;
        g.text(font, note(), 6, y, 0xFFB0B0B0);
        for (int c = 0; c < cols; c++) g.text(font, line(c), 6, y += 11, 0xFFE0E0E0);
    }

    /** X2223's values back. */
    static void reset() {
        for (int r = 0; r < ROWS.length; r++) System.arraycopy(FIRST[r], 0, ROWS[r].values, 0, FIRST[r].length);
    }

    /** The lines under the sliders (the check: they fit). */
    List<String> lines() {
        List<String> l = new ArrayList<>();
        l.add(note());
        for (int c = 0; c < FUELS.length; c++) l.add(line(c));
        return l;
    }

    /** Where the last of those lines ends, from the top (the check: within the screen). */
    int linesBottom() {
        return 34 + ROWS.length * 24 + 30 + 11 * FUELS.length + 9;
    }

    private static String note() {
        return "Сразу в игре; сохранено в config/" + FILE + ". Строка для констант:";
    }

    @Override
    public void onClose() {
        save();
        Minecraft.getInstance().gui.setScreen(null);
    }

    // one fuel's values as a line
    private static String line(int c) {
        StringBuilder b = new StringBuilder(NAMES[c]).append(':');
        for (Row r : ROWS) b.append(' ').append(r.key).append('=').append(number(r.values[FUELS[c]], r.step));
        return b.toString();
    }

    private static String number(double v, double step) {
        return String.format(Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", v);
    }

    static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }

    /** The owner's values, if he set any (at the client's start). */
    static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            for (String l : Files.readAllLines(f)) {
                int colon = l.indexOf(':');
                if (colon < 0) continue;
                int c = List.of(NAMES).indexOf(l.substring(0, colon).trim());
                if (c < 0) continue;
                for (String kv : l.substring(colon + 1).trim().split("\\s+")) {
                    String[] p = kv.split("=");
                    if (p.length != 2) continue;
                    for (Row r : ROWS)
                        if (r.key.equals(p[0])) r.values[FUELS[c]] = Math.clamp(Double.parseDouble(p[1]), r.min, r.max);
                }
            }
        } catch (Exception e) {
            // a broken file: X2223's values
        }
    }

    static void save() {
        try {
            List<String> out = new ArrayList<>();
            for (int c = 0; c < FUELS.length; c++) out.add(line(c));
            Files.write(file(), out);
        } catch (Exception e) {
            // not kept; still in play
        }
    }

    final class Slider extends AbstractSliderButton {
        final Row row;
        final int fuel;

        Slider(Row row, int fuel, int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal(row.text(row.values[fuel])), (row.values[fuel] - row.min) / (row.max - row.min));
            this.row = row;
            this.fuel = fuel;
            setTooltip(Tooltip.create(Component.literal(row.hint)));
        }

        private double target() {
            double v = row.min + value * (row.max - row.min);
            return Math.clamp(Math.round(v / row.step) * row.step, row.min, row.max);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(row.text(target())));
        }

        @Override
        protected void applyValue() {
            row.values[fuel] = target();
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            super.onRelease(event);
            save();
        }

        // the check's: as a drag to this share of the width and a let-go
        void standSet(double share) {
            value = Math.clamp(share, 0.0, 1.0);
            applyValue();
            updateMessage();
            save();
        }
    }
}
