package acup.gunfeel;

import java.util.*;
import java.util.function.ToIntFunction;

public final class ArmEditorPanel {
    public static final int MIN_W = 248, H = 14, GAP = 2, LABEL = 84, ROW = 10, BUS = 4, SET_H = 12, SET_STEP = 13, SMALL = 16;
    public static final int[] COLOR = {0xFF555566, 0xFFB07CFF, 0xFF4FC3F7, 0xFFFFB74D, 0xFFE57373, 0xFF81C784, 0xFF9E9E9E};
    private final ArmEditor model;
    private final ToIntFunction<String> width;
    // the panel: a third of the screen, never narrower than MIN_W, where every label is whole; the rest shows the gun
    int panelW = MIN_W;
    // the widest a row of this layout wanted, its labels whole: for the stand
    int need;
    int timelineY, timelineH, textY;
    String actionsShown = "";
    public ArmEditorPanel(ArmEditor model, ToIntFunction<String> width) { this.model = model; this.width = width; }
    public interface Animation {
        int duration();
        Bus bus(String name);
    }
    public interface Bus { double[] at(int ms); }
    public interface Widgets {
        void button(ArmEditor.Action action, int x, int y, int w, int h);
        void slider(ArmEditor.Setting setting, int x, int y, int w, int h, String hint);
        void text(String text, String hint, int x, int y, int w);
        void lane(int x, int y, int w, int h);
    }
    public interface Fill { void fill(int x0, int y0, int x1, int y1, int argb); }
    // two animations move the model's parts and the buses the settings name the same way
    public static boolean same(Animation a, Animation b, List<String> parts) {
        return same(a, b, () -> parts);
    }

    public static boolean same(Animation a, Animation b, java.util.function.Supplier<List<String>> parts) {
        if (a == b) return true;
        if (a.duration() != b.duration()) return false;
        var names = new LinkedHashSet<String>(parts.get());
        for (String s : new String[] {Config.armReleaseLeft, Config.armReleaseRight}) if (!s.isEmpty()) names.add(s);
        for (String s : new String[] {Config.armLeftCarry, Config.armRightCarry}) {
            var c = ArmRig.carry(s);
            if (c != null) names.addAll(List.of(c.buses()));
        }
        for (String n : names) {
            var x = a.bus(n);
            var y = b.bus(n);
            if ((x == null) != (y == null)) return false;
            if (x == null) continue;
            for (int t = 0; t <= a.duration(); t += ArmEditor.STEP)
                if (!Arrays.equals(x.at(t), y.at(t))) return false;
        }
        return true;
    }

    // the buses that move in a clip, from the model's part names and the buses the settings name
    public static Map<String, int[]> moves(Animation a, List<String> parts) {
        return moves(a, () -> parts);
    }

    public static Map<String, int[]> moves(Animation a, java.util.function.Supplier<List<String>> parts) {
        if (a == null) return Map.of();
        var names = new LinkedHashSet<String>(parts.get());
        for (String s : new String[] {Config.armReleaseLeft, Config.armReleaseRight}) if (!s.isEmpty()) names.add(s);
        for (String s : new String[] {Config.armLeftCarry, Config.armRightCarry}) {
            var c = ArmRig.carry(s);
            if (c != null) names.addAll(List.of(c.buses()));
        }
        Map<String, int[]> out = new LinkedHashMap<>();
        int end = a.duration();
        for (String bus : names) {
            var s = a.bus(bus);
            if (s == null) continue;
            var spans = new ArrayList<Integer>();
            double[] last = s.at(0);
            boolean moving = false;
            for (int t = ArmEditor.STEP; t <= end; t += ArmEditor.STEP) {
                double[] now = s.at(t);
                boolean m = !Arrays.equals(now, last);
                if (m != moving) spans.add(t - ArmEditor.STEP);
                moving = m;
                last = now;
            }
            if (moving) spans.add(end);
            if (spans.isEmpty()) continue;
            out.put(bus, spans.stream().mapToInt(Integer::intValue).toArray());
        }
        return out;
    }

