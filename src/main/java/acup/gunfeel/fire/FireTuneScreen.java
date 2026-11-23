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

import acup.gunfeel.GunFeel;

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
            new Row("width", "Ширина у дула: %s бл", FireStreamDrops.TUNE_WIDTH, 0, 1.5, 0.05,
                    "Струя: ширина у самого дула. Струя такой ширины с дула и дальше (раскрытие прибавляется к ней): 0 — тонкая нить, как в X2223."),
            new Row("open_from", "Раскрывается с %s бл", FireStreamDrops.TUNE_OPEN_FROM, 0, 10, 0.1,
                    "Струя: где начинает раскрываться. До этого расстояния от дула она почти не шире, чем у дула; дальше расширяется. Ширина на другом расстоянии к этому не привязана."),
            new Row("open", "Раскрытие: ×%s", FireStreamDrops.TUNE_OPEN, 0, 5, 0.05,
                    "Струя: насколько широко раскрывается после начала. 1 — как в X2223, 0 — не раскрывается совсем, 2 — вдвое шире на том же расстоянии."),
            new Row("tongue_full", "Языки полные с %s бл", FireStreamDrops.TUNE_TONGUE_FULL, 0.5, 8, 0.1,
                    "Языки: полная ширина к этому расстоянию. Дальше него от дула языки рождаются по всей ширине струи и отлетают как обычно; ближе — уже и спокойнее, плавно."),
            new Row("tongue_near", "Языки у дула: %s", FireStreamDrops.TUNE_TONGUE_NEAR, 0, 1, 0.01,
                    "Языки: радиус у дула. Как далеко от оси рождаются языки у самого дула, доля полной ширины: 0 — прямо в струе, 1 — как вдали."),
            new Row("tongue_drift", "Отлёт у дула: %s", FireStreamDrops.TUNE_TONGUE_DRIFT, 0, 1, 0.01,
                    "Языки: отлёт у дула. Как сильно языки у дула уходят вбок и вверх, доля обычного: 0 — летят вдоль струи, 1 — как вдали."),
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

    // the fuel whose sliders are shown (a tab each: four columns went past a small window's width), kept between opens
    static int tab;
    // where things are, from the top (fits 240: the smallest GUI height)
    private static final int TABS_Y = 14, SLIDERS_Y = 36, PITCH = 21, BUTTONS_Y = SLIDERS_Y + 6 * PITCH + 1, NOTE_Y = BUTTONS_Y + 22;

    @Override
    protected void init() {
        int cols = FUELS.length, gap = 4, tw = Math.min(80, (width - 8 - gap * (cols - 1)) / cols), left = (width - tw * cols - gap * (cols - 1)) / 2;
        for (int c = 0; c < cols; c++) {
            int k = c;
            Button b = Button.builder(Component.literal(c == tab ? "▶ " + NAMES[c] : NAMES[c]), p -> {
                tab = k;
                rebuildWidgets();
            }).bounds(left + c * (tw + gap), TABS_Y, tw, 20).build();
            b.active = c != tab;
            addRenderableWidget(b);
        }
        int w = Math.min(260, width - 16), x = (width - w) / 2;
        for (int r = 0; r < ROWS.length; r++) addRenderableWidget(new Slider(ROWS[r], FUELS[tab], x, SLIDERS_Y + r * PITCH, w, 20));
        int bw = Math.min(150, (width - 20) / 2);
        addRenderableWidget(Button.builder(Component.literal("Сбросить всё"), b -> {
            reset();
            save();
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.literal("Все топлива — как в X2223."))).bounds(width / 2 - bw - 4, BUTTONS_Y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Готово"), b -> onClose()).bounds(width / 2 + 4, BUTTONS_Y, bw, 20).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
        // light: the stream behind stays seen
        g.fill(0, 0, width, height, 0x60101018);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractRenderState(g, mx, my, a);
        g.text(font, title, (width - font.width(title)) / 2, 4, 0xFFFFCC55);
        int y = NOTE_Y;
        g.text(font, note(), 6, y, 0xFFB0B0B0);
        for (int c = 0; c < FUELS.length; c++) g.text(font, shown(c), 6, y += 11, c == tab ? 0xFFFFFFFF : 0xFFC0C0C0);
    }

    /** X2223's values back. */
    static void reset() {
        for (int r = 0; r < ROWS.length; r++) System.arraycopy(FIRST[r], 0, ROWS[r].values, 0, FIRST[r].length);
    }

    /** The lines under the sliders (the check: they fit). */
    List<String> lines() {
        List<String> l = new ArrayList<>();
        l.add(note());
        for (int c = 0; c < FUELS.length; c++) l.add(shown(c));
        return l;
    }

    // one fuel's values on the screen, short: the stream's three, the tongues' three
    private static String shown(int c) {
        double[] v = new double[ROWS.length];
        for (int r = 0; r < ROWS.length; r++) v[r] = ROWS[r].values[FUELS[c]];
        return NAMES[c] + ": струя " + number(v[0], 0.01) + " / " + number(v[1], 0.1) + " / ×" + number(v[2], 0.01) + ", языки " + number(v[3], 0.1) + " / "
                + number(v[4], 0.01) + " / " + number(v[5], 0.01);
    }

    /** Where the last of those lines ends, from the top (the check: within the screen). */
    int linesBottom() {
        return NOTE_Y + 11 * FUELS.length + 9;
    }

    private static String note() {
        return "Сразу в игре. Всё сохраняется в config/" + FILE;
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
            GunFeel.LOGGER.info("[fire-tune] read {}: {}", f, String.join(" | ", Files.readAllLines(f)));
        } catch (Exception e) {
            // a broken file: X2223's values (and said: 11-23 the owner's file was not known to be read or kept)
            GunFeel.LOGGER.error("[fire-tune] not read: {}", file(), e);
        }
    }

    static void save() {
        try {
            List<String> out = new ArrayList<>();
            for (int c = 0; c < FUELS.length; c++) out.add(line(c));
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.write(f, out);
            GunFeel.LOGGER.info("[fire-tune] kept {}: {}", f, String.join(" | ", out));
        } catch (Exception e) {
            // not kept; still in play (said in logs/ntm-gunfeel-debug.log, not swallowed: 11-23)
            GunFeel.LOGGER.error("[fire-tune] not kept: {}", file(), e);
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
