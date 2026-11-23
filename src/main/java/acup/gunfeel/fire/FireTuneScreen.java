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
 * топлива отдельно»: F10 opens sliders for the stream's shape by fuel, at once in play, kept in the game's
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

    // (the tongues' three, X2227's, are gone: on the stand 11-23 at their least and most neither the drops nor the frames
    // changed past a frame's own chance; they stay X2223's)
    static final Row[] ROWS = {
            new Row("width", "Ширина у дула: %s бл", FireStreamDrops.TUNE_WIDTH, 0, 1.5, 0.05,
                    "Струя: ширина у самого дула. Струя такой ширины с дула и дальше (раскрытие прибавляется к ней): 0 — тонкая нить, как в X2223."),
            new Row("open_from", "Раскрывается с %s бл", FireStreamDrops.TUNE_OPEN_FROM, 0, 10, 0.1,
                    "Струя: где начинает раскрываться. До этого расстояния от дула она почти не шире, чем у дула; дальше расширяется. Ширина на другом расстоянии к этому не привязана."),
            new Row("open", "Раскрытие: ×%s", FireStreamDrops.TUNE_OPEN, 0, 5, 0.05,
                    "Струя: насколько широко раскрывается после начала. 1 — как в X2223, 0 — не раскрывается совсем, 2 — вдвое шире на том же расстоянии."),
            // the looks at the nozzle (11-23 ~20:55, FireMuzzleLook), each with its switch (TOGGLES, the same order) to its left
            new Row("shell_r", "Оболочка у дула: %s бл", FireMuzzleLook.SHELL_R, 0.1, 0.8, 0.05,
                    "У дула: огненная оболочка вокруг струи — бело-жёлтый стержень внутри, рваный оранжево-красный огонь вокруг. Число — на сколько огонь отходит от струи."),
            new Row("flicker", "Мерцание: %s", FireMuzzleLook.FLICKER, 0, 1, 0.05,
                    "У дула: цвет от белого в середине через оранжевый к тёмно-красному по краям, яркость мерцает каждый тик. Число — насколько сильно мерцает (0 — ровно)."),
            new Row("chaos", "Хаос у дула: %s", FireMuzzleLook.CHAOS, 0, 1, 0.05,
                    "У дула: рваные края — кубики разного размера, края выпячиваются, от оболочки отрываются куски. Число — сколько этого."),
    };
    /** The stream's own (the first three rows): full width; the looks' rows after them, each with its switch. */
    static final int STREAM_ROWS = 3;

    /** A look's switch by fuel (1 on, 0 off): its key in the file, its slider's row. */
    record Toggle(String key, String name, double[] values) {
        boolean on(int fuel) {
            return values[fuel] >= 0.5;
        }
    }

    static final Toggle[] TOGGLES = {
            new Toggle("shell", "оболочка", FireMuzzleLook.SHELL),
            new Toggle("colour", "цвет", FireMuzzleLook.COLOUR),
            new Toggle("ragged", "края", FireMuzzleLook.RAGGED),
    };
    static final double[][] FIRST_ON = new double[TOGGLES.length][];
    static {
        for (int t = 0; t < TOGGLES.length; t++) FIRST_ON[t] = TOGGLES[t].values.clone();
    }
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
    private static final int TABS_Y = 16, SLIDERS_Y = 40, PITCH = 22, BUTTONS_Y = SLIDERS_Y + 6 * PITCH + 4, NOTE_Y = BUTTONS_Y + 26, SWITCH = 44;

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
        for (int r = 0; r < ROWS.length; r++) {
            int y = SLIDERS_Y + r * PITCH;
            if (r < STREAM_ROWS) {
                addRenderableWidget(new Slider(ROWS[r], FUELS[tab], x, y, w, 20));
                continue;
            }
            Toggle t = TOGGLES[r - STREAM_ROWS];
            int fuel = FUELS[tab];
            addRenderableWidget(Button.builder(Component.literal(switchText(t, fuel)), b -> {
                t.values[fuel] = t.on(fuel) ? 0 : 1;
                b.setMessage(Component.literal(switchText(t, fuel)));
                save();
            }).tooltip(Tooltip.create(Component.literal("Включить или выключить: " + t.name + " у дула."))).bounds(x, y, SWITCH, 20).build());
            addRenderableWidget(new Slider(ROWS[r], fuel, x + SWITCH + 4, y, w - SWITCH - 4, 20));
        }
        int bw = Math.min(150, (width - 20) / 2);
        addRenderableWidget(Button.builder(Component.literal("Сбросить всё"), b -> {
            reset();
            save();
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.literal("Все топлива — как в X2223, виды у дула включены."))).bounds(width / 2 - bw - 4, BUTTONS_Y, bw, 20).build());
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
        for (String l : shown(tab)) g.text(font, l, 6, y += 11, 0xFFFFFFFF);
    }

    /** X2223's values back (the looks at the nozzle as they come: on). */
    static void reset() {
        for (int r = 0; r < ROWS.length; r++) System.arraycopy(FIRST[r], 0, ROWS[r].values, 0, FIRST[r].length);
        for (int t = 0; t < TOGGLES.length; t++) System.arraycopy(FIRST_ON[t], 0, TOGGLES[t].values, 0, FIRST_ON[t].length);
    }

    static String switchText(Toggle t, int fuel) {
        return t.on(fuel) ? "вкл" : "выкл";
    }

    /** The lines under the sliders (the check: they fit). */
    List<String> lines() {
        List<String> l = new ArrayList<>();
        l.add(note());
        for (int c = 0; c < FUELS.length; c++) l.addAll(shown(c));
        return l;
    }

    // the open fuel's values on the screen, short: the stream's three, the looks at the nozzle (all four fuels' lines
    // went below a small screen with the looks' rows: their tabs show them)
    private static List<String> shown(int c) {
        int f = FUELS[c];
        double[] v = new double[ROWS.length];
        for (int r = 0; r < ROWS.length; r++) v[r] = ROWS[r].values[f];
        String looks = "у дула: оболочка " + (TOGGLES[0].on(f) ? number(v[3], 0.01) + " бл" : "выкл") + ", мерцание " + (TOGGLES[1].on(f) ? number(v[4], 0.01) : "выкл")
                + ", хаос " + (TOGGLES[2].on(f) ? number(v[5], 0.01) : "выкл");
        return List.of(NAMES[c] + ": ширина " + number(v[0], 0.01) + " бл, раскрывается с " + number(v[1], 0.1) + " бл, раскрытие ×" + number(v[2], 0.01), looks);
    }

    /** Where the last of those lines ends, from the top (the check: within the screen). */
    int linesBottom() {
        return NOTE_Y + 11 * 2 + 9;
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
        for (Toggle t : TOGGLES) b.append(' ').append(t.key).append('=').append(t.on(FUELS[c]) ? 1 : 0);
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
                    double v;
                    try {
                        v = Double.parseDouble(p[1]);
                    } catch (NumberFormatException e) {
                        GunFeel.LOGGER.error("[fire-tune] not a number, left as it was: {}", kv);
                        continue;
                    }
                    if (!Double.isFinite(v)) continue;
                    for (Row r : ROWS)
                        if (r.key.equals(p[0])) r.values[FUELS[c]] = Math.clamp(v, r.min, r.max);
                    for (Toggle t : TOGGLES)
                        if (t.key.equals(p[0])) t.values[FUELS[c]] = v >= 0.5 ? 1 : 0;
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