    // a row of buttons across the panel: each as wide as its label needs, the rest of the line shared out; the
    // buttons that do not fit go on to the next line. The y under the row
    public int row(Map<String, ArmEditor.Action> a, int y, Widgets widgets, String... ids) {
        var list = new ArrayList<ArmEditor.Action>();
        for (String id : ids) if (a.containsKey(id)) list.add(a.get(id));
        int from = 0;
        while (from < list.size()) {
            int to = from, used = 0;
            while (to < list.size()) {
                int w = this.width.applyAsInt(list.get(to).label()) + 8;
                if (to > from && used + GAP + w > panelW) break;
                used += (to > from ? GAP : 0) + w;
                to++;
            }
            need = Math.max(need, used);
            int n = to - from, spare = Math.max(0, panelW - used), x = 4;
            for (int i = from; i < to; i++) {
                int width = this.width.applyAsInt(list.get(i).label()) + 8 + spare / n + (i == to - 1 ? spare % n : 0);
                widgets.button(list.get(i), x, y, width, H);
                x += width + GAP;
            }
            y += H + GAP;
            from = to;
        }
        return y;
    }

    public void layout(int screenWidth, int height, Map<String, int[]> moves, Widgets widgets) {
        panelW = Math.max(MIN_W, screenWidth / 3);
        need = 0;
        Map<String, ArmEditor.Action> a = new LinkedHashMap<>();
        for (var x : model.actions()) a.put(x.id(), x);
        int y = 14;
        y = row(a, y, widgets, "page.time", "page.key", "page.grip", "page.arm", "page.both", "page.file");
        if (model.page != ArmEditor.Page.TIME) {
            settingsPage(a, y, height, widgets);
            actionsShown = signature();
            return;
        }
        actionsShown = signature();
        y = row(a, y, widgets, "clip.prev", "clip.next", "hand.right", "hand.left");
        y = row(a, y, widgets, "time.start", "time.back", "play", "time.forward", "time.end", "speed");
        y = row(a, y, widgets, "key.prev", "key.next", "undo", "redo");
        y = row(a, y, widgets, "reset", "arms.own", "arms.shared", "close");
        textY = y + 1;
        // two lines of text, then the time lane: ruler and "what moves the hand", the tracks, the buses
        timelineY = y + 32;
        int rows = ArmEditor.Track.values().length;
        int fixed = 16 + rows * ROW + 2;
        int busRows = Math.clamp((height - 4 - timelineY - fixed) / (BUS + 1), 0, Math.min(moves.size(), 8));
        timelineH = fixed + busRows * (BUS + 1);
        for (int i = 0; i < rows; i++) {
            var t = ArmEditor.Track.values()[i];
            widgets.button(a.get("track." + t.name().toLowerCase(Locale.ROOT)), 4, timelineY + 16 + i * ROW, LABEL, ROW - 1);
        }
        widgets.lane(4 + LABEL + 2, timelineY, panelW - LABEL - 2, timelineH);
    }

    // a settings page: the animation still plays above; then one line per setting, its buttons at the right
    private void settingsPage(Map<String, ArmEditor.Action> a, int y, int height, Widgets widgets) {
        y = row(a, y, widgets, "clip.prev", "play", "clip.next", "speed");
        y = row(a, y, widgets, "hand.right", "hand.left", "undo", "redo");
        y = row(a, y, widgets, "reset", "arms.own", "arms.shared", "close");
        if (model.page == ArmEditor.Page.KEY) {
            y = row(a, y, widgets, "key.prev", "key.next", "key.add", "key.delete");
            y = row(a, y, widgets, "key.view.where", "key.view.approach", "key.view.track", "key.view.hold");
        }
        textY = y + 1;
        y += 12;
        // as many lines as fit above the screen's bottom; the rest is scrolled to, with buttons the model now has
        model.room = Math.max(2, (height - 2 - SET_H - y) / SET_STEP + 1);
        a.clear();
        for (var x : model.actions()) a.put(x.id(), x);
        for (var r : model.shownRows()) {
            int right = 4 + panelW;
            for (int i = r.ids().size() - 1; i >= 0; i--) {
                var act = a.get(r.ids().get(i));
                if (act == null) continue;
                int w = act.label().length() <= 1 ? SMALL : width.applyAsInt(act.label()) + 8;
                right -= w;
                widgets.button(act, right, y, w, SET_H);
                right -= GAP;
            }
            int label = r.slider() != null ? width.applyAsInt(r.slider().text()) + 4 : width.applyAsInt(r.text());
            need = Math.max(need, panelW - (right - 4) + label);
            if (r.slider() != null) widgets.slider(r.slider(), 4, y, right - 4, SET_H, r.hint());
            else widgets.text(r.text(), r.hint(), 4, y + 2, right - 4);
            y += SET_STEP;
        }
    }

