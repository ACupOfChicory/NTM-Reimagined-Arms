package acup.gunfeel.fire;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;

/**
 * TEMPORARY, with FireTuneScreen (the owner's F10, 11-21), in a real client (-PfireTuneSelfTest): the screen opened in a
 * world and kept 150+ frames; its layout on the owner's likely screens (in the screen, nothing over another, each slider's
 * text within it at its least and most); every slider to its least and its most, the value in play and in the file; the
 * file read back; «Сбросить всё» and «Готово» pressed. Shots: fire-tune-shots/ in the game's folder.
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

    private static void idle(int frames) {
        for (int i = 0; i < frames; i++) TODO.add(() -> {});
    }

    private static List<FireTuneScreen.Slider> sliders() {
        List<FireTuneScreen.Slider> l = new ArrayList<>();
        for (var c : screen.children()) if (c instanceof FireTuneScreen.Slider s) l.add(s);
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
        boolean inFile = text.contains(name + ":") && text.lines().filter(l -> l.startsWith(name + ":")).anyMatch(l -> l.contains(" " + s.row.key() + "=" + format(want, s.row.step())));
        check.accept(Math.abs(got - want) < 1e-9 && inFile, name + " «" + s.getMessage().getString() + "» на " + (share == 0 ? "минимуме" : "максимуме") + ": в игре " + got + ", в файле " + inFile);
    }

    private static Integer[] boxed() {
        Integer[] b = new Integer[FireTuneScreen.FUELS.length];
        for (int i = 0; i < b.length; i++) b[i] = FireTuneScreen.FUELS[i];
        return b;
    }

    private static String format(double v, double step) {
        return String.format(Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", v);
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
