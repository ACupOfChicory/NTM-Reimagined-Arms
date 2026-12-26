package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Настоящий клиент, отдельный мир и штатный обработчик выстрела NTM.
 * Без свойства JVM не регистрирует событий и не меняет часы игры. */
public final class ClientSmoke {
    private static final String FILE = System.getProperty("ntmgunfeel.checkClient");
    private static final boolean ENABLED = FILE != null && !FILE.isBlank();
    private static final List<String> REPORT = new ArrayList<>();
    private static final long START = System.nanoTime();
    private static volatile int phase;
    private static int frames, holdUntil, packets, zeroFrames, zeroExpired, traces, particles, holes;
    private static double held = Double.NaN, pausedClock;
    private static long since;
    private static long steadyFrom, steadyAt;
    private static int steadyFrames, steadySeconds, shotFrames;
    private static long screenLogAt;
    private static volatile boolean ready, pending, broken;
    private static volatile int remaining;
    private static int serverTick;
    private static boolean passed = true, unfit, finished;
    private static final boolean WEAPON_SWAY=Boolean.getBoolean("ntmgunfeel.weaponSwaySelfTest");
    private static WeaponSwayMath.Turn observedTurn;
    private static int suppressedLag;
    public static void weaponSway(WeaponSwayMath.Turn turn,float aiming) {
        if(ENABLED && WEAPON_SWAY)observedTurn=turn;
    }
    public static void weaponLag(float value) {
        if(ENABLED && WEAPON_SWAY && value==0)suppressedLag++;
    }
    static final boolean ARM_SCREEN=Boolean.getBoolean("ntmgunfeel.armScreenSelfTest");
    // TEMPORARY with the owner's F10 (11-21): the stream's tuning screen in a world (FireTuneCheck)
    static final boolean FIRE_TUNE=Boolean.getBoolean("ntmgunfeel.fireTuneSelfTest");
    // the editors, the dev runs' only (EditorsCheck)
    static final boolean EDITORS=Boolean.getBoolean("ntmgunfeel.editorsSelfTest");
    // the branch each hand was last drawn with (Arms), for ArmScreenCheck
    static final String[] drawnBranch=new String[2];
    static void armBranch(boolean right,String branch) {
        if(ENABLED && ARM_SCREEN) drawnBranch[right?0:1]=branch;
    }

    private ClientSmoke() {}