    public String signature() {
        var sb = new StringBuilder();
        for (var a : model.actions()) sb.append(a.id()).append(a.label()).append(a.why()).append(';');
        return sb.toString();
    }

    public String title() {
        var clip = model.clip();
        String shared = model.sharedWith();
        String from = Grips.inheritsFrom(baseGun());
        String whose = shared == null ? from == null ? "" : " · наследует «" + model.clips.gunName(from) + "»"
                : Grips.ownArms(baseGun()) ? " · свои руки" : " · руки общие с «" + model.clips.gunName(shared) + "»";
        if (clip == null) return "Руки пушки · нет анимаций" + whose;
        String head = clip.label() + " · " + ArmEditor.seconds(clip.ms());
        for (String t : new String[] {"Руки пушки · " + head + whose, head + whose, head + whose.replace("руки общие", "общие")})
            if (width.applyAsInt(t) <= panelW) return t;
        return clip.label() + whose.replace("руки общие", "общие");
    }

    public String now() {
        return "Сейчас (" + Math.round(model.time) + " мс): " + model.driver(model.time).label;
    }

    public String baseGun() {
        int dash = model.gun.indexOf('-');
        return dash < 0 ? model.gun : model.gun.substring(0, dash);
    }

    public String where() {
        return (model.clipList().isEmpty() ? "" : model.clip().id()) + "|" + model.hand + "|" + model.time + "|" + model.track + "|" + model.page + "|" + model.shownView()
                + "|" + model.first;
    }

