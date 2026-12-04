package acup.gunfeel.fire;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;

import acup.gunfeel.GunFeel;

/**
 * TEMPORARY, with FireTuneScreen (the owner's F10, 11-21), in a real client (-PfireTuneSelfTest): the screen opened in a
 * world and kept 150+ frames; its layout on the owner's likely screens (in the screen, nothing over another, each slider's
 * text within it at its least and most); every slider to its least and its most, the value in play and in the file; the
 * file read back; one set with the mouse (pressed, dragged, let go) and one left with Esc, both in the file; «Сбросить
 * всё» and «Готово» pressed. Shots: fire-tune-shots/ in the game's folder.
 */
public final class FireTuneCheck {
    private static final Deque<Runnable> TODO = new ArrayDeque<>();
    private static FireTuneScreen screen;
    private static boolean started;
    private static int open;
    // the screens' sizes (pixels) and their GUI scales the owner may play at: 2560×1440 up to 4, 1920×1080 up to 3,
    // 1280×720 up to 3
    private static final int[][] SCREENS = {{2560, 1440, 4}, {1920, 1080, 3}, {1280, 720, 3}};

    private FireTuneCheck() {
    }

    public static void frame(BiConsumer<Boolean, String> check, Runnable finish) {
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() == screen && screen != null) open++;
        if (!started) {
            started = true;
            plan(check, finish);
        }
        var next = TODO.poll();
        if (next != null) next.run();
    }

    private static void plan(BiConsumer<Boolean, String> check, Runnable finish) {
        var mc = Minecraft.getInstance();
        TODO.add(() -> {
            try { Files.deleteIfExists(FireTuneScreen.file()); } catch (Exception e) { check.accept(false, "файл настроек не удалён: " + e); }
            FireTuneScreen.reset();
            FireTuneScreen.tab = 0;
            FireTuneScreen.page = 0;
            screen = new FireTuneScreen();
            mc.gui.setScreen(screen);
        });
        idle(10);
        TODO.add(() -> {
            check.accept(mc.gui.screen() == screen, "экран F10 открыт в мире: " + mc.gui.screen());
            check.accept(sliders().size() == FireTuneScreen.ROWS.length, "слайдеров на вкладке " + sliders().size());
            boolean first = true;
            for (var s : sliders()) first &= s.row.values()[s.fuel] == FireTuneScreen.FIRST[List.of(FireTuneScreen.ROWS).indexOf(s.row)][s.fuel];
            check.accept(first, "по умолчанию значения X2223");
            layout(check);
            shot("f10-default");
        });
        idle(3);
        // each slider to its least, then its most: the value in play and in the file
        // each fuel's tab pressed (the first is open), its sliders to their least, then their most
        for (int c = 0; c < FireTuneScreen.FUELS.length; c++) {
            int fuel = c;
            if (c > 0) TODO.add(() -> {
                Button t = button(FireTuneScreen.NAMES[fuel]);
                check.accept(t != null && t.active, "вкладка «" + FireTuneScreen.NAMES[fuel] + "» есть");
                if (t != null) t.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
            });
            TODO.add(() -> {
                boolean all = sliders().size() == FireTuneScreen.ROWS.length;
                for (var s : sliders()) all &= s.fuel == FireTuneScreen.FUELS[fuel];
                check.accept(all, "вкладка «" + FireTuneScreen.NAMES[fuel] + "»: её слайдеров " + sliders().size());
            });
            for (double share : new double[] {0.0, 1.0})
                for (int i = 0; i < FireTuneScreen.ROWS.length; i++) {
                    int k = i;
                    TODO.add(() -> slide(check, k, share));
                }
        }
        idle(3);
        TODO.add(() -> {
            layout(check);
            shot("f10-max");
            // read back: the values put elsewhere, then the file
            double[][] max = values();
            FireTuneScreen.reset();
            FireTuneScreen.load();
            check.accept(same(max, values()), "файл " + FireTuneScreen.file().getFileName() + " записан и прочитан обратно: " + fileText());
        });
        // as the owner sets one (11-23: his file was never seen kept): the mouse pressed on «Ширина у дула», dragged and
        // let go, the file has it; another pressed and the screen left with Esc, the file has that too; opened again
        TODO.add(() -> {
            Button t = button(FireTuneScreen.NAMES[0]);
            if (t != null) t.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
            FireTuneScreen.reset();
            FireTuneScreen.save();
        });
        TODO.add(() -> {
            var s = sliders().get(0);
            double y = s.getY() + 10, from = mouseAt(s, 0.3), to = mouseAt(s, 0.6);
            boolean took = screen.mouseClicked(mouse(from, y), false);
            screen.mouseDragged(mouse(to, y), to - from, 0);
            screen.mouseReleased(mouse(to, y));
            double want = Math.round((s.row.min() + 0.6 * (s.row.max() - s.row.min())) / s.row.step()) * s.row.step(), got = s.row.values()[s.fuel];
            boolean inFile = fileText().lines().anyMatch(l -> l.startsWith(FireTuneScreen.NAMES[0] + ":") && l.contains(" " + s.row.key() + "=" + FireTuneScreen.number(want, s.row.fine())));
            check.accept(took && Math.abs(got - want) < 1e-9 && inFile, "мышью: «" + s.getMessage().getString() + "» нажат на 30 %, протянут до 60 % и отпущен: в игре " + got
                    + " (ждали " + FireTuneScreen.number(want, s.row.fine()) + "), в файле " + inFile);
        });
        TODO.add(() -> {
            var s = sliders().get(2);
            double y = s.getY() + 10, x = mouseAt(s, 0.8);
            screen.mouseClicked(mouse(x, y), false);
            double want = Math.round((s.row.min() + 0.8 * (s.row.max() - s.row.min())) / s.row.step()) * s.row.step();
            boolean before = fileText().contains(" " + s.row.key() + "=" + FireTuneScreen.number(want, s.row.fine()));
            // (not let go: a let-go keeps it too)
            screen.keyPressed(new net.minecraft.client.input.KeyEvent(256, 0, 0));
            boolean inFile = fileText().lines().anyMatch(l -> l.startsWith(FireTuneScreen.NAMES[0] + ":") && l.contains(" " + s.row.key() + "=" + FireTuneScreen.number(want, s.row.fine())));
            check.accept(!before && inFile && mc.gui.screen() == null && Math.abs(s.row.values()[s.fuel] - want) < 1e-9,
                    "Esc: «" + s.getMessage().getString() + "» нажат на 80 % (в файле до Esc " + before + "), Esc закрыл экран (" + mc.gui.screen() + ") и записал файл " + inFile);
            screen = new FireTuneScreen();
            mc.gui.setScreen(screen);
        });
        idle(3);
        TODO.add(() -> {
            var s = sliders().get(2);
            check.accept(s.getMessage().getString().equals(s.row.text(s.row.values()[s.fuel])), "открыт снова: «" + s.getMessage().getString() + "»");
        });
        // each look's switch at the nozzle (11-23 ~20:55): pressed off, the file has it; pressed on again
        for (int i = 0; i < FireTuneScreen.TOGGLES.length; i++) {
            int k = i;
            for (int to : new int[] {0, 1}) TODO.add(() -> {
                var t = FireTuneScreen.TOGGLES[k];
                int fuel = FireTuneScreen.FUELS[FireTuneScreen.tab];
                Button b = switches().get(k);
                b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
                String name = FireTuneScreen.NAMES[FireTuneScreen.tab];
                boolean inFile = fileText().lines().anyMatch(l -> l.startsWith(name + ":") && l.contains(" " + t.key() + "=" + to));
                check.accept(t.values()[fuel] == to && inFile && b.getMessage().getString().equals(FireTuneScreen.switchText(t, fuel)),
                        name + ": переключатель «" + t.name() + "» нажат: " + b.getMessage().getString() + ", в игре " + t.values()[fuel] + ", в файле " + inFile);
            });
        }
        idle(100);
        TODO.add(() -> {
            Button reset = button("Сбросить");
            check.accept(reset != null, "кнопка «Сбросить всё» есть");
            if (reset != null) reset.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
        });
        idle(3);
        TODO.add(() -> {
            check.accept(same(values(), FireTuneScreen.FIRST), "«Сбросить всё»: значения X2223");
            double[][] now = values();
            FireTuneScreen.load();
            check.accept(same(now, values()), "«Сбросить всё»: файл с X2223: " + fileText());
            check.accept(sliders().size() == FireTuneScreen.ROWS.length, "после сброса слайдеров " + sliders().size());
            shot("f10-reset");
            Button done = button("Готово");
            check.accept(done != null, "кнопка «Готово» есть");
            if (done != null) done.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
        });
        idle(3);
        TODO.add(() -> {
            check.accept(mc.gui.screen() == null, "«Готово» закрыл экран: " + mc.gui.screen());
            check.accept(Files.exists(FireTuneScreen.file()), "файл на месте после закрытия");
            check.accept(open >= 100, "экран был открыт кадров: " + open);
            finish.run();
        });
    }

    // a slider's place under the mouse for this share of it (AbstractSliderButton: its handle's 8 pixels off)
    private static double mouseAt(AbstractWidget s, double share) {
        return s.getX() + 4 + share * (s.getWidth() - 8);
    }

    private static net.minecraft.client.input.MouseButtonEvent mouse(double x, double y) {
        return new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(0, 0));
    }

    /**
     * The stand's (ParticleStand, -PfireLooks=new+auto+width=max): one setting at its least or most (or a number) for
     * every fuel, the rest X2223's; "" all X2223's.
     */
    public static void standTune(String spec) {
        FireTuneScreen.reset();
        acup.gunfeel.ArmorInstances.on = true;
        FireLod.standOld = FireLod.STAND_OLD;
        if (spec == null || spec.isEmpty()) return;
        // several at once: key=value:key=value (the owner's own, 11-23)
        for (String one : spec.split(":")) {
            String[] p = one.split("=");
            // NTM's suits drawn by the GPU (1) or NTM's way (0): not the fire's, the stand's way to set them side by side
            // the eye that far back (ParticleStand's own), X2249's LOD (1)
            if (p[0].equals("eye")) continue;
            if (p[0].equals("lodOld")) {
                FireLod.standOld = Double.parseDouble(p[1]) >= 0.5;
                continue;
            }
            if (p[0].equals("armor")) {
                acup.gunfeel.ArmorInstances.on = Double.parseDouble(p[1]) >= 0.5;
                continue;
            }
            var toggle = java.util.Arrays.stream(FireTuneScreen.ALL_TOGGLES).filter(t -> t.key().equals(p[0])).findFirst();
            if (toggle.isPresent()) {
                // a look at the nozzle on or off (1, 0)
                for (int f : FireTuneScreen.FUELS) toggle.get().values()[f] = Double.parseDouble(p[1]) >= 0.5 ? 1 : 0;
                continue;
            }
            var row = java.util.Arrays.stream(FireTuneScreen.ALL_ROWS).filter(r -> r.key().equals(p[0])).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("no F10 setting " + one));
            double v = p[1].equals("min") ? row.min() : p[1].equals("max") ? row.max() : Double.parseDouble(p[1]);
            for (int f : FireTuneScreen.FUELS) row.values()[f] = v;
        }
        GunFeel.LOGGER.info("[fire-tune] stand {}", spec);
    }

    private static void idle(int frames) {
        for (int i = 0; i < frames; i++) TODO.add(() -> {});
    }

    private static List<FireTuneScreen.Slider> sliders() {
        List<FireTuneScreen.Slider> l = new ArrayList<>();
        for (var c : screen.children()) if (c instanceof FireTuneScreen.Slider s) l.add(s);
        return l;
    }

    // the looks' switches on the open tab, in TOGGLES' order
    private static List<Button> switches() {
        List<Button> l = new ArrayList<>();
        for (var c : screen.children())
            if (c instanceof Button b && (b.getMessage().getString().endsWith(": вкл") || b.getMessage().getString().endsWith(": выкл"))) l.add(b);
        return l;
    }

    private static Button button(String starts) {
        for (var c : screen.children())
            if (c instanceof Button b && (b.getMessage().getString().startsWith(starts) || b.getMessage().getString().equals("▶ " + starts))) return b;
        return null;
    }

    private static void slide(BiConsumer<Boolean, String> check, int i, double share) {
        var s = sliders().get(i);
        s.standSet(share);
        double want = share == 0 ? s.row.min() : s.row.max(), got = s.row.values()[s.fuel];
        String text = fileText();
        String name = FireTuneScreen.NAMES[List.of(boxed()).indexOf(s.fuel)];
        boolean inFile = text.contains(name + ":") && text.lines().filter(l -> l.startsWith(name + ":")).anyMatch(l -> l.contains(" " + s.row.key() + "=" + FireTuneScreen.number(want, s.row.fine())));
        check.accept(Math.abs(got - want) < 1e-9 && inFile, name + " «" + s.getMessage().getString() + "» на " + (share == 0 ? "минимуме" : "максимуме") + ": в игре " + got + ", в файле " + inFile);
    }

    private static Integer[] boxed() {
        Integer[] b = new Integer[FireTuneScreen.FUELS.length];
        for (int i = 0; i < b.length; i++) b[i] = FireTuneScreen.FUELS[i];
        return b;
    }

    private static double[][] values() {
        double[][] v = new double[FireTuneScreen.ROWS.length][];
        for (int r = 0; r < v.length; r++) v[r] = FireTuneScreen.ROWS[r].values().clone();
        return v;
    }

    private static boolean same(double[][] a, double[][] b) {
        for (int r = 0; r < a.length; r++) for (int f : FireTuneScreen.FUELS) if (Math.abs(a[r][f] - b[r][f]) > 1e-6) return false;
        return true;
    }

    private static String fileText() {
        try { return Files.readString(FireTuneScreen.file()); } catch (Exception e) { return "нет файла: " + e; }
    }

    // on each likely screen: widgets within it, none over another, each slider's text within it at its least and most;
    // the lines under them within the screen
    private static void layout(BiConsumer<Boolean, String> check) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        int w0 = screen.width, h0 = screen.height;
        String wrong = "";
        // and the window it runs in, at its own scale
        var win = mc.getWindow();
        int scale = Math.max(1, Math.round((float) win.getWidth() / w0));
        List<int[]> screens = new ArrayList<>(List.of(SCREENS));
        screens.add(new int[] {win.getWidth(), win.getHeight(), -scale});
        for (int[] s : screens)
            for (int k = s[2] < 0 ? -s[2] : 1; k <= Math.abs(s[2]); k++) {
                int gw = (s[0] + k - 1) / k, gh = (s[1] + k - 1) / k;
                screen.init(gw, gh);
                String at = " " + s[0] + "×" + s[1] + " масштаб " + k + ":";
                List<AbstractWidget> ws = new ArrayList<>();
                for (var c : screen.children()) if (c instanceof AbstractWidget a) ws.add(a);
                for (var a : ws) {
                    if (a.getX() < 0 || a.getY() < 0 || a.getX() + a.getWidth() > gw || a.getY() + a.getHeight() > gh) wrong += at + " вне экрана «" + a.getMessage().getString() + "»";
                    for (var b : ws) if (a != b && a.getX() < b.getX() + b.getWidth() && b.getX() < a.getX() + a.getWidth() && a.getY() < b.getY() + b.getHeight() && b.getY() < a.getY() + a.getHeight())
                        wrong += at + " «" + a.getMessage().getString() + "» на «" + b.getMessage().getString() + "»";
                    if (a instanceof FireTuneScreen.Slider sl) for (double v : new double[] {sl.row.min(), sl.row.max()}) {
                        int tw = font.width(sl.row.text(v));
                        if (tw > a.getWidth() - 8) wrong += at + " текст «" + sl.row.text(v) + "» " + tw + " шире слайдера " + a.getWidth();
                    }
                }
                for (String l : screen.lines()) if (font.width(l) + 6 > gw) wrong += at + " строка шире экрана: " + font.width(l);
                if (screen.linesBottom() > gh) wrong += at + " строки ниже экрана: " + screen.linesBottom() + " > " + gh;
            }
        screen.init(w0, h0);
        check.accept(wrong.isEmpty(), "раскладка F10 цела на 2560×1440 (масштаб 1–4), 1920×1080 (1–3), 1280×720 (1–3) и в окне " + win.getWidth() + "×" + win.getHeight()
                + " (масштаб " + scale + ", " + w0 + "×" + h0 + ")" + wrong);
    }

    private static void shot(String name) {
        Path file = Path.of("fire-tune-shots", name + ".png");
        net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Files.createDirectories(file.getParent());
                image.writeToFile(file);
            } catch (Exception e) {
                acup.gunfeel.GunFeel.LOGGER.error("[fire-tune] {}", file, e);
            }
        });
    }
}
