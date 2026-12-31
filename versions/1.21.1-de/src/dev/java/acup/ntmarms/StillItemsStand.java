package acup.ntmarms;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * runCheckClient -PstillItems=<dir>: nothing in the inventory flickers. A player's own inventory is filled with NTM's
 * things, page after page, JEI's list of them beside it when JEI is there, and every frame is compared with the one
 * before, point by point. What moves by itself moves without KeptParts too: each page is looked at without them first,
 * for two seconds (a texture may change once a second), and what changed then is left out. A page that changes with them
 * is looked at once more, ten seconds without them: NTM's doors go through their colours slowly. The two ways' pictures
 * are compared as well.
 */
final class StillItemsStand {
    private static final String DIR = System.getProperty("ntmarms.stillItems", "");
    static final boolean ENABLED = !DIR.isBlank();
    static final long TIMEOUT = 1_500_000_000_000L;
    private static final int FRAMES = Integer.getInteger("ntmarms.stillItemsFrames", 60), SETTLE = 8, SLOTS = 36;
    // a colour's step that is seen, the most points of a page the two ways may draw differently
    private static final int STEP = 6, OTHER = 24;
    // what JEI's list takes at the right, in the window's points
    private static final int JEI = 170;
    private static final BlockPos O = new BlockPos(8, 100, 8);

    private static final List<List<Item>> PAGES = new ArrayList<>();
    private static final List<String> ROWS = new ArrayList<>(List.of("page\tparts\tframes\tchanged_frames\tchanged_points\tworst_frame\tother_picture\tfirst_items"));
    private static int page = -1, frame, width, height, badPages, shots;
    private static boolean parts, again;
    private static byte[] last, first, plain;
    private static boolean[] own;
    private static int changedFrames, changedPoints, worst;
    // seen: the points that changed; looked: those looked at
    private static boolean[] seen, looked;
    private static ByteBuffer read;
    // the slowest change of a thing's own that is waited for
    private static final long OWN = 2_000_000_000L, OWN_AGAIN = 10_000_000_000L;
    private static long began, pageBegan;

    private StillItemsStand() {
    }

    // the mouse is over none of its slots: no hint hides the others
    private static final class Slots extends InventoryScreen {
        Slots(Minecraft mc) {
            super(mc.player);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float part) {
            super.render(g, 0, 0, part);
        }
    }

    static void start() throws Exception {
        Files.createDirectories(Path.of(DIR));
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            var p = server.getPlayerList().getPlayers().getFirst();
            ServerLevel level = p.serverLevel();
            for (int x = -2; x <= 2; x++) for (int y = -1; y <= 3; y++) for (int z = -2; z <= 2; z++)
                level.setBlock(O.offset(x, y, z), (Math.abs(x) == 2 || Math.abs(z) == 2 || y == -1 || y == 3 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
            for (String c : new String[] { "time set noon", "weather clear", "difficulty peaceful", "gamerule doDaylightCycle false" })
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(level, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, Set.of(), 0F, 0F);
        }).join();
        List<Item> guns = new ArrayList<>(), blocks = new ArrayList<>(), rest = new ArrayList<>();
        for (Item i : BuiltInRegistries.ITEM) {
            String mod = BuiltInRegistries.ITEM.getKey(i).getNamespace();
            if (!mod.equals("hbm") && !mod.equals("ntmarms")) continue;
            (i instanceof ItemGunBaseNT ? guns : i instanceof BlockItem ? blocks : rest).add(i);
        }
        for (List<Item> kind : List.of(guns, blocks, rest))
            for (int from = 0; from < kind.size(); from += SLOTS) PAGES.add(kind.subList(from, Math.min(from + SLOTS, kind.size())));
        String only = System.getProperty("ntmarms.stillItemsPages", "");
        if (only.contains(",")) {
            var some = Arrays.stream(only.split(",")).map(n -> PAGES.get(Integer.parseInt(n))).toList();
            PAGES.clear();
            PAGES.addAll(some);
        } else if (!only.isBlank()) PAGES.subList(Math.min(PAGES.size(), Integer.parseInt(only)), PAGES.size()).clear();
        NtmArms.LOGGER.info("[still] guns {}, blocks {}, others {}: {} pages", guns.size(), blocks.size(), rest.size(), PAGES.size());
        began = System.nanoTime();
    }

