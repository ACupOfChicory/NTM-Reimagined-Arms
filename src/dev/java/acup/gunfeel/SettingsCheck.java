package acup.gunfeel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

// The server's settings for the players (ServerSettings), checked on a real dedicated server without a client (a dev
// run only: ./gradlew runCheckSettings -PnoAssets). -Dntmgunfeel.checkSettings=<file>: once the mods and the tags are
// loaded, before any world, this game plays both sides. As the server it writes its files and packs the payload,
// which goes through the network codec. As a player on another game's server it then has other files of its own,
// takes the payload and asks the rules about real blocks; then it leaves the server and asks again. One line per check
// goes to the file, and the server stops (exit 1 if a check failed). Without the property nothing is registered.
// Not covered (needs a real client): the payload going over the network, that single player and a LAN host leave it
// alone, and that leaving the server drops it (ServerSettingsClient).
public final class SettingsCheck {
    public static final String PROPERTY = "ntmgunfeel.checkSettings";

    private SettingsCheck() {
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> {
            List<String> out = new ArrayList<>();
            int code;
            try {
                code = run(out) ? 0 : 1;
            } catch (Throwable t) {
                out.add("FAIL crashed: " + t);
                for (StackTraceElement s : t.getStackTrace()) out.add("    at " + s);
                code = 1;
            }
            try {
                Path f = Path.of(file);
                Files.createDirectories(f.getParent());
                Files.write(f, out, StandardCharsets.UTF_8);
            } catch (Exception ex) {
                ex.printStackTrace();
                code = 1;
            }
            out.forEach(System.out::println);
            Runtime.getRuntime().halt(code);
        });
    }

    private static List<String> lines;
    private static boolean ok;

    private static void check(String name, Object want, Object got) {
        boolean pass = Objects.equals(want, got);
        ok &= pass;
        lines.add((pass ? "OK   " : "FAIL ") + name + (pass ? "" : ": want " + want + ", got " + got));
    }

    // the server's files and the player's differ in every line the check looks at
    static final String SERVER_RULES = """
            path minecraft:oak_fence through
            break minecraft:bookshelf instant
            path minecraft:oak_planks model
            hole minecraft:iron_bars plain
            """;
    static final String PLAYER_RULES = """
            path minecraft:oak_fence hitbox
            break minecraft:bookshelf never
            hole minecraft:iron_bars glass
            """;

    private static boolean run(List<String> out) throws Exception {
        lines = out;
        ok = true;
        Path dir = FMLPaths.CONFIGDIR.get();
        Path rules = dir.resolve(BulletRules.FILE), server = dir.resolve(ReaimTimes.FILE), guns = dir.resolve(BalanceGuns.FILE);
        net.minecraft.world.item.Item henry = com.hbm.items.ModItems.GUN_HENRY.get(), heretic = com.hbm.items.ModItems.GUN_AUTOSHOTGUN_HERETIC.get();
        var express = com.hbm.items.weapon.sedna.factory.XFactory44.m44_express;
        BlockState fence = Blocks.OAK_FENCE.defaultBlockState(), shelf = Blocks.BOOKSHELF.defaultBlockState();
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState(), bars = Blocks.IRON_BARS.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();

        // ---- the server: its files, a shape its own client made (a LAN host), the payload
        Files.writeString(rules, SERVER_RULES);
        // an old reaim key (once set with /gunaim): the time is the mod's now, not read from the file
        Files.writeString(server, "bulletSpeed = 2.5\ncameraScaleMin = 0.4\nbalance = ntm\nhbm\\:gun_double_barrel.reaimInspect = 2.0\nhbm\\:gun_maresleg.reaimReload = 1.5\n");
        long[] cells = new long[65];
        for (int i = 0; i < 64; i += 3) cells[i] = 0x0F0F0F0F0F0F0F0FL;
        PassableClip.putShapes(Map.of("minecraft:oak_planks", cells));
        // the balance's gun table of the server's own: Henry with .44 express x3.33, Heretic's pause 7
        Files.writeString(guns, "henry\tm44_express\t3.33\t0\t0\t2\nautoshotgun_heretic\t*\t0.2\t0\t0\t5\tdelay=7\n");
        Thread.sleep(2100); // the files are looked at once a second, the gun table every two
        BulletRules.reloadNow(); // the rules' file is looked at by the game's ticks, and none goes by here
        check("server: its own path rule", "through", BulletRules.path(fence));
        check("server: its own bulletSpeed", 2.5F, ReaimTimes.number("bulletSpeed", 1.6F));
        check("server: a reaim time is the mod's, not the file's", 0.6F, ReaimTimes.seconds("hbm:gun_double_barrel", "inspect"));
        check("server: the reload reaim time is the mod's", 0.3F, ReaimTimes.seconds("hbm:gun_maresleg", "reload"));
        check("server: its own gun table (Henry .44 express)", 3.33F, BalanceGuns.pair(henry, express).mult());

        ServerSettingsPayload sent = new ServerSettingsPayload(ServerSettingsPack.FILES.current());
        ByteBuf buf = Unpooled.buffer();
        ServerSettingsPayload.CODEC.encode(buf, sent);
        ServerSettingsPayload got = ServerSettingsPayload.CODEC.decode(buf);
        check("codec: every byte back", java.util.Arrays.toString(sent.data()), java.util.Arrays.toString(got.data()));
        check("codec: nothing left over", 0, buf.readableBytes());
        lines.add("     payload " + sent.data().length + " bytes");
        ServerSettings.Snapshot s = ServerSettings.decode(got.data());
        check("payload: the rules file", SERVER_RULES, s.bullets());
        check("payload: bulletSpeed", "2.5", s.server().get("bulletSpeed"));
        check("payload: cameraScaleMin", "0.4", s.server().get("cameraScaleMin"));
        check("payload: the made shape", ShapeCells.pack(cells), s.shapes().get("minecraft:oak_planks"));
        check("payload: no shape the jar has", false, s.shapes().keySet().stream().anyMatch(k -> k.startsWith("~fence[")));
        check("payload: the gun table file", Files.readString(guns), s.guns());

        // the rules saved in an old Windows encoding: the ones that can be read count and go out with the rest
        Files.write(rules, ("# Правила сервера\n" + SERVER_RULES + "break minecraft:лёд instant\n").getBytes(java.nio.charset.Charset.forName("windows-1251")));
        BulletRules.reloadNow();
        check("server, rules in Windows-1251: its own path rule", "through", BulletRules.path(fence));
        ServerSettings.Snapshot old = ServerSettings.decode(ServerSettingsPack.FILES.current());
        check("payload, rules in Windows-1251: every rule that can be read", SERVER_RULES.strip(), old.bullets().strip());
        check("payload, rules in Windows-1251: bulletSpeed", "2.5", old.server().get("bulletSpeed"));

        // ---- the player, on another game's server: files of its own, then the server's settings
        Files.writeString(rules, PLAYER_RULES);
        Files.writeString(server, "bulletSpeed = 1.0\n");
        Files.writeString(guns, "henry\tm44_express\t0.5\t0\t0\t2\n");
        Thread.sleep(2100);
        BulletRules.reloadNow(); // the rules' file is looked at by the game's ticks, and none goes by here
        check("files changed: packed anew", false, ServerSettingsPack.FILES.current() == sent.data());
        ServerSettings.useRemote(s);
        check("remote: path is the server's", "through", BulletRules.path(fence));
        check("remote: through is the server's", true, BulletRules.through(fence));
        check("remote: break is the server's (instant)", 1, mode(shelf));
        check("remote: the server's model rule", "model", BulletRules.path(planks));
        check("remote: the server's shape", ShapeCells.pack(cells), packed(PassableClip.shape(planks)));
        check("remote: hole is the player's", "glass", BulletRules.hole(bars)[0]);
        check("remote: material still the mod's", Materials.Material.GLASS, BulletRules.material(Blocks.GLASS.defaultBlockState()).material());
        check("remote: a fence's cells still the jar's", true, PassableClip.byKey(PassableClip.familyKey("fence", Map.of())) != null);
        check("remote: bulletSpeed is the server's", 2.5F, ReaimTimes.number("bulletSpeed", 1.6F));
        check("remote: cameraScaleMin is the server's", 0.4F, ReaimTimes.number("cameraScaleMin", 0F));
        check("remote: the server's balance = ntm, no recoil share of FAU", 1F, ReaimTimes.number("powerArmorRecoil.fau", 0.4F));
        check("remote: a reaim time is the mod's, not the server's", 0.6F, ReaimTimes.seconds("hbm:gun_double_barrel", "inspect"));
        check("remote: the reload reaim time is the mod's", 0.3F, ReaimTimes.seconds("hbm:gun_maresleg", "reload"));
        check("remote: the server's gun table, not the player's file", 3.33F, BalanceGuns.pair(henry, express).mult());
        check("remote: the server's gun line (Heretic's pause)", 7, BalanceGuns.table().guns().get("autoshotgun_heretic").delay());
        check("remote: the server's mult on Heretic", 0.2F, BalanceGuns.pair(heretic, com.hbm.items.weapon.sedna.factory.XFactory10ga.g10_du).mult());
        // a shape this client makes meanwhile waits: the server goes by its own
        PassableClip.putShapes(Map.of("minecraft:dirt", cells));
        check("remote: a shape made now is not used", null, packed(PassableClip.shape(dirt)));

        // ---- the player leaves: its own files again
        ServerSettings.useRemote(null);
        Thread.sleep(2100);
        check("left: path is the player's", "hitbox", BulletRules.path(fence));
        check("left: through is the player's", false, BulletRules.through(fence));
        check("left: break is the player's (never: no rule)", null, mode(shelf));
        check("left: no model rule", null, BulletRules.path(planks));
        check("left: hole is the player's", "glass", BulletRules.hole(bars)[0]);
        check("left: bulletSpeed is the player's", 1.0F, ReaimTimes.number("bulletSpeed", 1.6F));
        check("left: cameraScaleMin from the jar", 0F, ReaimTimes.number("cameraScaleMin", 0F));
        check("left: FAU's recoil share from the jar", 0.4F, ReaimTimes.number("powerArmorRecoil.fau", 1F));
        check("left: the shape made meanwhile is used", ShapeCells.pack(cells), packed(PassableClip.shape(dirt)));
        check("left: the player's gun table", 0.5F, BalanceGuns.pair(henry, express).mult());
        check("left: no Heretic line in the player's table", null, BalanceGuns.table().guns().get("autoshotgun_heretic"));
        Files.deleteIfExists(guns);
        lines.add(ok ? "ALL OK" : "SOME FAILED");
        return ok;
    }

    private static Object mode(BlockState state) {
        BulletRuleText.Break b = BulletRules.breakRule(state);
        return b == null ? null : b.mode();
    }

    private static Object packed(long[] bits) {
        return bits == null ? null : ShapeCells.pack(bits);
    }
}
