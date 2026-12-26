package acup.gunfeel;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.ArtilleryRocketEntity;
import com.hbm.entity.projectile.ArtilleryShellEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.AmmoArtyItem.ArtilleryShellType;
import com.hbm.items.weapon.AmmoHIMARSItem.HIMARSRocketType;
import com.hbm.items.weapon.sedna.factory.XFactory40mm;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * NTM's turrets under fire (TurretHealth): what a bullet, a beam, a fragment and a blow take of one, on the server. A
 * blast's part is TurretBlasts'. At nothing left it breaks: no item, its rounds and its chip fall out. Only while the
 * one door is open (HurtDoor); shut, a turret is NTM's, broken by a blast that breaks its block and by nothing else.
 */
public final class TurretHits {
    private TurretHits() {
    }

    private static final String NONE = "";
    private static final Map<Block, String> NAMES = new ConcurrentHashMap<>();

    /** NTM's name of the turret, {@code turret_chekhov}; null: no turret of the table's names */
    static @Nullable String name(BlockEntity be) {
        String name = NAMES.computeIfAbsent(be.getBlockState().getBlock(), block -> {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            return id != null && id.getNamespace().equals("hbm") && id.getPath().startsWith("turret_") && TurretNames.known(id.getPath()) ? id.getPath() : NONE;
        });
        return name.isEmpty() ? null : name;
    }

    /** what it stands, in NTM's damage; 0: it has no health, now or at all */
    public static double whole(BlockEntity be) {
        String name = name(be);
        return name == null || !HurtDoorBase.on() ? 0 : TurretHealth.whole(HurtNumbers.get(), name);
    }

    /** null: it has no health */
    public static @Nullable TurretHealth health(BlockEntity be) {
        double whole = whole(be);
        if (!(whole > 0)) return null;
        TurretWear wear = TurretWear.of(be);
        return TurretHealth.standing(whole, wear.lost(), wear.hitAt());
    }

    /** the turret with health whose block or cell stands at {@code pos}, or null */
    static @Nullable BlockEntity at(Level level, BlockPos pos) {
        if (!HurtDoorBase.on()) return null;
        BlockState state = level.getBlockState(pos);
        BlockPos core = Cells.core(level, pos, state);
        BlockEntity be = core == null ? null : level.getBlockEntity(core);
        return be != null && whole(be) > 0 ? be : null;
    }

    private static @Nullable BlockEntity hit(Level level, BlockHitResult hit) {
        return hit instanceof TurretHulls.TurretHit hull ? hull.turret : at(level, hit.getBlockPos());
    }

    // the last shot that went into each turret and through its plate: its other cells are the same hit
    private record Through(int shot, long tick) {
    }

    private static final Map<BlockEntity, Through> THROUGH = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * A shot of {@code damage} stops at {@code hit}. -1: no turret with health there, the caller goes on; else as
     * BulletServer.blockHit: 0 it stands, 1 it broke, the shot spent on it either way.
     */
    static int shot(ServerLevel level, int id, @Nullable Entity owner, double damage, BlockHitResult hit) {
        BlockEntity turret = hit(level, hit);
        if (turret == null) return -1;
        Through before = THROUGH.get(turret);
        if (before != null && before.shot == id && before.tick == level.getGameTime()) return 0;
        return take(level, turret, owner, TurretHealth.How.SHOT, damage, id) ? 1 : 0;
    }

    /** what the round itself brings where it stops: one that goes off its blast alone (TurretBlasts), a HEAT its jet as well */
    static double direct(BulletBaseMK4Entity bullet) {
        var impact = bullet.config == null ? null : bullet.config.onImpact;
        if (impact == null) return bullet.damage;
        return impact == XFactoryRocket.LAMBDA_STANDARD_EXPLODE_HEAT || impact == XFactory40mm.LAMBDA_STANDARD_EXPLODE_HEAT ? bullet.damage * TurretHealth.JET : 0;
    }

    /** a shot went through a cell of a turret's plate; false: no turret with health there */
    static boolean through(ServerLevel level, int id, @Nullable Entity owner, double damage, BlockHitResult hit) {
        BlockEntity turret = hit(level, hit);
        if (turret == null) return false;
        Through now = new Through(id, level.getGameTime());
        if (!now.equals(THROUGH.put(turret, now))) take(level, turret, owner, TurretHealth.How.SHOT, damage, id);
        return true;
    }

