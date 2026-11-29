package acup.gunfeel;
import java.util.*;
import java.util.function.ToIntFunction;
final class ArmEditorPanelOld {
    private static final int MIN_W = 248, H = 14, GAP = 2, LABEL = 84, ROW = 10, BUS = 4, SET_H = 12, SET_STEP = 13, SMALL = 16;
    private static final int[] COLOR = {0xFF555566, 0xFFB07CFF, 0xFF4FC3F7, 0xFFFFB74D, 0xFFE57373, 0xFF81C784, 0xFF9E9E9E};
    final ArmEditor model;
    final Font font;
    final int width, height;
    final ArmEditorPanel.Widgets widgets;
    final Map<String, int[]> moves;
    int panelW = MIN_W, need, textY, timelineY, timelineH;
    String actionsShown = "";
    record Text(String text, String hint, int x, int y, int w) {}
    final List<Text> texts = new ArrayList<>() {
        public boolean add(Text t) {
            widgets.text(t.text(), t.hint(), t.x(), t.y(), t.w());
            return super.add(t);
        }
    };
    ArmEditorPanelOld(ArmEditor model, ToIntFunction<String> widthOf, int width, int height, Map<String, int[]> moves, ArmEditorPanel.Widgets widgets) {
        this.model=model; font=new Font(widthOf); this.width=width; this.height=height; this.moves=moves; this.widgets=widgets;
    }
    record Font(ToIntFunction<String> f) { int width(String s) { return f.applyAsInt(s); } }
    final class Button {
        final ArmEditor.Action a;
        final int x, y, w;
        Button(ArmEditor.Action a, int x, int y, int w) { this.a=a; this.x=x; this.y=y; this.w=w; widgets.button(a,x,y,w,H); }
        void setHeight(int h) { widgets.button(a,x,y,w,h); }
    }
    Button button(ArmEditor.Action a, int x, int y, int w) { return new Button(a,x,y,w); }
    record Slider(ArmEditor.Setting s, int x, int y, int w, int h, String hint) {}
    void addRenderableWidget(Slider s) { widgets.slider(s.s(),s.x(),s.y(),s.w(),s.h(),s.hint()); }
    void addRenderableWidget(Lane l) { widgets.lane(l.x,l.y,l.w,l.h); }
    protected void init() {
        panelW = Math.max(MIN_W, width / 3);
        need = 0;
        Map<String, ArmEditor.Action> a = new LinkedHashMap<>();
        for (var x : model.actions()) a.put(x.id(), x);
        int y = 14;
        y = row(a, y, "page.time", "page.key", "page.grip", "page.arm", "page.both", "page.file");
        if (model.page != ArmEditor.Page.TIME) {
            settingsPage(a, y);
            actionsShown = signature();
            return;
        }
        actionsShown = signature();
        y = row(a, y, "clip.prev", "clip.next", "hand.right", "hand.left");
        y = row(a, y, "time.start", "time.back", "play", "time.forward", "time.end", "speed");
        y = row(a, y, "key.prev", "key.next", "undo", "redo");
        y = row(a, y, "reset", "arms.own", "arms.shared", "close");
        textY = y + 1;
        // two lines of text, then the time lane: ruler and "what moves the hand", the tracks, the buses
        timelineY = y + 32;
        int rows = ArmEditor.Track.values().length;
        int fixed = 16 + rows * ROW + 2;
        int busRows = Math.clamp((height - 4 - timelineY - fixed) / (BUS + 1), 0, Math.min(moves.size(), 8));
        timelineH = fixed + busRows * (BUS + 1);
        for (int i = 0; i < rows; i++) {
            var t = ArmEditor.Track.values()[i];
            var b = button(a.get("track." + t.name().toLowerCase(Locale.ROOT)), 4, timelineY + 16 + i * ROW, LABEL);
            b.setHeight(ROW - 1);
        }
        addRenderableWidget(new Lane(4 + LABEL + 2, timelineY, panelW - LABEL - 2, timelineH));
    }
    private int row(Map<String, ArmEditor.Action> a, int y, String... ids) {
        var list = new ArrayList<ArmEditor.Action>();
        for (String id : ids) if (a.containsKey(id)) list.add(a.get(id));
        int from = 0;
        while (from < list.size()) {
            int to = from, used = 0;
            while (to < list.size()) {
                int w = font.width(list.get(to).label()) + 8;
                if (to > from && used + GAP + w > panelW) break;
                used += (to > from ? GAP : 0) + w;
                to++;
            }
            need = Math.max(need, used);
            int n = to - from, spare = Math.max(0, panelW - used), x = 4;
            for (int i = from; i < to; i++) {
                int width = font.width(list.get(i).label()) + 8 + spare / n + (i == to - 1 ? spare % n : 0);
                button(list.get(i), x, y, width);
                x += width + GAP;
            }
            y += H + GAP;
            from = to;
        }
        return y;
    }
    private void settingsPage(Map<String, ArmEditor.Action> a, int y) {
        y = row(a, y, "clip.prev", "play", "clip.next", "speed");
        y = row(a, y, "hand.right", "hand.left", "undo", "redo");
        y = row(a, y, "reset", "arms.own", "arms.shared", "close");
        if (model.page == ArmEditor.Page.KEY) {
            y = row(a, y, "key.prev", "key.next", "key.add", "key.delete");
            y = row(a, y, "key.view.where", "key.view.approach", "key.view.track", "key.view.hold");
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
                int w = act.label().length() <= 1 ? SMALL : font.width(act.label()) + 8;
                right -= w;
                button(act, right, y, w).setHeight(SET_H);
                right -= GAP;
            }
            int label = r.slider() != null ? font.width(r.slider().text()) + 4 : font.width(r.text());
            need = Math.max(need, panelW - (right - 4) + label);
            if (r.slider() != null) addRenderableWidget(new Slider(r.slider(), 4, y, right - 4, SET_H, r.hint()));
            else texts.add(new Text(r.text(), r.hint(), 4, y + 2, right - 4));
            y += SET_STEP;
        }
    }
    String signature() {
        var sb = new StringBuilder();
        for (var a : model.actions()) sb.append(a.id()).append(a.label()).append(a.why()).append(';');
        return sb.toString();
    }
    String title() {
        var clip = model.clip();
        String shared = model.sharedWith();
        String from = Grips.inheritsFrom(baseGun());
        String whose = shared == null ? from == null ? "" : " · наследует «" + model.clips.gunName(from) + "»"
                : Grips.ownArms(baseGun()) ? " · свои руки" : " · руки общие с «" + model.clips.gunName(shared) + "»";
        if (clip == null) return "Руки пушки · нет анимаций" + whose;
        String head = clip.label() + " · " + ArmEditor.seconds(clip.ms());
        for (String t : new String[] {"Руки пушки · " + head + whose, head + whose, head + whose.replace("руки общие", "общие")})
            if (font.width(t) <= panelW) return t;
        return clip.label() + whose.replace("руки общие", "общие");
    }
    String now() {
        return "Сейчас (" + Math.round(model.time) + " мс): " + model.driver(model.time).label;
    }
    String baseGun() {
        int dash = model.gun.indexOf('-');
        return dash < 0 ? model.gun : model.gun.substring(0, dash);
    }
    String where() {
        return (model.clipList().isEmpty() ? "" : model.clip().id()) + "|" + model.hand + "|" + model.time + "|" + model.track + "|" + model.page + "|" + model.shownView()
                + "|" + model.first;
    }
    static List<String> parts;
    final Map<String, BusAnimation> animations = new HashMap<>();
    record BusAnimation(ArmEditorPanel.Animation a) {
        int getDuration() { return a.duration(); }
        Bus getBus(String name) { var b=a.bus(name); return b==null?null:new Bus(b); }
    }
    record Bus(ArmEditorPanel.Bus b) { double[] getTransformation(int ms) { return b.at(ms); } }
        static boolean same(BusAnimation a, BusAnimation b) {
            if (a == b) return true;
            if (a.getDuration() != b.getDuration()) return false;
            var names = new LinkedHashSet<String>(parts);
            for (String s : new String[] {Config.armReleaseLeft, Config.armReleaseRight}) if (!s.isEmpty()) names.add(s);
            for (String s : new String[] {Config.armLeftCarry, Config.armRightCarry}) {
                var c = ArmRig.carry(s);
                if (c != null) names.addAll(List.of(c.buses()));
            }
            for (String n : names) {
                var x = a.getBus(n);
                var y = b.getBus(n);
                if ((x == null) != (y == null)) return false;
                if (x == null) continue;
                for (int t = 0; t <= a.getDuration(); t += ArmEditor.STEP)
                    if (!Arrays.equals(x.getTransformation(t), y.getTransformation(t))) return false;
            }
            return true;
        }
        public Map<String, int[]> moves(String clip) {
            BusAnimation a = animations.get(clip);
            if (a == null) return Map.of();
            var names = new LinkedHashSet<String>(parts);
            for (String s : new String[] {Config.armReleaseLeft, Config.armReleaseRight}) if (!s.isEmpty()) names.add(s);
            for (String s : new String[] {Config.armLeftCarry, Config.armRightCarry}) {
                var c = ArmRig.carry(s);
                if (c != null) names.addAll(List.of(c.buses()));
            }
            Map<String, int[]> out = new LinkedHashMap<>();
            int end = a.getDuration();
            for (String bus : names) {
                var s = a.getBus(bus);
                if (s == null) continue;
                var spans = new ArrayList<Integer>();
                double[] last = s.getTransformation(0);
                boolean moving = false;
                for (int t = ArmEditor.STEP; t <= end; t += ArmEditor.STEP) {
                    double[] now = s.getTransformation(t);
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
    final class Lane {
        final int x,y,w,h;
        Lane(int x,int y,int w,int h) { this.x=x; this.y=y; this.w=w; this.h=h; }
        int getX(){return x;} int getY(){return y;} int getWidth(){return w;} int getHeight(){return h;}
        float timeAt(double mx) {
            return (float) Math.clamp((mx - getX()) / getWidth(), 0, 1) * model.duration();
        }
        int xAt(float t) {
            return getX() + Math.round(t / Math.max(1, model.duration()) * (getWidth() - 1));
        }
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
            int x = getX(), y = getY(), w = getWidth();
            g.fill(x, y, x + w, y + getHeight(), 0xC0181820);
            int duration = model.duration();
            if (duration <= 0) return;
            // ruler: a tick each 100 ms, a long one each second
            for (int t = 0; t <= duration; t += 100) {
                int tx = xAt(t);
                g.fill(tx, y, tx + 1, y + (t % 1000 == 0 ? 6 : 3), 0xFF777777);
            }
            // what moves the hand along the animation
            var drivers = model.drivers();
            for (int i = 0; i < drivers.length; i++) {
                int x0 = xAt(i * ArmEditor.STEP), x1 = Math.max(x0 + 1, xAt(Math.min((i + 1) * ArmEditor.STEP, duration)));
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
                    int x0 = xAt(i * ArmEditor.STEP);
                    g.fill(x0, ry + 4, x0 + 1, ry + ROW - 5, 0x80888888);
                }
                for (float k : model.keys(t)) {
                    if (k < 0 || k > duration) continue;
                    int kx = xAt(k), cy = ry + ROW / 2 - 1;
                    int c = t == model.track ? 0xFFFFFFFF : 0xFFB0B0B0;
                    g.fill(kx - 1, cy - 2, kx + 2, cy + 3, c);
                    g.fill(kx - 2, cy - 1, kx + 3, cy + 2, c);
                }
            }
            int by = y + 16 + tracks.length * ROW + 2, n = 0;
            for (var e : moves.entrySet()) {
                if (n++ >= 8) break;
                int[] s = e.getValue();
                for (int j = 0; j + 1 < s.length; j += 2) g.fill(xAt(s[j]), by, Math.max(xAt(s[j]) + 1, xAt(s[j + 1])), by + BUS, 0xFF607080);
                if (my >= by && my < by + BUS + 1 && mx >= x && mx < x + w)
                    g.setTooltipForNextFrame(font, Component.literal("Двигается деталь " + e.getKey()), mx, my);
                by += BUS + 1;
            }
            int px = xAt(model.time);
            g.fill(px, y, px + 1, y + getHeight(), 0xFFFF5555);
        }
    }
    record GuiGraphicsExtractor(ArmEditorPanel.Fill fill, java.util.function.Consumer<String> tip) {
        void fill(int x0,int y0,int x1,int y1,int argb) { fill.fill(x0,y0,x1,y1,argb); }
        void setTooltipForNextFrame(Font font,String text,int mx,int my) { tip.accept(text); }
    }
    static final class Component { static String literal(String s) { return s; } }
    static String key(int key, int modifiers) {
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
    static String buttonTip(ArmEditor.Action a) {
        String tip = a.hint() + (a.hotkey().isEmpty() ? "" : " Клавиша: " + a.hotkey() + ".") + (a.active() ? "" : "\nСейчас нельзя: " + a.why() + ".");
        return tip;
    }
    static String sliderTip(ArmEditor.Setting s, String hint) {
        boolean active = s.why() == null;
        return hint + " Тяни или щёлкни; правой кнопкой — ввести число." + (active ? "" : "\nСейчас нельзя: " + s.why() + ". Значение: "
                    + ArmEditor.number(s.value(), s.step()) + (s.unit().isEmpty() ? "" : " " + s.unit()) + ".");
    }
    static String typingTip(ArmEditor.Setting typed) {
        return typed.label() + ": введи число и нажми Enter (Esc — не менять). Можно от "
                + ArmEditor.number(typed.min(), typed.step()) + " до " + ArmEditor.number(typed.max(), typed.step()) + ".";
    }
    static double initial(ArmEditor.Setting s) {
        return Math.clamp((s.value() - s.min()) / (s.max() - s.min()), 0.0, 1.0);
    }
    static float target(ArmEditor.Setting setting, double value) {
        return setting.min() + (float) value * (setting.max() - setting.min());
    }
    static String sliderText(ArmEditor.Setting setting, double value) {
        float v = ArmEditor.snap(Math.clamp(target(setting,value), setting.min(), setting.max()), setting.step());
        return new ArmEditor.Setting(setting.id(), setting.label(), setting.hint(), setting.unit(), v, setting.min(),
                    setting.max(), setting.step(), setting.why(), setting.off()).text();
    }
}
