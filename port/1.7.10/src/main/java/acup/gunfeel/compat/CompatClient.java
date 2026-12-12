package acup.gunfeel.compat;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;

import acup.gunfeel.GameDirs;
import acup.gunfeel.GunFeel;
import acup.gunfeel.TestLog;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Client side of Compat (26.2: CompatClient): the warning on the title screen when NTM is not a tested version (once a
 * launch, unless hidden for that NTM version in config/ntm-gunfeel-compat.properties), the server's NTM version in chat
 * when it differs (HelloPayload), and /gunfeel status.
 */
public final class CompatClient {
    private static final String FILE = "ntm-gunfeel-compat.properties", HIDE = "hideWarningFor";
    private static boolean shown;
    private static volatile @Nullable HelloPayload server;

    private CompatClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new CompatClient());
    }

    @SubscribeEvent
    public void open(GuiOpenEvent e) {
        if (shown || !(e.gui instanceof GuiMainMenu) || Compat.inRange()) return;
        shown = true;
        if (Compat.hbmVersion().equals(hidden())) return;
        e.gui = new Warning(e.gui);
    }

    // ---------------------------------------------------------------- the warning

    // 1.7.10's yes-no screen has no room for a long message: a screen of its own, the lines wrapped
    static final class Warning extends GuiScreen {
        private final GuiScreen next;
        private List<String> title = new ArrayList<>(), lines = new ArrayList<>();

        Warning(GuiScreen next) {
            this.next = next;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void initGui() {
            buttonList.clear();
            buttonList.add(new GuiButton(0, width / 2 - 155, height / 6 + 120, 150, 20, I18n.format("ntmgunfeel.compat.continue")));
            buttonList.add(new GuiButton(1, width / 2 + 5, height / 6 + 120, 150, 20, I18n.format("ntmgunfeel.compat.hide")));
            // the font measures the bold letters as drawn and carries the colour on to the next line
            title = fontRendererObj.listFormattedStringToWidth(EnumChatFormatting.RED.toString() + EnumChatFormatting.BOLD
                    + I18n.format("ntmgunfeel.compat.title", Compat.hbmVersion(), CompatRange.lastSupported(Compat.tested())), width - 50);
            lines = new ArrayList<>();
            for (String l : message()) lines.addAll(fontRendererObj.listFormattedStringToWidth(l, width - 50));
        }

        @Override
        protected void actionPerformed(GuiButton b) {
            if (b.id == 1) hide(Compat.hbmVersion());
            mc.displayGuiScreen(next);
        }

        // Esc is "continue", not "do not show again"
        @Override
        protected void keyTyped(char c, int key) {
            if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(next);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partial) {
            drawDefaultBackground();
            int y = draw(lines, draw(title, 30) + 8);
            // a long list of systems: the buttons under it
            for (Object b : buttonList) ((GuiButton) b).yPosition = Math.min(height - 24, Math.max(height / 6 + 120, y + 8));
            super.drawScreen(mouseX, mouseY, partial);
        }

        private int draw(List<String> text, int y) {
            for (String l : text) {
                drawCenteredString(fontRendererObj, l, width / 2, y, 0xFFFFFF);
                y += fontRendererObj.FONT_HEIGHT + 1;
            }
            return y;
        }
    }

    static List<String> message() {
        List<String> out = new ArrayList<>();
        Map<Feature, String> off = Compat.off();
        if (off.isEmpty()) {
            out.add(I18n.format("ntmgunfeel.compat.all_on"));
            return out;
        }
        out.add(I18n.format("ntmgunfeel.compat.off"));
        for (Feature f : off.keySet()) out.add("\u2022 " + I18n.format(f.langKey()));
        return out;
    }

    private static Path file() {
        return GameDirs.get().config().resolve(FILE);
    }

    static String hidden() {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            return "";
        }
        return p.getProperty(HIDE, "").trim();
    }

    static void hide(String version) {
        Properties p = new Properties();
        p.setProperty(HIDE, version);
        try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
            p.store(w, "NTM Reimagined Arms: the untested NTM version the warning is not shown for");
        } catch (IOException e) {
            GunFeel.LOGGER.warn("Could not save {}", FILE, e);
        }
    }

    // ---------------------------------------------------------------- the server's versions

    public static void hello(HelloPayload p) {
        server = p;
        HelloPayload ours = HelloPayload.ours();
        if (TestLog.client) TestLog.c(-1, "hello", "serverMod", p.mod(), "serverNtm", p.hbm(), "mod", ours.mod(), "ntm", ours.hbm(),
                "sameMod", p.mod().equals(ours.mod()), "sameNtm", p.hbm().equals(ours.hbm()));
        var player = Minecraft.getMinecraft().thePlayer;
        if (player == null || p.hbm().equals(ours.hbm())) return;
        var text = new ChatComponentTranslation("ntmgunfeel.compat.server_hbm", p.hbm(), ours.hbm());
        text.getChatStyle().setColor(EnumChatFormatting.GOLD);
        player.addChatMessage(text);
    }

    /** the server's versions as last said; null: not connected */
    public static @Nullable HelloPayload serverHello() {
        return server;
    }

    public static void leave() {
        server = null;
    }

    // ---------------------------------------------------------------- /gunfeel status (GripCommand)

    public static void status(ICommandSender to) {
        to.addChatMessage(new ChatComponentTranslation("ntmgunfeel.status.versions", Compat.modVersion(), Compat.hbmVersion()));
        boolean fits = Compat.inRange();
        to.addChatMessage(coloured(new ChatComponentTranslation(fits ? "ntmgunfeel.status.tested" : "ntmgunfeel.status.untested", Compat.tested()),
                fits ? EnumChatFormatting.GREEN : EnumChatFormatting.RED));
        HelloPayload srv = server;
        if (srv != null) to.addChatMessage(new ChatComponentTranslation("ntmgunfeel.status.server", srv.mod(), srv.hbm()));
        Map<String, String> skipped = Compat.skipped();
        to.addChatMessage(new ChatComponentTranslation("ntmgunfeel.status.skipped", skipped.size()));
        skipped.forEach((m, why) -> to.addChatMessage(coloured(new ChatComponentText("  " + m + ": " + why), EnumChatFormatting.GRAY)));
        Map<Feature, String> off = Compat.off();
        to.addChatMessage(new ChatComponentTranslation("ntmgunfeel.status.off", off.size()));
        off.forEach((f, why) -> to.addChatMessage(coloured(new ChatComponentText("  ").appendSibling(new ChatComponentTranslation(f.langKey()))
                .appendText(": " + why), EnumChatFormatting.GRAY)));
    }

    private static IChatComponent coloured(IChatComponent text, EnumChatFormatting colour) {
        text.getChatStyle().setColor(colour);
        return text;
    }
}