    /** {@code damage} of NTM's comes to the turret; true: it broke. Whoever may not break the block does not hurt it. */
    static boolean take(ServerLevel level, BlockEntity turret, @Nullable Entity by, TurretHealth.How how, double damage, int id) {
        TurretHealth health = turret.isRemoved() ? null : health(turret);
        double taken = TurretHealth.taken(how, damage);
        if (health == null || !(taken > 0)) return false;
        BlockPos pos = turret.getBlockPos();
        BlockState state = turret.getBlockState();
        if (!BulletServer.mayBreak(level, by, pos, state)) {
            if (TestLog.server) TestLog.s(id, "turret", "block", state, "pos", pos, "how", how, "result", "protected");
            return false;
        }
        TurretHealth after = health.hit(taken, level.getGameTime());
        if (TestLog.server) TestLog.s(id, "turret", "block", state, "pos", pos, "how", how, "damage", damage, "taken", taken,
                "lost", after.lost(), "whole", after.whole(), "result", after.broken() ? "broke" : "stands");
        if (!after.broken()) {
            TurretWear.set(turret, new TurretWear(after.lost(), after.hitAt()));
            return false;
        }
        // NTM's own removal takes the cells and spills what is in it
        level.destroyBlock(pos, false, by);
        return true;
    }

    /** a siege turret's shell or rocket goes off: all it hurts is by its name and by a turret (HurtDoor) */
    public static void lands(Object shell, Runnable impact) {
        String name = !HurtDoorBase.on() ? null : shell instanceof ArtilleryShellEntity arty ? TurretNames.siege("turret_arty", arty.getShell().name)
                : shell instanceof ArtilleryRocketEntity rocket ? TurretNames.siege("turret_himars", "himars_" + rocket.getRocket().name) : null;
        if (name == null) impact.run();
        else HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.turret(name, true), true, 1, null, HurtFires.Behind.TURRET), impact);
    }

    /** the rounds of the two siege turrets by the names {@link #lands} gives their hits (HurtNamesCheck) */
    static java.util.Set<String> siegeRounds() {
        var out = new java.util.HashSet<String>();
        for (ArtilleryShellType type : ArtilleryShellType.values()) round(out, TurretNames.siege("turret_arty", type.name));
        for (HIMARSRocketType type : HIMARSRocketType.values()) round(out, TurretNames.siege("turret_himars", "himars_" + type.name));
        return out;
    }

    private static void round(java.util.Set<String> out, @Nullable String shot) {
        if (shot != null) out.add(shot.substring(shot.indexOf('.') + 1));
    }

    static void register() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, false, PlayerInteractEvent.LeftClickBlock.class, TurretHits::blow);
    }

    // a blow of the hand or of what it holds; a tool that digs the block digs it, as before
    private static void blow(PlayerInteractEvent.LeftClickBlock e) {
        Player player = e.getEntity();
        if (e.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START || !(e.getLevel() instanceof ServerLevel level) || player.isCreative()
                || !player.mayBuild() || e.getItemStack().isCorrectToolForDrops(level.getBlockState(e.getPos()))) return;
        BlockEntity turret = at(level, e.getPos());
        if (turret == null) return;
        // as the game counts a blow at a creature: one struck too soon is weak
        double swing = player.getAttackStrengthScale(0.5F);
        take(level, turret, player, TurretHealth.How.BLOW, player.getAttributeValue(Attributes.ATTACK_DAMAGE) * (0.2 + 0.8 * swing * swing), player.getId());
    }

    /** the client: the line of the turret's item that has lost something */
    static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) {
        TurretWear wear = e.getItemStack().get(TurretWear.ITEM.get());
        if (wear == null || !HurtDoorBase.on()) return;
        Identifier id = BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem());
        double whole = TurretHealth.whole(HurtNumbers.get(), id.getPath());
        if (whole > 0) e.getToolTip().add(line(TurretHealth.standing(whole, wear.lost(), wear.hitAt())).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** "Strength: 180 / 249" */
    public static net.minecraft.network.chat.MutableComponent line(TurretHealth health) {
        return Component.translatable("ntmgunfeel.turret.strength", health.shownLeft(), health.shownWhole());
    }
}