    public static String buttonTip(ArmEditor.Action a) {
        return a.hint() + (a.hotkey().isEmpty() ? "" : " Клавиша: " + a.hotkey() + ".") + (a.active() ? "" : "\nСейчас нельзя: " + a.why() + ".");
    }
    public static String sliderTip(ArmEditor.Setting s, String hint) {
        boolean active = s.why() == null;
        return hint + " Тяни или щёлкни; правой кнопкой — ввести число." + (active ? "" : "\nСейчас нельзя: " + s.why() + ". Значение: "
                    + ArmEditor.number(s.value(), s.step()) + (s.unit().isEmpty() ? "" : " " + s.unit()) + ".");
    }
    public static String typingTip(ArmEditor.Setting typed) {
        return typed.label() + ": введи число и нажми Enter (Esc — не менять). Можно от "
                + ArmEditor.number(typed.min(), typed.step()) + " до " + ArmEditor.number(typed.max(), typed.step()) + ".";
    }
    public static double initial(ArmEditor.Setting s) {
        return Math.clamp((s.value() - s.min()) / (s.max() - s.min()), 0.0, 1.0);
    }
    public static float target(ArmEditor.Setting setting, double value) {
        return setting.min() + (float) value * (setting.max() - setting.min());
    }
    public static String sliderText(ArmEditor.Setting setting, double value) {
        float v = ArmEditor.snap(Math.clamp(target(setting, value), setting.min(), setting.max()), setting.step());
        return new ArmEditor.Setting(setting.id(), setting.label(), setting.hint(), setting.unit(), v, setting.min(),
                    setting.max(), setting.step(), setting.why(), setting.off()).text();
    }
    public static final String LANE_TIP = "Время анимации. Щёлкни или тяни, чтобы выбрать момент. Верхняя полоса — что ведёт руку; ромбы — ключи дорожек; серое — дорожку перекрывает другая; внизу — когда двигаются детали.";
    public static String wheel(double mx, double sy, int panelW, boolean typing) {
        return mx < panelW + 8 && sy != 0 && !typing ? sy > 0 ? "rows.up" : "rows.down" : null;
    }
    public static String key(int key, int modifiers) {
        boolean ctrl = (modifiers & 2) != 0;
        return switch (key) {
            case 32 -> "play";
            case 263 -> "time.back";
            case 262 -> "time.forward";
            case 268 -> "time.start";
            case 269 -> "time.end";
            case 266 -> "clip.prev";
            case 267 -> "clip.next";
            case 91 -> "key.prev";
            case 93 -> "key.next";
            case 260 -> "key.add";
            case 261 -> "key.delete";
            case 90 -> ctrl ? "undo" : null;
            case 67 -> ctrl ? "key.copy" : null;
            case 86 -> ctrl ? "key.paste" : null;
            case 89 -> ctrl ? "redo" : null;
            default -> null;
        };
    }
    public float timeAt(double mx, int x, int w) {
        return (float) Math.clamp((mx - x) / w, 0, 1) * model.duration();
    }
    public int xAt(float t, int x, int w) {
        return x + Math.round(t / Math.max(1, model.duration()) * (w - 1));
    }
    public void lane(int x, int y, int w, int h, int mx, int my, Map<String, int[]> moves, Fill g, java.util.function.Consumer<String> tip) {
        g.fill(x, y, x + w, y + h, 0xC0181820);
        int duration = model.duration();
        if (duration <= 0) return;
        // ruler: a tick each 100 ms, a long one each second
        for (int t = 0; t <= duration; t += 100) {
            int tx = xAt(t, x, w);
            g.fill(tx, y, tx + 1, y + (t % 1000 == 0 ? 6 : 3), 0xFF777777);
        }
        // what moves the hand along the animation
        var drivers = model.drivers();
        for (int i = 0; i < drivers.length; i++) {
            int x0 = xAt(i * ArmEditor.STEP, x, w), x1 = Math.max(x0 + 1, xAt(Math.min((i + 1) * ArmEditor.STEP, duration), x, w));
            g.fill(x0, y + 8, x1, y + 14, COLOR[drivers[i].ordinal()]);
        }
        var tracks = ArmEditor.Track.values();
        for (int r = 0; r < tracks.length; r++) {
            var t = tracks[r];
            int ry = y + 16 + r * ROW;
            if (t == model.track) g.fill(x, ry, x + w, ry + ROW - 1, 0x40FFFFFF);
            if (model.trackWhy(t) != null) {
                g.fill(x, ry, x + w, ry + ROW - 1, 0x60000000);
                continue;
            }
            for (int i = 0; i < drivers.length; i++) {
                if (ArmEditor.coveredBy(t, drivers[i]) == null) continue;
                int x0 = xAt(i * ArmEditor.STEP, x, w);
                g.fill(x0, ry + 4, x0 + 1, ry + ROW - 5, 0x80888888);
            }
            for (float k : model.keys(t)) {
                if (k < 0 || k > duration) continue;
                int kx = xAt(k, x, w), cy = ry + ROW / 2 - 1;
                int c = t == model.track ? 0xFFFFFFFF : 0xFFB0B0B0;
                g.fill(kx - 1, cy - 2, kx + 2, cy + 3, c);
                g.fill(kx - 2, cy - 1, kx + 3, cy + 2, c);
            }
        }
        int by = y + 16 + tracks.length * ROW + 2, n = 0;
        for (var e : moves.entrySet()) {
            if (n++ >= 8) break;
            int[] s = e.getValue();
            for (int j = 0; j + 1 < s.length; j += 2) g.fill(xAt(s[j], x, w), by, Math.max(xAt(s[j], x, w) + 1, xAt(s[j + 1], x, w)), by + BUS, 0xFF607080);
            if (my >= by && my < by + BUS + 1 && mx >= x && mx < x + w)
                tip.accept("Двигается деталь " + e.getKey());
            by += BUS + 1;
        }
        int px = xAt(model.time, x, w);
        g.fill(px, y, px + 1, y + h, 0xFFFF5555);
    }
}
