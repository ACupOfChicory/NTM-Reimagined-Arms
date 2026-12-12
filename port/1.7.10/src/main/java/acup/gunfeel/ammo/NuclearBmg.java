package acup.gunfeel.ammo;

import org.jspecify.annotations.Nullable;

import com.hbm.config.ServerConfig;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.EntityProcessorCrossSmooth;
import com.hbm.explosion.vanillant.standard.PlayerProcessorStandard;
import com.hbm.items.ItemEnums.EnumCasingType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactoryCatapult;
import com.hbm.main.NTMSounds;
import com.hbm.particle.SpentCasing;
import com.hbm.saveddata.satellites.SatelliteDetector;

import acup.gunfeel.GunFeel;
import acup.gunfeel.nuke.MiniNukeCloud;
import acup.gunfeel.nuke.MiniWasteMutator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The nuclear .50 BMG (26.2: NuclearBmg): no damage of its own, wherever it hits (a block, a creature; point blank too)
 * it goes off as NTM's Fat Mine times NuclearRule.SCALE, breaking no blocks: the blast's hurt and knock on the
 * creatures, radiation, the cloud (NuclearFx) and the mini nuke's sound. Only the AMAT rifles take it (gun_amat, its
 * Subtlety and Penance), and each of its shots wears the rifle by a fixed share of its durability (NuclearRule.wear,
 * MixinNuclearWear) in place of NTM's wear a shot.
 */
public final class NuclearBmg {
    private static @Nullable Item item;
    private static @Nullable BulletConfig config;

    private NuclearBmg() {
    }

    public static void register() {
        item = NewAmmo.item("ammo_bmg50_nuclear");
    }

    public static @Nullable Item item() {
        return item;
    }

    public static @Nullable BulletConfig config() {
        return config;
    }

    public static boolean is(@Nullable BulletConfig c) {
        return c != null && c == config;
    }

    public static synchronized void setup() {
        if (config != null) return;
        config = new BulletConfig()
                .setItem(item)
                .setCasing(EnumCasingType.LARGE_STEEL, 1)
                .setDamage(0F)
                .setWear(0F)
                .setOnImpact(NuclearBmg::impact)
                .setCasing(new SpentCasing(SpentCasing.CasingType.BOTTLENECK).setColor(0x8C3B4F).setScale(1.5F).register("bmg50nuclear"));
        int mags = NewAmmo.addTo(config, g -> NuclearRule.shots(NewAmmo.gunId(g)) > 0, acc -> acc.contains(XFactory50.bmg50_sp));
        GunFeel.LOGGER.info("The nuclear .50: config {}, in {} magazines", config.id, mags);
    }

    // where it hits: the blast, a little off the face it hit (out of the block); not the shooter it leaves (NTM's own guard)
    private static void impact(EntityBulletBaseMK4 bullet, MovingObjectPosition mop) {
        boolean block = mop.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
        if (!block && bullet.ticksExisted < 3 && mop.entityHit == bullet.getThrower()) return;
        if (bullet.isDead || bullet.worldObj.isRemote) return;
        bullet.setDead();
        ForgeDirection dir = block ? ForgeDirection.getOrientation(mop.sideHit) : ForgeDirection.UP;
        blast(bullet.worldObj, mop.hitVec.xCoord + dir.offsetX * 0.25, mop.hitVec.yCoord + dir.offsetY * 0.25, mop.hitVec.zCoord + dir.offsetZ * 0.25);
    }

    /** the Fat Mine's blast (NTM's Landmine) times SCALE, no blocks broken, a nuke's waste laid */
    public static void blast(World level, double x, double y, double z) {
        float damage = NuclearRule.damage(ServerConfig.MINE_NUKE_DAMAGE.get());
        ExplosionVNT vnt = new ExplosionVNT(level, x, y, z, NuclearRule.size());
        // the blast breaks nothing, but what its rays reach dies as under a nuke (MiniWasteMutator)
        MiniWasteMutator.apply(vnt);
        vnt.setEntityProcessor(new EntityProcessorCrossSmooth(NuclearRule.MINE_NODE, damage).withRangeMod(NuclearRule.MINE_RANGE_MOD));
        vnt.setPlayerProcessor(new PlayerProcessorStandard());
        vnt.explode();
        XFactoryCatapult.incrementRad(level, x, y, z, NuclearRule.rad());
        SatelliteDetector.reportEvent(level, SatelliteDetector.DURATION_LOW, SatelliteDetector.BurstIntensity.LOW, x, z);
        NuclearFx.miniNuke(level, x, y, z, NuclearRule.size());
        level.playSoundEffect(x, y, z, NTMSounds.GUN_MINI_NUKE_EXPLOSION, NuclearRule.MINE_VOLUME, 0.9F);
        // the waste out past the blast, dying away at its edge, as a mini nuke's (MiniNukeCloud.lay)
        MiniNukeCloud.lay(level, x, y, z, NuclearRule.size());
    }

    /** the wear a shot of the round leaves on {@code stack}'s config {@code index} (MixinNuclearWear) */
    public static float wearAfter(ItemStack stack, GunConfig gun, int index) {
        return NuclearRule.wear(ItemGunBaseNT.getWear(stack, index), gun.getDurability(stack), NuclearRule.shots(NewAmmo.gunId(stack.getItem())));
    }

    /** whether the receiver would fire a nuclear round from a worn out gun: not that; the gun's other rounds fire as NTM has it */
    public static boolean blocked(@Nullable ItemStack stack, ItemGunBaseNT.@Nullable LambdaContext ctx, @Nullable Receiver rec) {
        if (config == null || stack == null || ctx == null || ctx.config == null || rec == null) return false;
        if (!is(rec.getMagazine(stack).getType(stack, ctx.inventory) instanceof BulletConfig c ? c : null)) return false;
        return NuclearRule.wornOut(ItemGunBaseNT.getWear(stack, ctx.configIndex), ctx.config.getDurability(stack));
    }
}
