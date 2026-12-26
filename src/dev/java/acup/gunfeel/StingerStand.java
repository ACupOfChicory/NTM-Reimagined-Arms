package acup.gunfeel;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.hbm.client.Keybinds;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;
import com.hbm.items.weapon.sedna.impl.GunStingerItem;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// runCheckClient -PstingerStand: does the Stinger lock on a target in the air, fire, steer to it and hurt it?
// A husk hangs 47 blocks off and 12 up, 6 degrees aside of the look, and flies away from it once it is locked on; the keys
// are the player's own (the right button aims, the middle one locks on, the left one fires), so the whole way is
// checked: the button's swap, NTM's packets, the lock's 60 ticks, the rocket. Then the same shot with the
// rocket's target taken away (it has to miss: the first case's hit is the steering's), the target in sight with the
// lock's key not held, and the lock's key held with nothing in sight: no rocket in either.
// Lines "[stinger] ..." in the log, PASS/FAIL in the report.
final class StingerStand {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.stingerStand");
    private static final double EX = 8.5, EY = 140, EZ = 8.5, FAR = 45, UP = 12, DRIFT = 0.25;
    // NTM's lock takes a target within 10 degrees of the look
    private static final float YAW = 6F;

    private record Case(String name, boolean target, boolean lock, boolean steers, boolean fires, boolean hits) {
    }

    private static final List<Case> CASES = List.of(
            new Case("цель летит вбок", true, true, true, true, true),
            new Case("то же, наведение у ракеты снято", true, true, false, true, false),
            new Case("цель видна, захват не зажат", true, false, true, false, false),
            new Case("захват зажат, цели нет", false, true, true, false, false));

    private static int index, step, until, since;
    private static Husk target;
    private static Method gunChanged;
    private static float clientLock;
    private static long shotBefore;
    // the server thread's
    private static volatile int rockets, lockTicks;
    private static volatile boolean moving, gone, drops, toTarget;
    private static volatile double nearest;
    private static volatile int flight;
    private static BulletBaseMK4Entity rocket;
    private static Vec3 last;

