package acup.ntmarms;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 1.21.1's client of the stands (runCheckClient of this node): opens the world, hands each frame to the stand its run
 * asked for, writes the report and stops the game. The names the stands call (check, finish) are 26.2's ClientSmoke's;
 * its smoke check itself is not here. Without -Dntmarms.checkClient it registers nothing.
 */
public final class ClientSmoke {
    private static final String FILE = System.getProperty("ntmarms.checkClient");
    private static final boolean ENABLED = FILE != null && !FILE.isBlank();
    private static final String WORLD = "ntmarms-smoke";
    private static final List<String> REPORT = new ArrayList<>();
    private static final long START = System.nanoTime();

    private interface Step {
        void run() throws Exception;
    }

    /** A stand: whether its run asked for it, its start in the open world, its frame, the whole run's limit. */
    private record Stand(boolean asked, Step start, Step frame, java.util.function.LongSupplier timeoutNanos) {
    }

    private static Stand stand;
    private static int phase;
    private static boolean passed = true, finished;

    private ClientSmoke() {
    }

    // the stands of this node, the first that was asked for runs
    private static Stand pick() {
        for (Stand s : List.of(
                new Stand(TraceScenario.enabled(), TraceScenario::start, TraceScenario::frame, TraceScenario::timeout),
                new Stand(FrameStand.ENABLED, FrameStand::start, FrameStand::frame, () -> FrameStand.TIMEOUT),
                new Stand(Gl54CaseStand.ENABLED, Gl54CaseStand::start, Gl54CaseStand::frame, () -> Gl54CaseStand.TIMEOUT),
                new Stand(HonestStand.ON, HonestStand::start, HonestStand::frame, () -> HonestStand.TIMEOUT),
                new Stand(RubberStand.ON, RubberStand::start, RubberStand::frame, () -> RubberStand.TIMEOUT),
                new Stand(SkinLayerStand.ON, SkinLayerStand::start, SkinLayerStand::frame, () -> SkinLayerStand.TIMEOUT),
                new Stand(WornHitStand.ON, WornHitStand::start, WornHitStand::frame, () -> WornHitStand.TIMEOUT),
                new Stand(StillItemsStand.ENABLED, StillItemsStand::start, StillItemsStand::frame, () -> StillItemsStand.TIMEOUT),
                new Stand(FragStand.ENABLED, FragStand::start, FragStand::frame, () -> 900_000_000_000L),
                new Stand(UniversalBagStand.ENABLED, UniversalBagStand::start, UniversalBagStand::frame, () -> UniversalBagStand.TIMEOUT),
                new Stand(HeldKeysStand.ENABLED, HeldKeysStand::start, HeldKeysStand::frame, () -> 900_000_000_000L),
                new Stand(SettingsStand.ENABLED, SettingsStand::start, SettingsStand::frame, () -> SettingsStand.TIMEOUT)))
            if (s.asked) return s;
        return null;
    }

    static void init() {
        if (!ENABLED) return;
        stand = pick();
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> frame());
    }

    private static void frame() {
        if (finished) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stand == null) {
                check(false, "запуск не назвал стенда");
                finish();
                return;
            }
            if (System.nanoTime() - START > stand.timeoutNanos.getAsLong()) {
                check(false, "таймаут клиента; экран=" + mc.screen);
                finish();
                return;
            }
            // warnings about other mods hold the title screen back; errors of loading end the run
            if (phase == 0 && mc.screen != null && mc.screen.getClass().getName().equals("net.neoforged.neoforge.client.gui.LoadingErrorScreen")) {
                var errors = mc.screen.getClass().getDeclaredField("modLoadErrors");
                errors.setAccessible(true);
                check(((List<?>) errors.get(mc.screen)).isEmpty(), "моды загрузились без ошибок");
                if (passed) mc.setScreen(new TitleScreen());
                else finish();
                return;
            }
            if (phase == 0 && mc.screen instanceof TitleScreen) {
                phase = 1;
                mc.options.pauseOnLostFocus = false;
                open(mc);
            } else if (phase == 1 && mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && TraceScenario.ready()) {
                phase = 2;
                mc.setScreen(null);
                stand.start.run();
            } else if (phase == 2) {
                stand.frame.run();
            }
        } catch (Throwable t) {
            check(false, "исключение: " + t);
            NtmArms.LOGGER.error("[clientcheck]", t);
            finish();
        }
    }

    // the world of the runs before, or a new flat one: the stands build their scenes in the air above it
    private static void open(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> {
                check(false, "мир не открыт");
                finish();
            });
            return;
        }
        mc.createWorldOpenFlows().createFreshLevel(WORLD,
                new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(0L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    static void check(boolean success, String text) {
        passed &= success;
        String line = (success ? "PASS " : "FAIL ") + text;
        REPORT.add(line);
        NtmArms.LOGGER.info("[clientcheck] {}", line);
    }

    static void finish() {
        if (finished) return;
        finished = true;
        REPORT.add(passed ? "PASS клиентская проверка" : "FAIL клиентская проверка");
        try {
            Path file = Path.of(FILE);
            Files.createDirectories(file.getParent());
            Files.write(file, REPORT);
        } catch (Exception e) {
            NtmArms.LOGGER.error("[clientcheck] запись отчёта", e);
        }
        ExitWatch.start();
        Minecraft.getInstance().stop();
    }
}