    public static void init() {
        if (!ENABLED) return;
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> frame());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> {
            if (phase == 57) ParticleStand.frameEnd();
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick());
    }

    static void packet() {
        if (!ENABLED) return;
        if(HoleBenchMetrics.ENABLED) { HoleBenchMetrics.projectiles++; return; }
        packets++;
        held = Double.NaN;
        holdUntil = frames + 2;
    }

    static double flightTime(double real) {
        if (!ENABLED || frames > holdUntil || packets == 0) return real;
        if (Double.isNaN(held)) held = real;
        return held;
    }

    static void segment(double age, boolean expired) {
        if (ENABLED && age == 0) {
            zeroFrames++;
            if (expired) zeroExpired++;
        }
    }
    static void tracerDrawn(int count) { if (ENABLED) traces += count; }
    static void particleAdded() { if (ENABLED) particles++; }
    static void holeDrawn() { if (ENABLED) holes++; }
    static long particlesSeen() { return particles; }
    static long holesSeen() { return holes; }
    static long tracesSeen() { return traces; }
    // the mod's corner HUD drawn (Hud.render), for SpectatorStand
    static int hud;
    static void hudDrawn() { if (ENABLED) hud++; }

    private static void frame() {
        if (finished) return;
        frames++;
        Minecraft mc = Minecraft.getInstance();
        if(WEAPON_SWAY && phase>=30 && phase<=36 && mc.player!=null) {
            float pitch=phase==36?0:10,yaw=phase==36?0:phase==32||phase==34?-220:phase==33||phase==35?220:20;
            mc.player.setXRot(pitch);mc.player.xRotO=pitch;mc.player.xBobO=mc.player.xBob=0;
            mc.player.setYRot(yaw);mc.player.yRotO=yaw;mc.player.yBobO=mc.player.yBob=0;
            float aim=phase==31||phase==34||phase==35?1:0;NtmClient.setAim(aim,aim);
        }
        try {
            // warnings only (Sodium and Iris on a stand: their deprecated logoFile) are passed on every stand
            if(phase==0 && mc.gui.screen()!=null
                    && mc.gui.screen().getClass().getName().equals("net.neoforged.neoforge.client.gui.LoadingErrorScreen")) {
                var screen=mc.gui.screen();
                var errors=screen.getClass().getDeclaredField("modLoadErrors"); errors.setAccessible(true);
                if(!((List<?>)errors.get(screen)).isEmpty()) { check(false,"ошибки загрузки модов в тестовом клиенте"); finish(); return; }
                var next=screen.getClass().getDeclaredField("nextScreenTask"); next.setAccessible(true);
                GunFeel.LOGGER.info("[clientcheck] продолжаем после предупреждений NeoForge без ошибок загрузки");
                ((Runnable)next.get(screen)).run(); return;
            }
            if(phase==0 && mc.gui.screen() instanceof ConfirmScreen warning
                    && warning.getClass().getName().equals("acup.gunfeel.compat.CompatClient$Warning")) { passWarning(warning); return; }
            if(HoleBenchMetrics.ENABLED && phase<2 && System.currentTimeMillis()>screenLogAt) {
                screenLogAt=System.currentTimeMillis()+5000;
                GunFeel.LOGGER.info("[holebench] запуск phase={} screen={} world={}",phase,
                        mc.gui.screen()==null?"null":mc.gui.screen().getClass().getName(),mc.level!=null);
            }
            if (!MobSmoke.review() && System.nanoTime() - START > (ParticleStand.ENABLED?2_400_000_000_000L:LowAmmoStand.ENABLED?LowAmmoStand.TIMEOUT:UniversalBagStand.ENABLED?UniversalBagStand.TIMEOUT:SettingsStand.ENABLED || SettingsJoinStand.ENABLED?SettingsStand.TIMEOUT:GlassStand.ENABLED?GlassStand.timeout():TraceScenario.enabled()?TraceScenario.timeout():FrameStand.ENABLED?FrameStand.TIMEOUT:BotStand.SUIT_HITS || HonestStand.ON?3_600_000_000_000L:ShapesStand.ENABLED?ShapesStand.timeout():MobBenchMetrics.ENABLED || BotStand.ENABLED || FireStand.ENABLED || BlastStand.ENABLED || HoleBenchMetrics.ENABLED || HudShots.ENABLED || Gl54Stand.ENABLED || Gl54ReflexStand.ENABLED || FenceSeamCheck.ENABLED || FenceAirStand.ENABLED || WaterFxStand.ENABLED || SmokeCloudStand.ENABLED || HoleFrameStand.ENABLED || SmokeFrameStand.ENABLED || CasingFrameStand.ENABLED || ChemStand.ENABLED || WpStand.ENABLED || MiniNukeStand.ENABLED || GunWallStand.ENABLED || GasStand.ENABLED || FragStand.ENABLED || LevelLeakStand.ENABLED || HeldKeysStand.ENABLED || StingerStand.ENABLED || SpectatorStand.ENABLED || Gl54CaseStand.ENABLED?900_000_000_000L:GlassBackCheck.ENABLED?900_000_000_000L:MobSmoke.enabled() ? 3_600_000_000_000L : 180_000_000_000L)) {
                check(false, "таймаут клиента; экран=" + mc.gui.screen());
                finish();
                return;
            }
            if (phase == 0 && SettingsJoinStand.ENABLED && mc.gui.screen() instanceof TitleScreen) {
                phase = 95;
                mc.options.pauseOnLostFocus = false;
                SettingsJoinStand.start();
                return;
            }
            if (phase == 0 && mc.gui.screen() instanceof TitleScreen) {
                phase = 1;
                mc.options.pauseOnLostFocus = false;
                mc.createWorldOpenFlows().openWorld("gunfeel-smoke", () -> {
                    check(false, "мир не открыт");
                    finish();
                });
            } else if (phase == 1 && mc.level != null && mc.player != null && mc.getSingleplayerServer() != null) {
                if(HoleBenchMetrics.ENABLED) { phase=12; mc.gui.setScreen(null); HoleBenchmark.start(); return; }
                if(FireStand.ENABLED) { phase=75; mc.gui.setScreen(null); FireStand.start(); return; }
                if(BotStand.ENABLED) { phase=70; mc.gui.setScreen(null); BotStand.start(); return; }
                if(BlastStand.ENABLED) { phase=71; mc.gui.setScreen(null); if(BodyStand.ON) BodyStand.start(); else if(HonestStand.ON) HonestStand.start(); else if(SkinLayerStand.ON) SkinLayerStand.start(); else if(RubberStand.ON) RubberStand.start(); else BlastStand.start(); return; }
                if(MobBenchMetrics.ENABLED) { phase=11; mc.gui.setScreen(null); MobBenchmark.start(); return; }
                if(TraceScenario.enabled()) { if(!TraceScenario.ready()) return; phase=13; mc.gui.setScreen(null); TraceScenario.start(); return; }
                if(MachineGlassCheck.ENABLED) { phase=14; mc.gui.setScreen(null); MachineGlassCheck.start(); return; }
                if(ShapesStand.ENABLED) { phase=15; mc.gui.setScreen(null); ShapesStand.start(); return; }
                if(GlassStand.ENABLED) { phase=15; mc.gui.setScreen(null); GlassStand.start(); return; }
                if(ShapesFallbackCheck.ENABLED) { phase=16; mc.gui.setScreen(null); ShapesFallbackCheck.start(); return; }
                if(FenceSeamCheck.ENABLED) { phase=17; mc.gui.setScreen(null); FenceSeamCheck.start(); return; }
                if(FenceAirStand.ENABLED) { phase=18; mc.gui.setScreen(null); FenceAirStand.start(); return; }
                if(WaterFxStand.ENABLED) { phase=41; mc.gui.setScreen(null); WaterFxStand.start(); return; }
                if(GlassBackCheck.ENABLED) { phase=50; mc.gui.setScreen(null); GlassBackCheck.start(); return; }
                if(HudShots.ENABLED) { phase=64; mc.gui.setScreen(null); HudShots.start(); return; }
                if(PressScreenShots.ENABLED) { phase=90; mc.gui.setScreen(null); PressScreenShots.start(); return; }
                if(ShockArcsShots.ENABLED) { phase=91; mc.gui.setScreen(null); ShockArcsShots.start(); return; }
                if(Gl54Stand.ENABLED) { phase=67; mc.gui.setScreen(null); Gl54Stand.start(); return; }
                if(Gl54ReflexStand.ENABLED) { phase=63; mc.gui.setScreen(null); Gl54ReflexStand.start(); return; }
                if(FragStand.ENABLED) { phase=66; mc.gui.setScreen(null); FragStand.start(); return; }
                if(SpectatorStand.ENABLED) { phase=19; mc.gui.setScreen(null); SpectatorStand.start(); return; }
                if(Gl54CaseStand.ENABLED) { phase=96; mc.gui.setScreen(null); Gl54CaseStand.start(); return; }
                if(StingerStand.ENABLED) { phase=95; mc.gui.setScreen(null); StingerStand.start(); return; }
                if(UniversalBagStand.ENABLED) { phase=97; mc.gui.setScreen(null); UniversalBagStand.start(); return; }
                if(LevelLeakStand.ENABLED) { phase=20; mc.gui.setScreen(null); LevelLeakStand.start(); return; }
                if(ProneStand.ENABLED) { phase=61; mc.gui.setScreen(null); ProneStand.start(); return; }
                if(GasStand.ENABLED) { phase=65; mc.gui.setScreen(null); GasStand.start(); return; }
                if(ProneFireStand.ENABLED) { phase=62; mc.gui.setScreen(null); ProneFireStand.start(); return; }
                if(HeldKeysStand.ENABLED) { phase=93; mc.gui.setScreen(null); HeldKeysStand.start(); return; }
                if(SuppressionStand.ENABLED) { phase=72; mc.gui.setScreen(null); SuppressionStand.start(); return; }
                if(ShockStand.ENABLED) { phase=73; mc.gui.setScreen(null); ShockStand.start(); return; }
                if(GunWallStand.ENABLED) { phase=79; mc.gui.setScreen(null); GunWallStand.start(); return; }
                if(CrosshairStand.ENABLED) { phase=78; mc.gui.setScreen(null); CrosshairStand.start(); return; }
                if(NewAmmoStand.ENABLED) { phase=77; mc.gui.setScreen(null); NewAmmoStand.start(); return; }
                if(LowAmmoStand.ENABLED) { phase=85; mc.gui.setScreen(null); LowAmmoStand.start(); return; }
                if(MassStand.ENABLED) { phase=92; mc.gui.setScreen(null); MassStand.start(); return; }
                if(PressHeadCheck.ENABLED) { phase=94; mc.gui.setScreen(null); return; }
                if(GunHitStand.ENABLED) { phase=74; mc.gui.setScreen(null); GunHitStand.start(); return; }
                if(SettingsStand.ENABLED) { phase=95; mc.gui.setScreen(null); SettingsStand.start(); return; }
                if(FrameStand.ENABLED) { phase=84; mc.gui.setScreen(null); FrameStand.start(); return; }
                if(HoleFrameStand.ENABLED) { phase=80; mc.gui.setScreen(null); HoleFrameStand.start(); return; }
                if(CasingFrameStand.ENABLED) { phase=81; mc.gui.setScreen(null); CasingFrameStand.start(); return; }
                if(SmokeFrameStand.ENABLED) { phase=82; mc.gui.setScreen(null); SmokeFrameStand.start(); return; }
                if(SmokeCloudStand.ENABLED) { phase=60; mc.gui.setScreen(null); SmokeCloudStand.start(); return; }
                if(ChemStand.ENABLED) { phase=59; mc.gui.setScreen(null); ChemStand.start(); return; }
                if(WpStand.ENABLED) { phase=58; mc.gui.setScreen(null); WpStand.start(); return; }
                if(ParticleStand.ENABLED) { phase=57; mc.gui.setScreen(null); ParticleStand.start(); return; }
                if(MiniNukeStand.ENABLED) { phase=76; mc.gui.setScreen(null); MiniNukeStand.start(); return; }
                if (MobSmoke.enabled()) {
                    phase = 10;
                    mc.gui.setScreen(null);
                    MobSmoke.start();
                    return;
                }
                phase = 2;
                since = System.nanoTime();
                prepare(20);
            } else if (phase == 2 && ready && elapsed() > 5) {
                if(WEAPON_SWAY) {
                    var gun=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.Identifier.parse("hbm:gun_g3")).orElseThrow().value();
                    mc.player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(gun));mc.gui.setScreen(null);
                    phase=30;since=System.nanoTime();return;
                }
                if (ARM_SCREEN) {
                    phase=40;since=System.nanoTime();return;
                }
                if (FIRE_TUNE) {
                    phase=42;since=System.nanoTime();return;
                }
                if (EDITORS) {
                    phase=44;since=System.nanoTime();return;
                }
                if (steadyAt == 0) {
                    acup.gunfeel.ai.AiCheckRecoil.run(mc.level, Path.of(FILE).resolveSibling("ntmgunfeel-ai-recoil.tsv"), ClientSmoke::check);
                    mc.gui.setScreen(null);
                    steadyFrom = steadyAt = System.nanoTime();
                    steadyFrames = frames;
                    return;
                }
                if (!steady()) return;
                reset();
                remaining = 5;
                phase = 3;
                since = System.nanoTime();
            } else if (phase == 3 && elapsed() > 6 && remaining == 0) {
                inspect("20 TPS");
                phase = 4;
                since = System.nanoTime();
            } else if (phase == 4 && !pending) {
                prepare(2);
                phase = 5;
                since = System.nanoTime();
            } else if (phase == 5 && ready && elapsed() > 2) {
                reset();
                remaining = 5;
                phase = 6;
                since = System.nanoTime();
            } else if (phase == 6 && elapsed() > 9 && remaining == 0) {
                inspect("2 TPS");
                phase = 7;
            } else if (phase == 7 && !pending) {
                mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().tickRateManager().setTickRate(20));
                mc.pauseGame(false);
                phase = 8;
                since = System.nanoTime();
            } else if (phase == 8 && elapsed() > 1) {
                check(mc.gui.screen() instanceof PauseScreen, "настоящая пауза открыта");
                pausedClock = mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
                since = System.nanoTime();
                phase = 9;
            } else if (phase == 9 && elapsed() > 1) {
                double now = mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
                check(Math.abs(now - pausedClock) < 0.001, "игровые часы неподвижны в паузе: " + pausedClock + " -> " + now);
                mc.gui.setScreen(null);
                finish();
            }
            if(WEAPON_SWAY && phase>=30 && phase<=36 && elapsed()>1) {
                var expected=WeaponSwayMath.sample(phase==36?0:10,phase==36?0:phase==32||phase==34?-220:phase==33||phase==35?220:20,phase==31||phase==34||phase==35?1:0);
                check(observedTurn!=null && Math.abs(observedTurn.pitch()-expected.pitch())<1e-5
                        && Math.abs(observedTurn.yaw()-expected.yaw())<1e-5
                        && Math.abs(observedTurn.roll()-expected.roll())<1e-5
                        && Math.abs(observedTurn.x()-expected.x())<1e-5,
                        "Superb Warfare в рендере "+(phase==30?"от бедра":phase==31?"в прицеле":phase==32?"от бедра -220°":phase==33?"от бедра +220°":phase==34?"в прицеле -220°":phase==35?"в прицеле +220°":"после остановки")+": "+observedTurn);
                check(suppressedLag>0,"штатное отставание NTM отключено в настоящем рендере");
                if(phase==36){finish();return;}
                suppressedLag=0;observedTurn=null;phase++;since=System.nanoTime();return;
            }
            if (phase == 10) MobSmoke.frame();
            if (phase == 11) MobBenchmark.frame();
            if (phase == 70) BotStand.frame();
            if (phase == 75) FireStand.frame();
            if (phase == 71) { if (BodyStand.ON) BodyStand.frame(); else if (HonestStand.ON) HonestStand.frame(); else if (SkinLayerStand.ON) SkinLayerStand.frame(); else if (RubberStand.ON) RubberStand.frame(); else BlastStand.frame(); }
            if (phase == 12) HoleBenchmark.frame();
            if (phase == 13) TraceScenario.event();
            if (phase == 40) ArmScreenCheck.frame();
            if (phase == 42) acup.gunfeel.fire.FireTuneCheck.frame(ClientSmoke::check, ClientSmoke::finish);
            if (phase == 44) EditorsCheck.frame();
            if (phase == 14) MachineGlassCheck.frame();
            if (phase == 16) ShapesFallbackCheck.frame();
            if (phase == 17) FenceSeamCheck.frame();
            if (phase == 18) FenceAirStand.frame();
            if (phase == 41) WaterFxStand.frame();
            if (phase == 50) GlassBackCheck.frame();
            if (phase == 19) SpectatorStand.frame();
            if (phase == 95) StingerStand.frame();
            if (phase == 96) Gl54CaseStand.frame();
            if (phase == 97) UniversalBagStand.frame();
            if (phase == 20) LevelLeakStand.frame();
            if (phase == 61) ProneStand.frame();
            if (phase == 62) ProneFireStand.frame();
            if (phase == 93) HeldKeysStand.frame();
            if (phase == 72) SuppressionStand.frame();
            if (phase == 73) ShockStand.frame();
            if (phase == 77) NewAmmoStand.frame();
            if (phase == 78) CrosshairStand.frame();
            if (phase == 79) GunWallStand.frame();
            if (phase == 74) GunHitStand.frame();
            if (phase == 92) MassStand.frame();
            if (phase == 94) PressHeadCheck.frame();
            if (phase == 85) LowAmmoStand.frame();
            if (phase == 60) SmokeCloudStand.frame();
            if (phase == 84) FrameStand.frame();
            if (phase == 95) SettingsStand.frame();
            if (phase == 80) HoleFrameStand.frame();
            if (phase == 81) CasingFrameStand.frame();
            if (phase == 82) SmokeFrameStand.frame();
            if (phase == 59) ChemStand.frame();
            if (phase == 58) WpStand.frame();
            if (phase == 57) ParticleStand.frame();
            if (phase == 76) MiniNukeStand.frame();
            if (phase == 65) GasStand.frame();
            if (phase == 64) HudShots.frame();
            if (phase == 90) PressScreenShots.frame();
            if (phase == 91) ShockArcsShots.frame();
            if (phase == 67) Gl54Stand.frame();
            if (phase == 63) Gl54ReflexStand.frame();
            if (phase == 66) FragStand.frame();
            if (phase == 15) {
                if (ShapesStand.ENABLED) ShapesStand.frame();
                else GlassStand.frame();
            }
            if (mc.player != null && phase >= 2 && phase <= 7) {
                mc.player.setYRot(0);
                mc.player.setXRot(0);
            }
        } catch (Throwable t) {
            check(false, "исключение: " + t);
            GunFeel.LOGGER.error("[clientcheck]", t);
            finish();
        }
    }

    // the mod's own warning that this NTM is not a tested version stands before the title screen: passed as a player does,
    // by its button "continue" (the other one would hide it in the run's config, and no later run would meet it)
    private static void passWarning(ConfirmScreen warning) {
        for (var child : warning.children()) {
            if (child instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("ntmgunfeel.compat.continue")) {
                GunFeel.LOGGER.info("[clientcheck] предупреждение «NTM {} не из списка проверенных» закрыто кнопкой «{}»; выключено систем: {}",
                        acup.gunfeel.compat.Compat.hbmVersion(), b.getMessage().getString(), acup.gunfeel.compat.Compat.off().size());
                b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
                return;
            }
        }
        check(false, "у предупреждения о версии NTM нет кнопки «продолжить»");
        finish();
    }

    private static double elapsed() { return (System.nanoTime() - since) / 1e9; }

    // The shots wait for the frames: at the few a second of a world just entered a bullet flies its whole way between two
    // of them, and its tracer is not drawn though nothing is wrong. Three seconds running of 30 frames or more; a machine
    // that has not got there in a minute goes on, and inspect() says whether what it drew counts
    private static boolean steady() {
        long now = System.nanoTime();
        if (now - steadyAt < 1_000_000_000L) return false;
        double fps = (frames - steadyFrames) * 1e9 / (now - steadyAt);
        steadyAt = now;
        steadyFrames = frames;
        steadySeconds = fps >= 30 ? steadySeconds + 1 : 0;
        if (steadySeconds < 3 && now - steadyFrom < 60_000_000_000L) return false;
        GunFeel.LOGGER.info("[clientcheck] выстрелы через {} с ожидания ровных кадров, сейчас {} в секунду", (now - steadyFrom) / 1_000_000_000L, Math.round(fps));
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void prepare(float rate) {
        ready = false;
        Minecraft.getInstance().getSingleplayerServer().execute(() -> {
            try {
                var server = Minecraft.getInstance().getSingleplayerServer();
                var level = server.overworld();
                ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.CREATIVE);
                p.teleportTo(level, 8.5, 100, 8.5, java.util.Set.of(), 0, 0, false);
                for (int x = 4; x <= 12; x++) for (int z = 4; z <= 36; z++) {
                    level.setBlock(new BlockPos(x, 99, z), Blocks.STONE.defaultBlockState(), 3);
                    for (int y = 100; y <= 106; y++)
                        level.setBlock(new BlockPos(x, y, z),
                                (z == 16 ? Blocks.GLASS : z == 32 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
                }
                ItemStack stack = new ItemStack(com.hbm.items.ModItems.GUN_UZI.get());
                GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
                var magazine = NtmApi.receivers(gun.getConfig(stack, 0), stack)[0].getMagazine(stack);
                magazine.setType(stack, XFactory9mm.p9_ap);
                magazine.setAmount(stack, 30);
                GunBaseNTItem.setIsDrawn(stack, true);
                GunBaseNTItem.setIsEquipped(stack, true);
                GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
                GunBaseNTItem.setTimer(stack, 0, 0);
                p.getInventory().setSelectedSlot(0);
                p.setItemInHand(InteractionHand.MAIN_HAND, stack);
                server.tickRateManager().setTickRate(rate);
                ready = true;
            } catch (Throwable t) {
                Minecraft.getInstance().execute(() -> { check(false, "подготовка: " + t); finish(); });
            }
        });
    }

    private static void tick() {
        if(HoleBenchMetrics.ENABLED && phase==12) { HoleBenchmark.tick(); return; }
        if (remaining <= 0 || !ready) return;
        if (++serverTick % (phase == 6 ? 2 : 8) != 0) return;
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        try {
            var p = server.getPlayerList().getPlayers().getFirst();
            p.setYRot(0);
            p.setXRot(0);
            ItemStack stack = p.getMainHandItem();
            GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
            var config = gun.getConfig(stack, 0);
            NtmApi.receivers(config, stack)[0].getOnFire(stack).accept(stack,
                    new GunBaseNTItem.LambdaContext(config, p, p.getInventory(), 0));
            remaining--;
        } catch (Throwable t) {
            remaining = 0;
            mc.execute(() -> { check(false, "стрельба: " + t); finish(); });
        }
    }

    private static void reset() {
        Tracers.clearHoles();
        packets = zeroFrames = zeroExpired = traces = particles = holes = 0;
        serverTick = 0;
        shotFrames = frames;
    }

    private static void inspect(String label) {
        check(packets >= 5, label + ": пакеты выстрелов=" + packets);
        check(zeroFrames > 0 && zeroExpired == 0, label + ": нулевые кадры=" + zeroFrames + ", удалено=" + zeroExpired);
        double fps = (frames - shotFrames) / elapsed();
        String drawn = label + ": отрисованные трассеры=" + traces + ", кадров в секунду=" + Math.round(fps);
        if (fps < 20) unfit(drawn); // neither a pass nor a fail: see steady()
        else check(traces > 0, drawn);
        check(particles > 0, label + ": частицы попадания добавлены в движок=" + particles);
        check(holes > 0, label + ": вызовы рисования дырок=" + holes);
        pending = true;
        Minecraft.getInstance().getSingleplayerServer().execute(() -> {
            var level = Minecraft.getInstance().getSingleplayerServer().overworld();
            broken = false;
            for (int x = 4; x <= 12; x++) for (int y = 100; y <= 106; y++)
                if (level.getBlockState(new BlockPos(x, y, 16)).isAir()) broken = true;
            Minecraft.getInstance().execute(() -> {
                check(broken, label + ": серверная пуля разбила стекло");
                pending = false;
            });
        });
    }

    static void check(boolean success, String text) {
        passed &= success;
        String line = (success ? "PASS " : "FAIL ") + text;
        REPORT.add(line);
        GunFeel.LOGGER.info("[clientcheck] {}", line);
    }

    // what was seen says nothing, for the machine and not the mod: the run is no pass, and is to be repeated
    private static void unfit(String text) {
        unfit = true;
        String line = "НЕГОДЕН, повторить: " + text;
        REPORT.add(line);
        GunFeel.LOGGER.info("[clientcheck] {}", line);
    }

    static void finish() {
        if (finished) return;
        finished = true;
        REPORT.add(!passed ? "FAIL клиентская проверка" : unfit ? "НЕГОДЕН, повторить: клиентская проверка" : "PASS клиентская проверка");
        try {
            Path file = Path.of(FILE);
            Files.createDirectories(file.getParent());
            Files.write(file, REPORT);
        } catch (Exception e) { GunFeel.LOGGER.error("[clientcheck] запись отчёта", e); }
        ExitWatch.start();
        Minecraft.getInstance().stop();
    }
}