    private StingerStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        try {
            gunChanged = Keybinds.class.getDeclaredMethod("gunChanged", int.class, boolean.class);
            gunChanged.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            ClientSmoke.check(false, "Stinger: подготовка: " + e);
            ClientSmoke.finish();
            return;
        }
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (e.getLevel().isClientSide() || !(e.getEntity() instanceof BulletBaseMK4Entity b)) return;
            rockets++;
            rocket = b;
            toTarget = target != null && b.lockonTarget == target;
            last = b.position();
            if (drops) b.lockonTarget = null;
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick());
        index = step = 0;
    }

    private static void tick() {
        if (target == null) return;
        if (moving) target.snapTo(target.getX() + DRIFT, target.getY(), target.getZ(), 180F, 0F);
        if (rocket == null || gone) return;
        // the rocket goes up to 7 blocks a tick: how near it came is asked of its whole way in the tick
        Vec3 now = rocket.position(), way = now.subtract(last), to = target.getBoundingBox().getCenter().subtract(last);
        double t = way.lengthSqr() < 1e-9 ? 0 : Math.clamp(to.dot(way) / way.lengthSqr(), 0, 1);
        nearest = Math.min(nearest, to.subtract(way.scale(t)).length());
        last = now;
        flight++;
        gone = rocket.isRemoved();
    }

    private static int now() {
        return Minecraft.getInstance().getSingleplayerServer().getTickCount();
    }

    private static void press(int button, boolean down) throws ReflectiveOperationException {
        gunChanged.invoke(null, button, down);
    }

    private static ItemStack held() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().getFirst().getMainHandItem();
    }

    private static boolean onServer(java.util.function.BooleanSupplier asked) {
        return Minecraft.getInstance().getSingleplayerServer().submit(asked::getAsBoolean).join();
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (index == CASES.size()) {
                ClientSmoke.finish();
                return;
            }
            Case c = CASES.get(index);
            String name = "Stinger, " + c.name + ": ";
            if (step > 0) {
                mc.player.setYRot(YAW);
                mc.player.yRotO = YAW;
                mc.player.setXRot(pitch());
                mc.player.xRotO = pitch();
            }
            switch (step) {
                case 0 -> {
                    mc.getSingleplayerServer().submit(() -> place(c)).join();
                    until = now() + 40;
                    step = 1;
                }
                case 1 -> { // the gun is in the hand and drawn: aim
                    if (now() < until) return;
                    press(1, true);
                    since = now();
                    step = 2;
                }
                case 2 -> {
                    boolean aims = onServer(() -> GunBaseNTItem.getIsAiming(held()));
                    if (!aims && now() < since + 40) return;
                    ClientSmoke.check(aims, name + "прицел по правой кнопке");
                    clientLock = 0;
                    shotBefore = NtmClient.newestShot((GunBaseNTItem) mc.player.getMainHandItem().getItem());
                    if (c.lock) press(2, true);
                    since = now();
                    step = 3;
                }
                case 3 -> { // the lock's 60 ticks, half as many again for the ones that are not to lock
                    clientLock = Math.max(clientLock, GunStingerItem.lockon);
                    boolean locked = onServer(() -> GunBaseNTItem.getIsLockedOn(held()));
                    if (!locked && now() < since + 90) return;
                    lockTicks = now() - since;
                    boolean want = c.target && c.lock;
                    boolean its = want && onServer(() -> GunBaseNTItem.getLockonTarget(held()) == target.getId());
                    GunFeel.LOGGER.info("[stinger] {}: захват {}, тиков {}, на цели {}, шкала у игрока {}", c.name, locked, lockTicks, its, clientLock);
                    ClientSmoke.check(locked == want, name + (want ? "цель захвачена" : "захвата нет") + " (тиков " + lockTicks + ")");
                    if (want) {
                        ClientSmoke.check(its, name + "захвачена именно цель");
                        ClientSmoke.check(clientLock > 0.5F, name + "шкала захвата у игрока растёт (" + clientLock + ")");
                    }
                    moving = c.target;
                    press(0, true);
                    until = now() + 5;
                    step = 4;
                }
                case 4 -> {
                    if (now() < until) return;
                    press(0, false);
                    until = now() + 60;
                    step = 5;
                }
                case 5 -> { // the rocket has come to the target or gone past it
                    if (now() < until && !(gone && now() > until - 40)) return;
                    press(2, false);
                    press(1, false);
                    measure(mc, c, name);
                    until = now() + 10;
                    step = 6;
                }
                default -> {
                    if (now() < until) return;
                    index++;
                    step = 0;
                }
            }
        } catch (Throwable t) {
            GunFeel.LOGGER.error("[stinger] failed", t);
            ClientSmoke.check(false, "Stinger: " + t);
            ClientSmoke.finish();
        }
    }

    // the look's height: at the target's middle, from the eye
    private static float pitch() {
        return (float) -Math.toDegrees(Math.atan2(UP + 0.975 - 1.62, FAR));
    }

    private static void place(Case c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        ServerLevel level = server.overworld();
        ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
        moving = gone = false;
        rocket = null;
        rockets = flight = 0;
        nearest = Double.MAX_VALUE;
        toTarget = false;
        drops = !c.steers;
        if (target != null) target.discard();
        target = null;
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(level, EX, EY, EZ, Set.of(), YAW, pitch(), false);
        p.setDeltaMovement(0, 0, 0);
        if (c.target) {
            target = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            target.setNoAi(true);
            target.setNoGravity(true);
            target.setPersistenceRequired();
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            target.setHealth(1000);
            target.snapTo(EX, EY + UP, EZ + FAR, 180F, 0F);
            level.addFreshEntity(target);
        }
        ItemStack stack = new ItemStack(ModItems.GUN_STINGER.get());
        GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
        var magazine = (MagazineSingleTypeBase) NtmApi.receivers(gun.getConfig(stack, 0), stack)[0].getMagazine(stack);
        magazine.setType(stack, XFactoryRocket.rocket_rpzb[0]);
        magazine.setAmount(stack, 1);
        p.getInventory().setSelectedSlot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    private static void measure(Minecraft mc, Case c, String name) {
        float[] hurt = new float[1];
        int[] left = new int[1];
        mc.getSingleplayerServer().submit(() -> {
            if (target != null) hurt[0] = 1000 - target.getHealth();
            ItemStack stack = held();
            left[0] = NtmApi.receivers(((GunBaseNTItem) stack.getItem()).getConfig(stack, 0), stack)[0].getMagazine(stack).getAmount(stack, null);
            if (rocket != null) rocket.discard();
        }).join();
        boolean shown = NtmClient.newestShot((GunBaseNTItem) mc.player.getMainHandItem().getItem()) != shotBefore;
        String near = String.format(Locale.ROOT, "%.2f", nearest);
        GunFeel.LOGGER.info("[stinger] {}: ракет {}, в магазине {}, цель у ракеты {}, полёт {} тиков, ближе всего {}, взорвалась {}, урон {}, выстрел у игрока {}",
                c.name, rockets, left[0], toTarget, flight, near, gone, hurt[0], shown);
        if (!c.fires) {
            ClientSmoke.check(rockets == 0 && left[0] == 1, name + "не стреляет (ракет " + rockets + ", в магазине " + left[0] + ")");
            return;
        }
        ClientSmoke.check(rockets == 1 && left[0] == 0, name + "ракета вышла (ракет " + rockets + ", в магазине " + left[0] + ")");
        ClientSmoke.check(shown, name + "выстрел дошёл до игрока (отдача, анимация)");
        ClientSmoke.check(toTarget, name + "у ракеты стоит захваченная цель");
        if (c.hits) ClientSmoke.check(gone && hurt[0] > 0, name + "ракета довернула и попала (ближе всего " + near + " бл., урон " + hurt[0] + ")");
        else ClientSmoke.check(hurt[0] == 0 && nearest > 4, name + "без наведения мимо (ближе всего " + near + " бл., урон " + hurt[0] + ")");
    }
}