    // JEI's list shows NTM's things alone
    private static boolean jei() {
        try {
            Object runtime = Class.forName("mezz.jei.common.Internal").getMethod("getJeiRuntime").invoke(null);
            Object filter = Class.forName("mezz.jei.api.runtime.IJeiRuntime").getMethod("getIngredientFilter").invoke(runtime);
            Class.forName("mezz.jei.api.runtime.IIngredientFilter").getMethod("setFilterText", String.class).invoke(filter, "@hbm");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void frame() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        // the world drawn, the player on the ground
        if (System.nanoTime() - began < 5_000_000_000L) return;
        if (page < 0) {
            mc.gui.getChat().clearMessages(true);
            mc.setScreen(new Slots(mc));
            ClientSmoke.check(true, "JEI " + (jei() ? "есть" : "нет"));
            page = 0;
            fill(mc);
            began = System.nanoTime() - 2_000_000_000L;
            return;
        }
        if (frame++ < SETTLE) return;
        look(mc);
        if (frame < SETTLE + FRAMES || !parts && System.nanoTime() - pageBegan < (again ? OWN_AGAIN : OWN)) return;
        result();
        if (!parts) {
            plain = first;
            if (again) for (int i = 0; i < own.length; i++) seen[i] |= own[i];
            own = seen;
            parts = true;
        } else if (changedFrames > 0 && !again) {
            parts = false;
            again = true;
        } else {
            parts = again = false;
            page++;
            if (page == PAGES.size()) {
                Files.write(Path.of(DIR, "still.tsv"), ROWS);
                ClientSmoke.check(badPages == 0, "страниц, где предмет моргает: " + badPages + " из " + page);
                ClientSmoke.finish();
                return;
            }
        }
        fill(mc);
    }

    private static void fill(Minecraft mc) {
        KeptParts.on = parts;
        List<Item> things = PAGES.get(page);
        for (int i = 0; i < SLOTS; i++) mc.player.getInventory().setItem(i, i < things.size() ? StandNtm.bound(new ItemStack(things.get(i))) : ItemStack.EMPTY);
        frame = changedFrames = changedPoints = worst = 0;
        last = first = null;
        pageBegan = System.nanoTime();
        seen = null;
    }

    // the picture of the frame before this one, its slots and all to the right of the window: the player's figure breathes
    private static void look(Minecraft mc) {
        var target = mc.getMainRenderTarget();
        width = target.width;
        height = target.height;
        if (read == null) read = MemoryUtil.memAlloc(width * height * 4);
        target.bindRead();
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, read);
        target.unbindRead();
        byte[] now = new byte[width * height * 4];
        read.get(0, now);
        if (seen == null) seen = new boolean[width * height];
        if (last == null) first = now;
        else {
            int points = 0;
            var screen = (InventoryScreen) mc.screen;
            int s = (int) mc.getWindow().getGuiScale(), left = screen.getGuiLeft() * s, right = (screen.getGuiLeft() + screen.getXSize()) * s;
            int slots = height - (screen.getGuiTop() + 83) * s;
            if (looked == null) {
                looked = new boolean[width * height];
                for (int y = 0; y < height; y++) for (int x = left; x < width; x++)
                    looked[y * width + x] = !(x < right ? y > slots || y < slots - 83 * s && y > 24 * s : x < width - JEI * s);
            }
            if (!Arrays.equals(now, last)) for (int y = 0; y < height; y++) for (int x = left; x < width; x++) {
                if (!looked[y * width + x]) continue;
                int a = (y * width + x) * 4;
                if (!differs(now, last, a, STEP)) continue;
                if (parts && near(x, y)) continue;
                seen[y * width + x] = true;
                points++;
            }
            if (points > 0) {
                changedFrames++;
                changedPoints += points;
                if (parts && points > worst && shots < 40) {
                    shots++;
                    String name = "page" + page + (parts ? "-card" : "-plain") + "-frame" + frame;
                    picture(name + "-before", last);
                    picture(name + "-after", now);
                }
                worst = Math.max(worst, points);
            }
        }
        last = now;
    }

    private static boolean differs(byte[] a, byte[] b, int at, int step) {
        for (int k = 0; k < 3; k++) if (Math.abs((a[at + k] & 255) - (b[at + k] & 255)) > step) return true;
        return false;
    }

    // what changed by itself, or a point beside it
    private static boolean near(int x, int y) {
        for (int j = Math.max(0, y - 3); j <= Math.min(height - 1, y + 3); j++)
            for (int i = Math.max(0, x - 3); i <= Math.min(width - 1, x + 3); i++) if (own[j * width + i]) return true;
        return false;
    }

    private static void result() {
        int other = 0;
        if (parts) for (int i = 0; i < width * height; i++) if (looked[i] && !own[i] && !seen[i] && differs(plain, first, i * 4, OTHER)) other++;
        if (other > 50) {
            picture("page" + page + "-ways-plain", plain);
            picture("page" + page + "-ways-card", first);
        }
        List<String> names = PAGES.get(page).stream().limit(3).map(i -> BuiltInRegistries.ITEM.getKey(i).getPath()).toList();
        ROWS.add(page + "\t" + parts + "\t" + (frame - SETTLE) + "\t" + changedFrames + "\t" + changedPoints + "\t" + worst + "\t" + other + "\t" + names);
        map("page" + page + (parts ? "-card" : "-plain") + "-map");
        if (parts && changedFrames > 0) {
            if (!again) NtmArms.LOGGER.info("[still] page {} again", page);
            var where = new java.util.TreeSet<String>();
            int s = (int) Minecraft.getInstance().getWindow().getGuiScale();
            var screen = (InventoryScreen) Minecraft.getInstance().screen;
            for (int i = 0; i < seen.length; i++) if (seen[i]) {
                int x = i % width / s - screen.getGuiLeft(), y = (height - 1 - i / width) / s - screen.getGuiTop();
                var slot = screen.getMenu().slots.stream().filter(q -> x >= q.x && x < q.x + 16 && y >= q.y && y < q.y + 16).findFirst();
                where.add(slot.map(q -> BuiltInRegistries.ITEM.getKey(q.getItem().getItem()).getPath()).orElse("outside"));
            }
            NtmArms.LOGGER.info("[still] page {}: {}", page, where);
            if (again) badPages++;
            NtmArms.LOGGER.info("[still] page {}: {} frames of {} changed, at most {} points", page, changedFrames, FRAMES, worst);
        }
    }

    private static void map(String name) {
        if (changedFrames == 0) return;
        byte[] white = new byte[width * height * 4];
        for (int i = 0; i < seen.length; i++) if (seen[i]) Arrays.fill(white, i * 4, i * 4 + 4, (byte) 255);
        picture(name, white);
    }

    private static void picture(String name, byte[] rgba) {
        try (NativeImage image = new NativeImage(width, height, false)) {
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int a = ((height - 1 - y) * width + x) * 4;
                image.setPixelRGBA(x, y, 0xFF000000 | (rgba[a + 2] & 255) << 16 | (rgba[a + 1] & 255) << 8 | rgba[a] & 255);
            }
            image.writeToFile(Path.of(DIR, name + ".png"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
