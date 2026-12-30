package acup.gunfeel.settings.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import acup.gunfeel.Config;
import acup.gunfeel.ModLog;
import acup.gunfeel.Quality;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ServerSettings;
import acup.gunfeel.settings.GameSettings;
import acup.gunfeel.settings.Setting;
import acup.gunfeel.settings.SettingChangePayload;
import acup.gunfeel.settings.SettingsProblem;
import acup.gunfeel.settings.SettingsServer;
import acup.gunfeel.settings.SettingsStore;
import acup.gunfeel.settings.SettingsTable;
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
            return Component.translatable("ntmgunfeel.settings.tab." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** whose the server's settings on the screen are */
    private enum Side {
        /** this game's: a world of one's own, or none yet */
        OWN,
        /** the server's, for an operator of it */
        OPERATOR,
        /** the server's, to look at */
        GUEST
    }

    private static final int HEADER = 53, HALF = 150, WHOLE = 310;

    private final Tab tab;
    private final Side side;
    // moved sliders, written when the hand rests: not at every pixel
    private final Map<Setting, String> moved = new LinkedHashMap<>();
    private int rest;

    public SettingsScreen(Screen parent, Tab tab) {
        super(parent, Minecraft.getInstance().options, Component.translatable("ntmgunfeel.settings.title"));
        this.tab = tab;
        this.side = side(Minecraft.getInstance());
    }

    private static Side side(Minecraft mc) {
        if (mc.player == null || mc.hasSingleplayerServer()) return Side.OWN;
        //? if >=26 {
        return mc.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) ? Side.OPERATOR : Side.GUEST;
        //?} else {
        /*return mc.player.hasPermissions(2) ? Side.OPERATOR : Side.GUEST;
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
        if (tab == Tab.SERVER) text(Component.translatable("ntmgunfeel.settings.side." + side.name().toLowerCase(Locale.ROOT)));
        List<AbstractWidget> row = new ArrayList<>();
        String group = null;
        for (Setting s : SettingsTable.onScreen(store().table())) {
            //? if >=26 {
            // the guns are not in this version yet
            if (s.id.equals("moreGuns")) continue;
            //?}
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

    private SettingsStore store() {
        return tab == Tab.PLAYER ? GameSettings.PLAYER : GameSettings.SERVER;
    }

    private AbstractWidget widget(Setting s) {
        String now = value(s);
        AbstractWidget w = s.kind == Setting.Kind.NUMBER || s.slider ? new Slider(s, now) : button(s, now);
        w.setTooltip(Tooltip.create(Component.translatable(s.aboutKey()).append("\n").append(Component.translatable("ntmgunfeel.settings.default", word(s, s.def)))));
        w.active = tab == Tab.PLAYER || side != Side.GUEST;
        return w;
    }

    private Button button(Setting s, String now) {
        int[] at = {s.values.indexOf(now)};
        return Button.builder(label(s, now), b -> {
            at[0] = (at[0] + 1) % s.values.size();
            String v = s.values.get(at[0]);
            b.setMessage(label(s, v));
            change(s, v);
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
            moved.put(setting, v);
            rest = 0;
        }
    }

    // ---- the values

    private String value(Setting s) {
        if (tab == Tab.PLAYER || side == Side.OWN) return store().get(s);
        ServerSettings.Snapshot remote = ServerSettings.remote();
        String v = remote == null ? null : s.parse(remote.server().get(ReaimTimes.SETTING + s.id));
        return v == null ? s.def : v;
    }

    private void change(Setting s, String value) {
        if (tab == Tab.SERVER && side != Side.OWN) {
            if (side == Side.GUEST || Minecraft.getInstance().getConnection() == null) return;
            //? if >=26 {
            ClientPacketDistributor.sendToServer(new SettingChangePayload(s.id, value));
            //?} else {
            /*net.neoforged.neoforge.network.PacketDistributor.sendToServer(new SettingChangePayload(s.id, value));
            *///?}
            return;
        }
        try {
            // the quality has more to it than its word in the file
            if (s.id.equals("quality")) Quality.choose(Quality.of(value));
            else store().set(s, value);
        } catch (java.io.IOException | RuntimeException e) {
            // it counts till the game ends all the same
            ModLog.LOGGER.warn("Could not write {}", store().name, e);
            var player = Minecraft.getInstance().player;
            if (player != null) player.sendSystemMessage(SettingsServer.line(new SettingsProblem(SettingsProblem.Kind.FILE, store().name, 0, s.id, String.valueOf(e), "", "")));
        }
        Config.soon();
    }

    private void write() {
        for (Map.Entry<Setting, String> e : moved.entrySet()) change(e.getKey(), e.getValue());
        moved.clear();
    }

    @Override
    public void tick() {
        super.tick();
        if (!moved.isEmpty() && ++rest >= 5) write();
    }

    @Override
    public void removed() {
        write();
        super.removed();
    }
}
