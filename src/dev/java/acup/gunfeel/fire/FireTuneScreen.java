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

import acup.gunfeel.GunFeel;
import static acup.gunfeel.fire.FireTuneFile.*;

import acup.gunfeel.fire.FireTune.Row;
import acup.gunfeel.fire.FireTune.Toggle;

/**
 * The owner's sliders for the stream by fuel (F10), in the dev runs only (src/dev): at once in play, kept in
 * config/ntmgunfeel-fire-tune.txt (FireTuneFile, which the release reads) and shown as a line to be made constants.
 * (11-21, the owner: «сделай мне просто, чтобы я сам мог в игре настроить как лучше, для каждого топлива отдельно».)
 */
final class FireTuneScreen extends Screen {
    // the kind whose LOD is shown, kept between opens
    static int lodTab;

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
        boolean lod = page == 2;
        String[] names = lod ? FireLod.NAMES : NAMES;
        int on = lod ? lodTab : tab;
        int cols = names.length, gap = 4, tw = Math.min(80, (width - 8 - gap * (cols - 1)) / cols), left = (width - tw * cols - gap * (cols - 1)) / 2;
        for (int c = 0; c < cols; c++) {
            int k = c;
            Button b = Button.builder(Component.literal(c == on ? "▶ " + names[c] : names[c]), p -> {
                if (lod) lodTab = k;
                else tab = k;
                rebuildWidgets();
            }).bounds(left + c * (tw + gap), TABS_Y, tw, 20).build();
            b.active = c != on;
            addRenderableWidget(b);
        }
        // (on the LOD page the index is the fire's kind, else the fuel)
        int all = Math.min(440, width - 12), x = (width - all) / 2, w = (all - 6) / 2, fuel = lod ? lodTab : FUELS[tab];
        Toggle[] toggles = page == 0 ? TOGGLES : page == 1 ? PARTICLE_TOGGLES : LOD_TOGGLES;
        Row[] rows = page == 0 ? ROWS : page == 1 ? PARTICLE_ROWS : LOD_ROWS;
        int sw = (all - 4 * (toggles.length - 1)) / toggles.length;
        for (int i = 0; i < toggles.length; i++) {
            Toggle t = toggles[i];
            addRenderableWidget(Button.builder(Component.literal(switchText(t, fuel)), b -> {
                t.values()[fuel] = t.on(fuel) ? 0 : 1;
                b.setMessage(Component.literal(switchText(t, fuel)));
                save();
            }).tooltip(Tooltip.create(Component.literal("Включить или выключить: " + t.name().toLowerCase(Locale.ROOT) + "."))).bounds(x + i * (sw + 4), SWITCHES_Y, sw, 20).build());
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
        }).tooltip(Tooltip.create(Component.literal("Все топлива — как в X2223, оболочка по всей струе, всё включено; LOD — как в моде."))).bounds(width / 2 - bw * 3 / 2 - 4, BUTTONS_Y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(page == 0 ? "Частицы ▸" : page == 1 ? "LOD ▸" : "◂ Струя"), b -> {
            page = (page + 1) % 3;
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.literal(page == 0 ? "Искры, угольки, дым и капли вокруг струи."
                : page == 1 ? "LOD: огонь вдали крупнее и реже, по видам огня." : "Струя и её оболочка."))).bounds(width / 2 - bw / 2, BUTTONS_Y, bw, 20).build());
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
        for (int r = 0; r < ALL_ROWS.length; r++) System.arraycopy(FIRST_ALL[r], 0, ALL_ROWS[r].values(), 0, FIRST_ALL[r].length);
        for (int t = 0; t < ALL_TOGGLES.length; t++) System.arraycopy(FIRST_ON[t], 0, ALL_TOGGLES[t].values(), 0, FIRST_ON[t].length);
        for (int r = 0; r < LOD_ROWS.length; r++) System.arraycopy(FIRST_LOD[r], 0, LOD_ROWS[r].values(), 0, FIRST_LOD[r].length);
        System.arraycopy(FIRST_LOD[LOD_ROWS.length], 0, FireLod.ON, 0, FireLod.ON.length);
    }

    static String switchText(Toggle t, int fuel) {
        return t.name() + ": " + (t.on(fuel) ? "вкл" : "выкл");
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

    /** A value with as many digits as its step has (the check's too). */
    static String number(double v, double step) {
        return FireTune.number(v, step);
    }

    static void save() {
        try {
            List<String> out = new ArrayList<>();
            for (int c = 0; c < FUELS.length; c++) out.add(FireTune.line(FUEL_LINES, c, false));
            for (int k = 0; k < FireLod.NAMES.length; k++) out.add(FireTune.line(LOD_LINES, k, true));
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
            super(x, y, w, h, Component.literal(row.text(row.values()[fuel])), (row.values()[fuel] - row.min()) / (row.max() - row.min()));
            this.row = row;
            this.fuel = fuel;
            setTooltip(Tooltip.create(Component.literal(row.hint())));
        }

        // the value under the handle, to the step (with Shift its tenth)
        private double target() {
            double v = row.min() + value * (row.max() - row.min()), st = Minecraft.getInstance().hasShiftDown() ? row.fine() : row.step();
            return Math.clamp(Math.round(v / st) * st, row.min(), row.max());
        }

        // the wheel over it: a step up or down (with Shift its tenth), kept at once
        @Override
        public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            if (sy == 0) return false;
            double st = Minecraft.getInstance().hasShiftDown() ? row.fine() : row.step();
            double v = Math.clamp(Math.round((row.values()[fuel] + Math.signum(sy) * st) / row.fine()) * row.fine(), row.min(), row.max());
            row.values()[fuel] = v;
            value = (v - row.min()) / (row.max() - row.min());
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
            row.values()[fuel] = target();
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
