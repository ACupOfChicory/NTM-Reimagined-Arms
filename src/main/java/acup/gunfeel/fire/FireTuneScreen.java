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

    /**
     * A setting: its key in the file, its label (%s: the value), its values by fuel, range, step (the wheel's and a drag's;
     * with Shift a tenth of it), hint, and its label at its most when that means something else ("вся струя").
     */
    record Row(String key, String label, double[] values, double min, double max, double step, String hint, String top) {
        Row(String key, String label, double[] values, double min, double max, double step, String hint) {
            this(key, label, values, min, max, step, hint, null);
        }

        /** The fine step (Shift): a tenth, but a whole count's one. */
        double fine() {
            return step >= 1 ? step : step / 10;
        }

        String text(double v) {
            return top != null && v >= max - 1e-9 ? top : label.formatted(number(v, fine()));
        }
    }

    // (the tongues' three, X2227's, are gone: on the stand 11-23 at their least and most neither the drops nor the frames
    // changed past a frame's own chance; they stay X2223's)
    // (12-03, the owner: «чтобы больше точности в настройки было»: steps a fifth of X2235's, a tenth more with Shift)
    static final Row[] ROWS = {
            new Row("width", "Ширина у дула: %s бл", FireStreamDrops.TUNE_WIDTH, 0, 1.5, 0.01,
                    "Струя: ширина у самого дула. Струя такой ширины с дула и дальше (раскрытие прибавляется к ней): 0 — тонкая нить, как в X2223."),
            new Row("open_from", "Раскрывается с %s бл", FireStreamDrops.TUNE_OPEN_FROM, 0, 10, 0.05,
                    "Струя: где начинает раскрываться. До этого расстояния от дула она почти не шире, чем у дула; дальше расширяется. Ширина на другом расстоянии к этому не привязана."),
            new Row("open", "Раскрытие: ×%s", FireStreamDrops.TUNE_OPEN, 0, 5, 0.01,
                    "Струя: насколько широко раскрывается после начала. 1 — как в X2223, 0 — не раскрывается совсем, 2 — вдвое шире на том же расстоянии."),
            // the looks (11-23 ~20:55, FireMuzzleLook; the shell along the stream 12-03), their switches (TOGGLES) above them
            new Row("shell_r", "Толщина: %s бл", FireMuzzleLook.SHELL_R, 0.1, 1.5, 0.01,
                    "Оболочка: огненная оболочка вокруг струи — бело-жёлтый стержень внутри, рваный оранжево-красный огонь вокруг. Число — на сколько огонь отходит от струи в блоке от дула."),
            new Row("shell_len", "Длина: %s бл", FireMuzzleLook.SHELL_LEN, 0.5, FireMuzzleLook.LEN_ALL, 0.1,
                    "Оболочка: на сколько блоков от дула она тянется. До упора вправо — вся струя.", "Длина: вся струя"),
            new Row("shell_grow", "Рост: +%s бл/бл", FireMuzzleLook.SHELL_GROW, 0, 0.5, 0.01,
                    "Оболочка: насколько толще становится с каждым блоком от дула (после первого). 0 — одной толщины по всей длине."),
            new Row("shell_fade", "Затухание: %s", FireMuzzleLook.SHELL_FADE, 0, 1, 0.01,
                    "Оболочка: какая доля её длины к концу (и жизни каждой капли) гаснет плавно. 0 — обрывается резко, 1 — гаснет от самого дула."),
            new Row("shell_cubes", "Плотность: %s", FireMuzzleLook.SHELL_CUBES, 0, 40, 1,
                    "Оболочка: кубиков вокруг каждой капли струи. Больше — гуще огонь, но тяжелее для FPS."),
            new Row("chaos", "Хаос: %s", FireMuzzleLook.CHAOS, 0, 1, 0.01,
                    "Края: кубики разного размера (по два и три в стороне), оболочка выпячивается. Число — сколько этого."),
            new Row("tear", "Отрыв: %s /с", FireMuzzleLook.TEAR, 0, 6, 0.05,
                    "Края: сколько раз в секунду от каждого кубика оболочки отрывается кусок и улетает в сторону. 0 — не отрываются."),
            new Row("flicker", "Мерцание: %s", FireMuzzleLook.FLICKER, 0, 1, 0.01,
                    "Цвет: яркость мерцает каждый тик. Число — насколько сильно (0 — ровно)."),
            new Row("core", "Стержень: %s", FireMuzzleLook.CORE, 0, 0.95, 0.01,
                    "Цвет: цвет середины струи у дула и внутри оболочки. 0 — белый, 0.3 — оранжевый, 0.7 — тёмно-красный."),
            new Row("edge", "Край: %s", FireMuzzleLook.EDGE, 0, 0.95, 0.01,
                    "Цвет: цвет наружного края оболочки. 0 — белый, 0.3 — оранжевый, 0.7 — тёмно-красный."),
    };
    /** The stream's own (the first three rows); the looks' rows after them. */
    static final int STREAM_ROWS = 3;

    /** A look's switch by fuel (1 on, 0 off): its key in the file, its slider's row. */
    record Toggle(String key, String name, double[] values) {
        boolean on(int fuel) {
            return values[fuel] >= 0.5;
        }
    }

    static final Toggle[] TOGGLES = {
            new Toggle("shell", "Оболочка", FireMuzzleLook.SHELL),
            new Toggle("colour", "Цвет", FireMuzzleLook.COLOUR),
            new Toggle("ragged", "Края", FireMuzzleLook.RAGGED),
    };
    // the second page (12-03, the owner: «пусть добавит разных партиклов амбиентных»): what flies off the stream (FireAmbient)
    static final Row[] PARTICLE_ROWS = {
            new Row("sparks_n", "Искры: ×%s", FireAmbient.SPARKS_N, 0, 5, 0.01,
                    "Искры: одиночные бело-жёлтые кубики, быстро вылетают из струи вверх и в стороны и гаснут за доли секунды. Число — сколько (1 — обычно)."),
            new Row("embers_n", "Угольки: ×%s", FireAmbient.EMBERS_N, 0, 5, 0.01,
                    "Угольки: оранжевые кубики медленно поднимаются над струёй и темнеют секунду-две. Число — сколько."),
            new Row("smoke_n", "Дым: ×%s", FireAmbient.SMOKE_N, 0, 5, 0.01,
                    "Дым: дым игры поднимается над струёй (у дизеля и напалма густой). Число — сколько."),
            new Row("drips_n", "Капли: ×%s", FireAmbient.DRIPS_N, 0, 5, 0.01,
                    "Капли: горящие капли топлива падают из струи и горят там, где упали. Число — сколько."),
    };
    static final Toggle[] PARTICLE_TOGGLES = {
            new Toggle("sparks", "Искры", FireAmbient.SPARKS),
            new Toggle("embers", "Угольки", FireAmbient.EMBERS),
            new Toggle("smoke", "Дым", FireAmbient.SMOKE),
            new Toggle("drips", "Капли", FireAmbient.DRIPS),
    };

    /** Both pages' settings and switches (the file, «Сбросить»). */
    static final Row[] ALL_ROWS = java.util.stream.Stream.concat(java.util.Arrays.stream(ROWS), java.util.Arrays.stream(PARTICLE_ROWS)).toArray(Row[]::new);
    static final Toggle[] ALL_TOGGLES = java.util.stream.Stream.concat(java.util.Arrays.stream(TOGGLES), java.util.Arrays.stream(PARTICLE_TOGGLES)).toArray(Toggle[]::new);

    static final double[][] FIRST_ON = new double[ALL_TOGGLES.length][];
    static {
        for (int t = 0; t < ALL_TOGGLES.length; t++) FIRST_ON[t] = ALL_TOGGLES[t].values.clone();
    }
    // X2223's, for «Сбросить» (FIRST: the first page's, in ROWS' order; FIRST_ALL: every row's, in ALL_ROWS')
    static final double[][] FIRST_ALL = new double[ALL_ROWS.length][];
    static {
        for (int r = 0; r < ALL_ROWS.length; r++) FIRST_ALL[r] = ALL_ROWS[r].values.clone();
    }
    static final double[][] FIRST = java.util.Arrays.copyOf(FIRST_ALL, ROWS.length);

    FireTuneScreen() {
        super(Component.literal("Струя огнемёта: настройка по топливам"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // the page shown: 0 the stream and its shell, 1 what flies off it; kept between opens
    static int page;
    // the fuel whose sliders are shown (a tab each: four columns went past a small window's width), kept between opens
    static int tab;
    // where things are, from the top (fits 240: the smallest GUI height): the tabs, the looks' switches, the sliders in
    // two columns, the buttons, the note
    private static final int TABS_Y = 15, SWITCHES_Y = 37, SLIDERS_Y = 59, PITCH = 21, BUTTONS_Y = SLIDERS_Y + 7 * PITCH + 2, NOTE_Y = BUTTONS_Y + 22;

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
        int all = Math.min(440, width - 12), x = (width - all) / 2, w = (all - 6) / 2, fuel = FUELS[tab];
        Toggle[] toggles = page == 0 ? TOGGLES : PARTICLE_TOGGLES;
        Row[] rows = page == 0 ? ROWS : PARTICLE_ROWS;
        int sw = (all - 4 * (toggles.length - 1)) / toggles.length;
        for (int i = 0; i < toggles.length; i++) {
            Toggle t = toggles[i];
            addRenderableWidget(Button.builder(Component.literal(switchText(t, fuel)), b -> {
                t.values[fuel] = t.on(fuel) ? 0 : 1;
                b.setMessage(Component.literal(switchText(t, fuel)));
                save();
            }).tooltip(Tooltip.create(Component.literal("Включить или выключить: " + t.name.toLowerCase(Locale.ROOT) + "."))).bounds(x + i * (sw + 4), SWITCHES_Y, sw, 20).build());
        }
        // the left column: the stream's three and the shell's first four (the first half); the right: the rest
        int half = (rows.length + 1) / 2;
        for (int r = 0; r < rows.length; r++) {
            int col = r < half ? 0 : 1, row = col == 0 ? r : r - half;
            addRenderableWidget(new Slider(rows[r], fuel, x + col * (w + 6), SLIDERS_Y + row * PITCH, w, 20));
        }
        int bw = Math.min(120, (width - 24) / 3);
        addRenderableWidget(Button.builder(Component.literal("Сбросить всё"), b -> {
            reset();
            save();
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.literal("Все топлива — как в X2223, оболочка по всей струе, всё включено."))).bounds(width / 2 - bw * 3 / 2 - 4, BUTTONS_Y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(page == 0 ? "Частицы ▸" : "◂ Струя"), b -> {
            page = 1 - page;
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.literal(page == 0 ? "Искры, угольки, дым и капли вокруг струи." : "Струя и её оболочка."))).bounds(width / 2 - bw / 2, BUTTONS_Y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Готово"), b -> onClose()).bounds(width / 2 + bw / 2 + 4, BUTTONS_Y, bw, 20).build());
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
        g.text(font, note(), (width - font.width(note())) / 2, NOTE_Y, 0xFFB0B0B0);
    }

    /** X2223's values back (the looks at the nozzle as they come: on). */
    static void reset() {
        for (int r = 0; r < ALL_ROWS.length; r++) System.arraycopy(FIRST_ALL[r], 0, ALL_ROWS[r].values, 0, FIRST_ALL[r].length);
        for (int t = 0; t < ALL_TOGGLES.length; t++) System.arraycopy(FIRST_ON[t], 0, ALL_TOGGLES[t].values, 0, FIRST_ON[t].length);
    }

    static String switchText(Toggle t, int fuel) {
        return t.name + ": " + (t.on(fuel) ? "вкл" : "выкл");
    }

    /** The lines under the sliders (the check: they fit; each slider shows its value, the values' lines are gone). */
    List<String> lines() {
        return List.of(note());
    }

    /** Where the last of those lines ends, from the top (the check: within the screen). */
    int linesBottom() {
        return NOTE_Y + 9;
    }

    private static String note() {
        return "Сразу в игре, в config/" + FILE + ". Shift — точнее, колесо — на шаг";
    }

    @Override
    public void onClose() {
        save();
        Minecraft.getInstance().gui.setScreen(null);
    }

    // one fuel's values as a line
    private static String line(int c) {
        StringBuilder b = new StringBuilder(NAMES[c]).append(':');
        for (Row r : ALL_ROWS) b.append(' ').append(r.key).append('=').append(number(r.values[FUELS[c]], r.fine()));
        for (Toggle t : ALL_TOGGLES) b.append(' ').append(t.key).append('=').append(t.on(FUELS[c]) ? 1 : 0);
        return b.toString();
    }

    /** A value with as many digits as its step has (the check's too). */
    static String number(double v, double step) {
        int digits = step >= 1 ? 0 : step >= 0.1 ? 1 : step >= 0.01 ? 2 : step >= 0.001 ? 3 : 4;
        return String.format(Locale.ROOT, "%." + digits + "f", v);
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
                    for (Row r : ALL_ROWS)
                        if (r.key.equals(p[0])) r.values[FUELS[c]] = Math.clamp(v, r.min, r.max);
                    for (Toggle t : ALL_TOGGLES)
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

        // the value under the handle, to the step (with Shift its tenth)
        private double target() {
            double v = row.min + value * (row.max - row.min), st = Minecraft.getInstance().hasShiftDown() ? row.fine() : row.step;
            return Math.clamp(Math.round(v / st) * st, row.min, row.max);
        }

        // the wheel over it: a step up or down (with Shift its tenth), kept at once
        @Override
        public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            if (sy == 0) return false;
            double st = Minecraft.getInstance().hasShiftDown() ? row.fine() : row.step;
            double v = Math.clamp(Math.round((row.values[fuel] + Math.signum(sy) * st) / row.fine()) * row.fine(), row.min, row.max);
            row.values[fuel] = v;
            value = (v - row.min) / (row.max - row.min);
            setMessage(Component.literal(row.text(v)));
            save();
            return true;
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
