package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import com.hbm.blocks.ModBlocks;
import com.hbm.entity.ModEntities;
import com.hbm.entity.mob.MassEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.entity.projectile.BulletBeamBaseEntity;
import com.hbm.entity.projectile.BulletEntity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;

import acup.gunfeel.hitmarker.client.HitMarkerClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// runCheckClient -PmassStand: NTM 1.1.0's MASS and its old bullet as a player sees them. A flat world, the player looks
// along +Z.
//  - the sealed brick shot with a corrupted round opens its shaft; what lies on the pedestal is taken, MASS comes: that
//    one, then one a case, 10 blocks ahead. No model of it is taken nor sent. A round at its middle, one at its edge,
//    buckshot, a beam and a rocket beside it by the player: gone, and one kill marker. A miss and a mannequin's round:
//    still there, no marker. The miss leaves the player's eyes, as shots do: the client tests a bullet's first tick from
//    there, so one put down 2 blocks to the side of its shooter is tested on a slant through MASS. With clientHits off
//    the server's own flight decides, and that one misses too.
//  - the old bullet across the view, watched each frame: through glass it breaks it is seen flying on; at a block it
//    ends; glass it is too weak for breaks with it (NTM's rule); with npcShots off it ends at the glass, as in NTM.
// Lines "[mass-stand] ..." in the log, PASS/FAIL in the report.
final class MassStand {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.massStand");
    private static final BlockPos O = new BlockPos(8, 100, 8);
    private static final double EX = 8.5, EZ = 8.5, AHEAD = 10;

    // shots at MASS: gone or not, and by whom
    private record Case(String name, boolean gone, boolean clientHits, Consumer<ServerPlayer> shot) {
        Case(String name, boolean gone, Consumer<ServerPlayer> shot) {
            this(name, gone, true, shot);
        }

    }

    // the old bullet: its damage, the block in its way, npcShots, whether it is seen past the block
    private record Flight(String name, double damage, BlockState wall, boolean on, boolean past, boolean breaks) {
    }

    private static final List<Case> CASES = new ArrayList<>();
    private static final List<Flight> FLIGHTS = new ArrayList<>();
    private static int step, until, index, marks0, kills0, massId, bulletId;
    private static double farthest;
    private static boolean seen, prepared, fileExisted;
    private static String fileBefore;
    private static Mannequin other;

    private MassStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        try {
            fileExisted = Files.exists(file());
            fileBefore = fileExisted ? Files.readString(file()) : null;
            prepared = true;
        } catch (Exception e) {
            fail("подготовка: " + e);
            return;
        }
        onServer(p -> {
            ServerLevel level = (ServerLevel) p.level();
            for (int x = -24; x <= 24; x++) for (int z = -6; z <= 24; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 6; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.teleportTo(level, EX, O.getY(), EZ, Set.of(), 0F, 0F, false);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            other = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
            other.snapTo(EX + 5, O.getY(), EZ, 0F, 0F);
            other.setNoGravity(true);
            level.addFreshEntity(other);
            return null;
        });
        CASES.clear();
        CASES.add(new Case("MASS из шахты, пуля в середину", true, p -> round(p, p, XFactory9mm.p9_fmj, 0, 1.5)));
        CASES.add(new Case("пуля в край", true, p -> round(p, p, XFactory9mm.p9_fmj, 1.45, 0.2)));
        // 0.8 of a block clear of its side where it passes MASS's front, more behind
        CASES.add(new Case("пуля мимо", false, p -> p.level().addFreshEntity(new BulletBaseMK4Entity(p.level(), p, XFactory9mm.p9_fmj, 5F,
                -XFactory9mm.p9_fmj.spread, EX, O.getY() + 1.5, EZ + 1, 2.3 / (AHEAD - 2.5), 0, 1))));
        CASES.add(new Case("пуля сбоку от стрелка мимо, clientHits = false", false, false, p -> round(p, p, XFactory9mm.p9_fmj, 2.3, 1.5)));
        CASES.add(new Case("пуля манекена", false, p -> round(p, other, XFactory9mm.p9_fmj, 0, 1.5)));
        CASES.add(new Case("картечь, 8 дробин разом", true, p -> {
            for (int i = 0; i < 8; i++) round(p, p, XFactory12ga.g12, -0.7 + 0.2 * i, 1.5);
        }));
        CASES.add(new Case("луч лазера", true, p -> {
            var beam = new BulletBeamBaseEntity(p, XFactoryEnergy.energy_las, 5F);
            beam.setPos(EX, O.getY() + 1.5, EZ + 1);
            beam.setRotationsFromVector(new Vec3(0, 0, 1));
            beam.performHitscanExternal(30);
            p.level().addFreshEntity(beam);
        }));
        CASES.add(new Case("взрыв микроракеты рядом", true, p -> {
            p.level().setBlock(O.offset(3, 1, (int) AHEAD), Blocks.OBSIDIAN.defaultBlockState(), 3);
            round(p, p, XFactoryRocket.rocket_ff, 3, 1.5);
        }));
        FLIGHTS.clear();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        FLIGHTS.add(new Flight("пуля вертолёта сквозь стекло", 20, glass, true, true, true));
        FLIGHTS.add(new Flight("пуля вертолёта в камень", 20, Blocks.STONE.defaultBlockState(), true, false, false));
        FLIGHTS.add(new Flight("слабая пуля вертолёта в стекло", 2, glass, true, false, true));
        FLIGHTS.add(new Flight("пуля вертолёта в стекло, npcShots = false", 20, glass, false, false, true));
        index = 0;
        step = 0;
        until = now() + 40;
    }

