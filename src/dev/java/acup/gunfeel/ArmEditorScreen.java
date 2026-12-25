package acup.gunfeel;

import static acup.gunfeel.ArmEditorPanel.*;

import java.util.*;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.BusAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Экран «Руки пушки»: показывает {@link ArmEditor}. Каждая кнопка — действие модели с подсказкой. */
public final class ArmEditorScreen extends Screen {
    private final Screen parent;
    private final Item item;
    private final ArmEditor model;
    private final Map<String, int[]> moves = new LinkedHashMap<>();
    private final ArmEditorPanel panel;
    private int previewClip = -1;
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    // texts of the settings pages: where they stand, how wide they may be, and their hint
    record Text(String text, String hint, int x, int y, int w) {
    }

    private final List<Text> texts = new ArrayList<>();
    private Slider held;
    // a number being typed for a slider (right click on it): the box over the slider, the slider's setting
    private EditBox typing;
    private ArmEditor.Setting typed;
    // what the editor showed when the box was opened: the box closes, taking nothing, once that changes
    private String typedWhere;

    public ArmEditorScreen(Screen parent, Item item, String gun) {
        super(Component.literal("Руки пушки"));
        this.parent = parent;
        this.item = item;
        String v = String.valueOf(acup.gunfeel.compat.Compat.modVersion());
        ArmEditor.modVersion = "X" + v.split("\\+")[0] + ", " + v;
        this.model = new ArmEditor(gun, new GameClips());
        this.panel = new ArmEditorPanel(model, s -> font.width(s));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    ArmEditor model() {
        return model;
    }

    // ---------------------------------------------------------------- the gun's animations from NTM

    private final class GameClips implements ArmEditor.Clips {
        private final Map<String, BusAnimation> animations = new LinkedHashMap<>();

        GameClips() {
            var player = Minecraft.getInstance().player;
            if (player == null || !(player.getMainHandItem().getItem() instanceof GunBaseNTItem gun)) return;
            var stack = player.getMainHandItem().copy();
            var factory = gun.getConfig(stack, 0).getAnims(stack);
            if (factory == null) return;
            // NTM picks some animations by the magazine (SPAS-12 reloads from empty otherwise): one with a round in
            // it, and one empty when that one differs
            ItemStack loaded = stack.copy(), empty = stack.copy();
            try {
                var mag = NtmApi.receivers(gun.getConfig(stack, 0), stack)[0].getMagazine(stack);
                mag.setAmount(loaded, Math.max(1, mag.getCapacity(loaded)));
                mag.setAmount(empty, 0);
            } catch (RuntimeException e) {
                GunFeel.LOGGER.debug("No magazine to empty for {}", stack, e);
                empty = null;
            }
            for (GunAnimation cue : GunAnimation.values()) {
                try {
                    BusAnimation a = factory.apply(loaded, cue);
                    if (a == null || a.getDuration() <= 0) continue;
                    animations.put(cue.name(), a);
                    BusAnimation b = empty == null ? null : factory.apply(empty, cue);
                    if (b != null && b.getDuration() > 0 && !same(a, b)) animations.put(cue.name() + ArmEditor.Clip.EMPTY, b);
                } catch (RuntimeException e) {
                    GunFeel.LOGGER.debug("No {} animation for {}", cue, stack, e);
                }
            }
        }

        // two animations move the model's parts and the buses the settings name the same way
        private static boolean same(BusAnimation a, BusAnimation b) {
            if (a == b) return true;
            return ArmEditorPanel.same(new Animation(a), new Animation(b), Arms::editorParts);
        }

        @Override
        public List<ArmEditor.Clip> list() {
            var out = new ArrayList<ArmEditor.Clip>();
            animations.forEach((id, a) -> out.add(new ArmEditor.Clip(id.replace(ArmEditor.Clip.EMPTY, ""), a.getDuration(), id)));
            return out;
        }

        @Override
        public ArmRig.Buses buses(String clip) {
            BusAnimation a = animations.get(clip);
            if (a == null) return ArmRig.Buses.NONE;
            return new ArmRig.Buses() {
                public boolean has(String bus) {
                    return a.getBus(bus) != null;
                }

                public double[] at(String bus, float ms) {
                    var s = a.getBus(bus);
                    return s == null ? null : NtmClient.sample(s, (int) ms);
                }

                public boolean drawn(String part, int nth) {
                    return Arms.editorPartDrawn(part, nth);
                }
            };
        }

        // the buses that move in a clip, from the model's part names and the buses the settings name
        @Override
        public Map<String, int[]> moves(String clip) {
            BusAnimation a = animations.get(clip);
            return ArmEditorPanel.moves(a == null ? null : new Animation(a), Arms::editorParts);
        }

        @Override
        public ArmEditor.Shape shape() {
            GunGeometry g = Arms.geometry(item);
            if (g == null) return null;
            return new ArmEditor.Shape() {
                public float[] min() {
                    return new float[] {g.minX, g.minY, g.minZ};
                }

                public float[] max() {
                    return new float[] {g.maxX, g.maxY, g.maxZ};
                }

                public float[] fractions(float[] point) {
                    return g.fractions(point);
                }

                public float[] point(float[] fractions) {
                    return g.grip(fractions);
                }
            };
        }

        @Override
        public String variant() {
            GunGeometry g = Arms.geometry(item);
            return g == null ? "" : g.missing;
        }

        @Override
        public List<String> parts() {
            return Arms.editorParts();
        }

        @Override
        public boolean scoped() {
            var player = Minecraft.getInstance().player;
            return player != null && PistolHold.scoped(player.getMainHandItem());
        }

        @Override
        public String gunName(String gun) {
            try {
                Item i = BuiltInRegistries.ITEM.getValue(Identifier.parse(gun.contains("-") ? gun.substring(0, gun.indexOf('-')) : gun));
                return new ItemStack(i).getHoverName().getString();
            } catch (RuntimeException e) {
                return gun;
            }
        }
    }

    private record Animation(BusAnimation animation) implements ArmEditorPanel.Animation {
        public int duration() { return animation.getDuration(); }
        public ArmEditorPanel.Bus bus(String name) {
            var bus = animation.getBus(name);
            return bus == null ? null : ms -> NtmClient.sample(bus, ms);
        }
    }

    // ---------------------------------------------------------------- preview: NTM's animation on its own clock

    private void syncPreview() {
        var clip = model.clip();
        if (clip == null) {
            ArmAnimationPreview.clear();
            previewClip = -1;
            return;
        }
        if (previewClip != model.clip || ArmAnimationPreview.animation() == null) {
            previewClip = model.clip;
            ArmAnimationPreview.start(GunAnimation.valueOf(clip.name()), ((GameClips) model.clips).animations.get(clip.id()));
            moves.clear();
            moves.putAll(model.clips.moves(clip.id()));
        }
        ArmAnimationPreview.speed(model.speed);
        if (model.playing) {
            ArmAnimationPreview.play(true);
            model.time = ArmAnimationPreview.millis();
        } else {
            ArmAnimationPreview.play(false);
            if (Math.round(model.time) != ArmAnimationPreview.millis()) ArmAnimationPreview.seek(model.time);
        }
    }

    // ---------------------------------------------------------------- widgets

    private Button button(ArmEditor.Action a, int x, int y, int w) {
        String tip = ArmEditorPanel.buttonTip(a);
        Button b = Button.builder(Component.literal(a.label()), p -> press(a.id())).bounds(x, y, w, H).build();
        b.setTooltip(Tooltip.create(Component.literal(tip)));
        b.active = a.active();
        buttons.put(a.id(), b);
        return addRenderableWidget(b);
    }

    // the button of an action now on screen, null = none
    Button button(String id) {
        return buttons.get(id);
    }

    int panel() {
        return panel.panelW;
    }

    int need() {
        return panel.need;
    }

    List<Text> texts() {
        return texts;
    }

    List<Slider> sliders() {
        var out = new ArrayList<Slider>();
        for (var w : children()) if (w instanceof Slider sl) out.add(sl);
        return out;
    }

    // after the model was changed from outside (the stand check)
    void refresh() {
        syncPreview();
        rebuildWidgets();
    }

    void press(String id) {
        model.press(id);
        String copy = model.takeClipboard();
        if (copy != null) Minecraft.getInstance().keyboardHandler.setClipboard(copy);
        if (model.closed) {
            onClose();
            return;
        }
        syncPreview();
        rebuildWidgets();
    }


    @Override
    protected void init() {
        syncPreview();
        buttons.clear();
        texts.clear();
        held = null;
        typing = null;
        typed = null;
        panel.layout(width, height, moves, new ArmEditorPanel.Widgets() {
            public void button(ArmEditor.Action action, int x, int y, int w, int h) {
                Button b = ArmEditorScreen.this.button(action, x, y, w);
                if (h != H) b.setHeight(h);
            }
            public void slider(ArmEditor.Setting setting, int x, int y, int w, int h, String hint) {
                addRenderableWidget(new Slider(setting, x, y, w, h, hint));
            }
            public void text(String text, String hint, int x, int y, int w) { texts.add(new Text(text, hint, x, y, w)); }
            public void lane(int x, int y, int w, int h) { addRenderableWidget(new Lane(x, y, w, h)); }
        });
    }

    // what the buttons show: rebuilt when it changes (a key passed while playing, the end reached)
    private String signature() { return panel.signature(); }

    @Override
    public void tick() {
        var player = Minecraft.getInstance().player;
        if (player == null || player.getMainHandItem().getItem() != item) {
            onClose();
            return;
        }
        syncPreview();
        if (typing != null && !where().equals(typedWhere)) stopTyping();
        // not while a slider is dragged: it would be made anew under the mouse
        if (held == null && typing == null && !signature().equals(panel.actionsShown)) rebuildWidgets();
    }

    @Override
    public void onClose() {
        model.playing = false;
        Grips.flush();
        ArmAnimationPreview.clear();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void removed() {
        ArmAnimationPreview.clear();
        Grips.flush();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int x, int y, float a) {
        g.fill(0, 0, panel.panelW + 8, height, 0x90101018);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        if (model.playing) model.time = ArmAnimationPreview.millis();
        super.extractRenderState(g, mx, my, a);
        g.text(font, title(), 4, 4, 0xFFFFCC55);
        g.text(font, now(), 4, panel.textY, COLOR[model.driver(model.time).ordinal()] | 0xFF000000);
        if (model.page != ArmEditor.Page.TIME) {
            for (var t : texts) {
                g.text(font, t.text(), t.x(), t.y(), 0xFFE0E0E0);
                if (mx >= t.x() && mx < t.x() + t.w() && my >= t.y() - 2 && my < t.y() + SET_H - 2)
                    g.setTooltipForNextFrame(font, Component.literal(t.hint()), mx, my);
            }
            return;
        }
        String note = model.trackNote(model.track);
        if (note == null) note = "Дорожка «" + model.track.label + "»: ключей " + model.keys(model.track).size() + ".";
        g.textWithWordWrap(font, Component.literal(note), 4, panel.textY + 10, panel.panelW, 0xFFAAAAAA);
    }

    // the line at the top: the animation, its length, whose arms these are; what does not fit in the panel is left
    // out, the screen's name first, then the length
    String title() { return panel.title(); }

    // the line over the settings or the time lane: what moves the hand now
    String now() { return panel.now(); }

    private String baseGun() { return panel.baseGun(); }

    // ---------------------------------------------------------------- a number typed for a slider

    EditBox typing() {
        return typing;
    }

    // a box over the slider with its value; Enter takes the number, Esc leaves it
    void startTyping(Slider sl) {
        if (typing != null) removeWidget(typing);
        // the number is for the key under the cursor now: the animation stops so that it stays the same key
        model.playing = false;
        typedWhere = where();
        typed = sl.setting;
        typing = new EditBox(font, sl.getX(), sl.getY(), sl.getWidth(), sl.getHeight(), Component.literal(typed.label()));
        typing.setMaxLength(24);
        typing.setValue(ArmRig.number(typed.value()).replace('.', ','));
        typing.setTooltip(Tooltip.create(Component.literal(ArmEditorPanel.typingTip(typed))));
        addRenderableWidget(typing);
        setFocused(typing);
        typing.setFocused(true);
    }

    // Enter: the typed number goes to the model; a number it does not take keeps the box open and says why
    // the key, part and page a slider is about
    private String where() { return panel.where(); }

    String finishTyping() {
        if (typing == null) return "нет поля";
        if (!where().equals(typedWhere)) {
            stopTyping();
            return "ползунок уже о другом ключе";
        }
        String why = model.type(typed.id(), typing.getValue());
        if (why != null) {
            typing.setTextColor(0xFFFF6666);
            typing.setTooltip(Tooltip.create(Component.literal("Не принято: " + why + ".")));
            return why;
        }
        syncPreview();
        rebuildWidgets();
        return null;
    }

    void stopTyping() {
        rebuildWidgets();
    }

    // the wheel over the panel scrolls the lines of settings, when not all fit
    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        String id = ArmEditorPanel.wheel(mx, sy, panel.panelW, typing != null);
        if (id != null) {
            var b = buttons.get(id);
            if (b != null && b.active) {
                press(id);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (typing != null) {
            if (event.key() == 257 || event.key() == 335) {
                finishTyping();
                return true;
            }
            if (event.key() == 256) {
                stopTyping();
                return true;
            }
            typing.keyPressed(event);
            return true;
        }
        String id = ArmEditorPanel.key(event.key(), event.modifiers());
        if (id != null) {
            press(id);
            return true;
        }
        return super.keyPressed(event);
    }

    // ---------------------------------------------------------------- a setting's slider

    final class Slider extends AbstractSliderButton {
        final ArmEditor.Setting setting;

        Slider(ArmEditor.Setting s, int x, int y, int w, int h, String hint) {
            super(x, y, w, h, Component.literal(s.text()), ArmEditorPanel.initial(s));
            this.setting = s;
            active = s.why() == null;
            setTooltip(Tooltip.create(Component.literal(ArmEditorPanel.sliderTip(s, hint))));
        }

        // a right click: type the number
        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == 1 && active && visible && isMouseOver(event.x(), event.y())) {
                startTyping(this);
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        private float target() { return ArmEditorPanel.target(setting, value); }

        @Override
        protected void updateMessage() { setMessage(Component.literal(ArmEditorPanel.sliderText(setting, value))); }

        @Override
        protected void applyValue() {
            held = this;
            model.slide(setting.id(), target(), false);
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            super.onRelease(event);
            release();
        }

        // the drag is over: one step of undo, buttons as the new value makes them
        void release() {
            if (held != this) return;
            held = null;
            model.slide(setting.id(), target(), true);
            rebuildWidgets();
        }

        // for the stand: as a click at this share of the width and a let-go
        void clickAt(double share) {
            value = Math.clamp(share, 0.0, 1.0);
            applyValue();
            updateMessage();
            release();
        }
    }

    // ---------------------------------------------------------------- the time lane: ruler, driver, keys, buses

    private final class Lane extends AbstractWidget {
        Lane(int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal("Время анимации"));
            setTooltip(Tooltip.create(Component.literal(
                    ArmEditorPanel.LANE_TIP)));
        }

        private float timeAt(double mx) { return panel.timeAt(mx, getX(), getWidth()); }

        private int xAt(float t) { return panel.xAt(t, getX(), getWidth()); }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            seekTo(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            seekTo(event.x());
        }

        private void seekTo(double mx) {
            model.playing = false;
            model.seek(timeAt(mx));
            syncPreview();
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
            panel.lane(getX(), getY(), getWidth(), getHeight(), mx, my, moves, g::fill,
                    tip -> g.setTooltipForNextFrame(font, Component.literal(tip), mx, my));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
