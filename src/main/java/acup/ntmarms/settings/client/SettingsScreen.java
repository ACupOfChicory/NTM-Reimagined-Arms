package acup.ntmarms.settings.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import acup.ntmarms.settings.Setting;
import acup.ntmarms.settings.SettingChangePayload;
import acup.ntmarms.settings.SettingsProblem;
import acup.ntmarms.settings.SettingsServer;
import acup.ntmarms.settings.SettingsView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
//? if >=26 {
import net.minecraft.server.permissions.Permissions;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//?} else {
//?}

/**
 * The settings behind the mods' menu, made of the table (SettingsTable): the player's own, and the server's. The server's
 * are changed here in one's own world and on a server by its operators; everyone else sees what the server has.
 */
public final class SettingsScreen extends OptionsSubScreen {
    public enum Tab {
        PLAYER, SERVER;

        Component title() {
            return Component.translatable("ntmarms.settings.tab." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final int HEADER = 53, HALF = 150, WHOLE = 310;

    private final Tab tab;
    private final SettingsView view;

    public SettingsScreen(Screen parent, Tab tab) {
        super(parent, Minecraft.getInstance().options, Component.translatable("ntmarms.settings.title"));
        this.tab = tab;
        this.view = new SettingsView(tab == Tab.SERVER, side(Minecraft.getInstance()), new InGame());
    }

    private static SettingsView.Side side(Minecraft mc) {
        if (mc.player == null || mc.hasSingleplayerServer()) return SettingsView.Side.OWN;
        //? if >=26 {
        return mc.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) ? SettingsView.Side.OPERATOR : SettingsView.Side.GUEST;
        //?} else {
        /*return mc.player.hasPermissions(2) ? SettingsView.Side.OPERATOR : SettingsView.Side.GUEST;
        *///?}
    }

    // ---- the widgets

    @Override
    protected void addTitle() {
        layout.setHeaderHeight(HEADER);
        LinearLayout head = layout.addToHeader(LinearLayout.vertical().spacing(6));
        head.defaultCellSetting().alignHorizontallyCenter();
        head.addChild(new StringWidget(title, font));
        LinearLayout tabs = head.addChild(LinearLayout.horizontal().spacing(WHOLE - 2 * HALF));
        for (Tab t : Tab.values()) {
            Button b = Button.builder(t.title(), x -> show(new SettingsScreen(lastScreen, t))).width(HALF).build();
            b.active = t != tab;
            tabs.addChild(b);
        }
    }

    private static void show(Screen s) {
        //? if >=26 {
        Minecraft.getInstance().gui.setScreen(s);
        //?} else {
        /*Minecraft.getInstance().setScreen(s);
        *///?}
    }

    @Override
    protected void addOptions() {
        if (tab == Tab.SERVER) text(Component.translatable("ntmarms.settings.side." + view.side.name().toLowerCase(Locale.ROOT)));
        List<AbstractWidget> row = new ArrayList<>();
        String group = null;
        for (Setting s : view.rows()) {
            if (!s.group.equals(group)) {
                list.addSmall(row);
                row.clear();
                text(Component.translatable(s.groupKey()));
                group = s.group;
            }
            row.add(widget(s));
        }
        list.addSmall(row);
    }

    private void text(Component text) {
        list.addSmall(List.of(new StringWidget(WHOLE, 20, text, font)));
    }

    private AbstractWidget widget(Setting s) {
        String now = view.value(s);
        AbstractWidget w = s.kind == Setting.Kind.NUMBER || s.slider ? new Slider(s, now) : button(s, now);
        w.setTooltip(Tooltip.create(Component.translatable(s.aboutKey()).append("\n").append(Component.translatable("ntmarms.settings.default", word(s, s.def)))));
        w.active = view.mayChange();
        return w;
    }

    private Button button(Setting s, String now) {
        String[] at = {now};
        return Button.builder(label(s, now), b -> {
            at[0] = SettingsView.after(s, at[0]);
            b.setMessage(label(s, at[0]));
            view.change(s, at[0]);
        }).size(HALF, 20).build();
    }

    static Component label(Setting s, String value) {
        return CommonComponents.optionNameValue(Component.translatable(s.nameKey()), word(s, value));
    }

    private static Component word(Setting s, String value) {
        return s.kind == Setting.Kind.NUMBER ? Component.literal(s.shown(value)) : Component.translatable(s.valueKey(value));
    }

    private final class Slider extends AbstractSliderButton {
        private final Setting setting;
        private String now;

        Slider(Setting s, String now) {
            super(0, 0, HALF, 20, label(s, now), (double) s.place(now) / s.steps());
            this.setting = s;
            this.now = now;
        }

        @Override
        protected void updateMessage() {
            setMessage(label(setting, now));
        }

        @Override
        protected void applyValue() {
            // the handle stays where it is put: an arrow key moves it by less than a step
            String v = setting.at((int) Math.round(value * setting.steps()));
            if (v.equals(now)) return;
            now = v;
            view.slid(setting, v);
        }
    }

    // ---- the game round it

    private static final class InGame implements SettingsView.Game {
        @Override
        public void send(String id, String value) {
            if (Minecraft.getInstance().getConnection() == null) return;
            //? if >=26 {
            ClientPacketDistributor.sendToServer(new SettingChangePayload(id, value));
            //?} else {
            /*net.neoforged.neoforge.network.PacketDistributor.sendToServer(new SettingChangePayload(id, value));
            *///?}
        }

        @Override
        public void failed(SettingsProblem problem) {
            var player = Minecraft.getInstance().player;
            if (player != null) player.sendSystemMessage(SettingsServer.line(problem));
        }
    }

    @Override
    public void tick() {
        super.tick();
        view.tick();
    }

    @Override
    public void removed() {
        view.close();
        super.removed();
    }
}