    private static void round(ServerPlayer p, LivingEntity shooter, BulletConfig cfg, double side, double up) {
        p.level().addFreshEntity(new BulletBaseMK4Entity(p.level(), shooter, cfg, 5F, -cfg.spread, EX + side, O.getY() + up, EZ + 1, 0, 0, 1));
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (step == 21) {
                var b = mc.level.getEntity(bulletId);
                if (b != null) {
                    seen = true;
                    farthest = Math.max(farthest, b.getX() - EX);
                }
            }
            if (now() < until) return;
            switch (step) {
                // the seal, 8 blocks to the left of where MASS is shot at
                case 0 -> {
                    BlockPos seal = O.offset(-16, 1, 8);
                    onServer(p -> {
                        ServerLevel level = (ServerLevel) p.level();
                        level.setBlock(seal, sealed(), 3);
                        level.addFreshEntity(new BulletBaseMK4Entity(level, p, XFactory44.rebar, 30F, 0F, seal.getX() + .5, seal.getY() + .5,
                                seal.getZ() - 4, 0, 0, 1));
                        return null;
                    });
                    step = 1;
                    until = now() + 20;
                }
                case 1 -> {
                    BlockPos stand = O.offset(-16, 1 - 11, 8 + 4);
                    boolean open = onServer(p -> p.level().getBlockState(stand).is(ModBlocks.PEDESTAL.get()));
                    check(open, "ствол с порченым патроном открыл шахту за кирпичом-печатью");
                    if (open) massId = onServer(p -> {
                        ServerLevel level = (ServerLevel) p.level();
                        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        level.getBlockState(stand).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(stand), Direction.UP, stand, false));
                        var mass = level.getEntitiesOfClass(MassEntity.class, new net.minecraft.world.phys.AABB(stand).inflate(20));
                        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        if (mass.isEmpty()) return -1;
                        place(mass.getFirst());
                        return mass.getFirst().getId();
                    });
                    check(open && massId >= 0, "с постамента шахты появился MASS");
                    if (!open || massId < 0) spawn();
                    step = 10;
                    until = now() + 40;
                }
                case 10 -> {
                    Case c = CASES.get(index);
                    boolean here = mc.level.getEntity(massId) instanceof MassEntity m && !ModelHitClient.eligible(m) && ModelHitClient.eligible(shown(mc));
                    boolean pose = onServer(p -> p.level().getEntity(massId) instanceof LivingEntity e && ModelHits.hasPose(e));
                    check(here && !pose, c.name + ": клиент видит MASS и модель с него не снимает (манекен рядом снимается), позы на сервере нет: " + here + ", " + !pose);
                    marks0 = HitMarkerClient.marks;
                    kills0 = HitMarkerClient.kills;
                    onServer(p -> {
                        c.shot.accept(p);
                        return null;
                    });
                    step = 11;
                    until = now() + 25;
                }
                case 11 -> {
                    Case c = CASES.get(index);
                    boolean gone = onServer(p -> p.level().getEntity(massId) == null);
                    int marks = HitMarkerClient.marks - marks0, kills = HitMarkerClient.kills - kills0, want = c.gone ? 1 : 0;
                    check(gone == c.gone, c.name + ": " + (gone ? "исчез" : "остался"));
                    check(marks == want && kills == want, c.name + ": отметок " + marks + ", из них «убит» " + kills + " (ждали " + want + ")");
                    onServer(p -> {
                        if (p.level().getEntity(massId) != null) p.level().getEntity(massId).discard();
                        return null;
                    });
                    if (++index < CASES.size()) {
                        spawn();
                        setting("clientHits", CASES.get(index).clientHits);
                        step = 10;
                        until = now() + 50;
                    } else {
                        index = 0;
                        fly();
                    }
                }
                case 20 -> {
                    Flight f = FLIGHTS.get(index);
                    farthest = -99;
                    seen = false;
                    bulletId = onServer(p -> {
                        ServerLevel level = (ServerLevel) p.level();
                        @SuppressWarnings("unchecked")
                        var b = new BulletEntity((net.minecraft.world.entity.EntityType<? extends BulletEntity>) ModEntities.BULLET.get(), level);
                        // a tick's 4.5 blocks: it meets the block in the middle of its third
                        b.setPos(EX - 11, O.getY() + 1.5, EZ + 6);
                        b.damage = f.damage;
                        b.setOwner(other);
                        b.setMode(BulletEntity.Mode.CHOPPER);
                        b.setDeltaMovement(4.5, 0, 0);
                        level.addFreshEntity(b);
                        return b.getId();
                    });
                    step = 21;
                    until = now() + 14;
                }
                case 21 -> {
                    Flight f = FLIGHTS.get(index);
                    BlockPos wall = O.offset(0, 1, 6);
                    boolean broken = mc.level.getBlockState(wall).isAir(), left = mc.level.getEntity(bulletId) != null;
                    check(seen && (farthest > 3) == f.past, f.name + ": на клиенте пуля видна до " + f(farthest) + " бл от блока (ждали "
                            + (f.past ? "дальше 3" : "не дальше блока") + ")");
                    check(broken == f.breaks, f.name + ": блок " + (broken ? "разбит" : "цел"));
                    check(f.past || !left, f.name + ": пуля на клиенте " + (left ? "висит" : "исчезла"));
                    onServer(p -> {
                        if (p.level().getEntity(bulletId) != null) p.level().getEntity(bulletId).discard();
                        return null;
                    });
                    if (++index < FLIGHTS.size()) fly();
                    else end();
                }
                default -> {
                }
            }
        } catch (Exception e) {
            GunFeel.LOGGER.error("[mass-stand]", e);
            fail("исключение: " + e);
        }
    }

    private static BlockState sealed() {
        return ModBlocks.BRICK_RED.get().defaultBlockState().setValue(com.hbm.blocks.generic.RedBrickBlock.FACE, com.hbm.blocks.generic.RedBrickBlock.SEAL);
    }

    private static LivingEntity shown(Minecraft mc) {
        return (LivingEntity) mc.level.getEntity(other.getId());
    }

    private static void place(MassEntity mass) {
        mass.setNoAi(true);
        mass.setDeltaMovement(Vec3.ZERO);
        mass.snapTo(EX, O.getY(), EZ + AHEAD, 0F, 0F);
    }

    private static void spawn() {
        massId = onServer(p -> {
            var mass = ModEntities.MASS.get().create(p.level(), EntitySpawnReason.COMMAND);
            place(mass);
            p.level().addFreshEntity(mass);
            return mass.getId();
        });
    }

    // the settings file as it was, with this one set: looked at every 2 seconds
    private static void setting(String key, boolean on) throws Exception {
        String base = (fileBefore == null ? "" : fileBefore).replaceAll("(?m)^" + key + "\\s*=.*\\n?", "");
        Files.writeString(file(), base + (base.isEmpty() || base.endsWith("\n") ? "" : "\n") + key + " = " + on + "\n");
        Files.setLastModifiedTime(file(), java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
    }

    // the flight's block and setting, the block seen by the client before the bullet
    private static void fly() throws Exception {
        Flight f = FLIGHTS.get(index);
        setting("npcShots", f.on);
        onServer(p -> {
            BulletServer.forgetWear();
            return p.level().setBlock(O.offset(0, 1, 6), f.wall, 3);
        });
        step = 20;
        until = now() + 50;
    }

    private static int now() {
        return Minecraft.getInstance().getSingleplayerServer().getTickCount();
    }

    private static <T> T onServer(java.util.function.Function<ServerPlayer, T> f) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        return server.submit(() -> f.apply(server.getPlayerList().getPlayers().getFirst())).join();
    }

    private static Path file() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(ReaimTimes.FILE);
    }

    private static void end() {
        step = 999;
        if (prepared) try {
            if (fileExisted) Files.writeString(file(), fileBefore);
            else Files.deleteIfExists(file());
        } catch (Exception e) {
            GunFeel.LOGGER.warn("[mass-stand] файл настроек не восстановлен", e);
        }
        ClientSmoke.finish();
    }

    private static void fail(String text) {
        check(false, text);
        end();
    }

    private static void check(boolean ok, String text) {
        GunFeel.LOGGER.info("[mass-stand] {} {}", ok ? "PASS" : "FAIL", text);
        ClientSmoke.check(ok, "MASS: " + text);
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
