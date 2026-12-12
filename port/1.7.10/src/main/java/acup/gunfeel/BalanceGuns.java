package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.config.RunningConfig.ConfigWrapper;
import com.hbm.items.ItemAmmoEnums.Ammo240Shell;
import com.hbm.items.ItemAmmoEnums.AmmoFireExt;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmoSecret;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.GunBalance;
import acup.gunfeel.mixins.late.BalanceReceiver;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The balance's gun damage (server setting balanceGuns): a shot of an NTM gun does NTM's damage times its gun and ammo's
 * mult, and its ammo's armour threshold negation and piercing get the pair's additions (BalanceGunsRule, the table
 * {@code ntmgunfeel-balance-guns.tsv}). On another game's server the client goes by that server's table
 * (ServerSettings), its own file aside.
 *
 * <p>Put where a gun's shot is made (the bullet's and the beam's shot constructors: NTM's standard fire, the Tau's
 * charged shot, the accelerators'): the shooter's gun is the one in its hand. Everything NTM works out of the shot's
 * damage goes with it: the hit, an explosive round's blast, a beam's. Submunitions (made from a shot's damage) are not
 * multiplied again. The pair's additions go with the shot's own hits only. Whoever fires: players, NTM's mobs, AI bots.
 *
 * <p>A gun's own line changes its receivers (the pause after a shot, auto fire, the magazine, the base damage) on
 * both sides; the setting turns them back.
 *
 * <p>Of 1.7.10's own: NTM 1.7.10 lets hbmServer.json set some guns' base damage (GUN_*_DAMAGE), so a base of ours goes up
 * and down with it ({@link Bases}); and Morning Glory's three rounds have a far higher armour threshold than 26.2's, the
 * one the table was made for ({@link #emeralds}).
 */
public final class BalanceGuns extends BalanceGunsBase {
    private BalanceGuns() {
    }

    // ---------------------------------------------------------------- the table

    static String gunName(Item item) {
        return BalanceGunsBase.gunName(item);
    }

    public static String ammoName(BulletConfig b) {
        return BalanceGunsBase.ammoName(b);
    }

    /** what the pair does to a shot of {@code gun} with {@code ammo}, whether the setting is on or not */
    static BalanceGunsRule.Shot pair(Item gunItem, BulletConfig ammo) {
        return BalanceGunsBase.pair(gunItem, ammo);
    }

    /**
     * a shot of {@code gunItem}'s with {@code from} as heavy as one with {@code as}: the share of its damage that makes
     * it so (the ammo's own and the table's), 1 when the balance is off
     */
    static float as(Item gunItem, BulletConfig from, BulletConfig as) {
        return BalanceOn.damage() ? BalanceGunsBase.as(gunItem, from, as) : 1F;
    }

    /** where a gun's ammo got its numbers (BalanceGunsRule.Resolved.from), after a shot or pair() */
    static Map<String, BalanceGunsRule.Resolved> from(Item gunItem) {
        return BalanceGunsBase.from(gunItem);
    }

    /** the gun a shot of {@code shooter}'s comes from: the NTM gun in its hand, or null */
    static Item gunOf(EntityLivingBase shooter) {
        return (Item) BalanceGunsBase.gunOf(shooter);
    }

    /** NTM's accepted rounds of a magazine, its own list (a fuel tank's and an engine's: none) */
    private static List<BulletConfig> accepted(IMagazine<?> mag) {
        if (mag instanceof MagazineSingleTypeBase s) return s.acceptedBullets;
        if (mag instanceof MagazineBelt b) return b.acceptedBullets;
        return List.of();
    }

    /**
     * a stack's item as 26.2 names it: NTM 1.7.10 keeps a kind of ammo in the damage value where 26.2 has an item of its
     * own (hbm:ammo_standard 5 is hbm:ammo_standard_&lt;the enum's name&gt;)
     */
    static String idOf(ItemStack stack) {
        Item item = stack.getItem();
        String raw = Item.itemRegistry.getNameForObject(item);
        if (raw == null) return "minecraft:air";
        String id = ItemNames.canonical(raw);
        int meta = stack.getItemDamage();
        if (item == ModItems.ammo_standard) return kind(id, EnumAmmo.values(), meta);
        if (item == ModItems.ammo_secret) return kind(id, EnumAmmoSecret.values(), meta);
        // the first of these two is the plain item on 26.2
        if (meta == 0) return id;
        if (item == ModItems.ammo_shell) return kind(id, Ammo240Shell.values(), meta);
        if (item == ModItems.ammo_fireext) return kind(id, AmmoFireExt.values(), meta);
        return item.getHasSubtypes() ? id + "_" + meta : id;
    }

    private static String kind(String id, Enum<?>[] kinds, int meta) {
        return id + "_" + (meta >= 0 && meta < kinds.length ? kinds[meta].name().toLowerCase(java.util.Locale.ROOT) : String.valueOf(meta));
    }

    /** The table's live game and NTM reads. An item's id is its name in 26.2's form. */
    static final class Reads implements GunBalance {
        @Override public Object itemId(Object item) {
            String raw = Item.itemRegistry.getNameForObject(item);
            return raw == null ? null : ItemNames.canonical(raw);
        }
        @Override public Object stackId(Object stack) { return idOf((ItemStack) stack); }
        @Override public String namespace(Object id) { return ((String) id).substring(0, ((String) id).indexOf(':')); }
        @Override public String path(Object id) { return ((String) id).substring(((String) id).indexOf(':') + 1); }
        @Override public boolean isGun(Object item) { return item instanceof ItemGunBaseNT; }
        @Override public Object freshStack(Object item) { return new ItemStack((Item) item); }
        @Override public void walk(Object item, Object rawStack, Walk visit, List<Object> out, Map<Object, Float> click) {
            ItemGunBaseNT gun = (ItemGunBaseNT) item;
            ItemStack stack = (ItemStack) rawStack;
            for (int c = 0; c < gun.getConfigCount(); c++) {
                GunConfig config = gun.getConfig(stack, c);
                for (Receiver rec : config.getReceivers(stack)) {
                    for (BulletConfig b : accepted(rec.getMagazine(stack))) {
                        if (!visit.begin(b, out, click)) continue;
                        float damage = visit.damage(b, rec.getBaseDamage(stack), this);
                        visit.finish(b, damage, rec.getSplitProjectiles(stack), click);
                    }
                }
            }
        }
        @Override public Object ammoItem(Object ammo) {
            var a = ((BulletConfig) ammo).ammo;
            return a == null ? null : a.item;
        }
        @Override public Object ammoStack(Object ammo) { return ((BulletConfig) ammo).ammo.toStack(); }
        @Override public int ammoId(Object ammo) { return ((BulletConfig) ammo).id; }
        @Override public boolean empty(Object stack) {
            return stack == null || ((ItemStack) stack).getItem() == null || ((ItemStack) stack).stackSize <= 0;
        }
        // the empty hand is a null stack
        @Override public Object item(Object stack) { return stack == null ? null : ((ItemStack) stack).getItem(); }
        @Override public float damageMult(Object ammo) { return ((BulletConfig) ammo).damageMult; }
        @Override public int min(Object ammo) { return ((BulletConfig) ammo).projectilesMin; }
        @Override public int max(Object ammo) { return ((BulletConfig) ammo).projectilesMax; }
        @Override public Object mainHand(Object shooter) { return ((EntityLivingBase) shooter).getHeldItem(); }
        // 1.7.10 has no off hand
        @Override public Object offHand(Object shooter) { return null; }
        @Override public void fired(Object projectile, Object shooter, Object gun, Object ammo) {
            if (scheme()) BalanceFinalBase.fired(projectile, EntityBody.of((EntityLivingBase) shooter), gun, ammo, BalanceFinalBase.ShotsPort.READS, BalanceFinalBase::on);
        }
        @Override public void warnPair(Object gun, Object ammo, RuntimeException error) {
            LOGGER.warn("The balance's gun table: no numbers for {} with config {}", gun, ((BulletConfig) ammo).id, error);
        }
        @Override public Object gun(String name) { return Item.itemRegistry.getObject("hbm:item.gun_" + name); }
        // 1.7.10's items are whole once registered
        @Override public boolean bound(Object item) { return true; }
        @Override public int configCount(Object gun) { return ((ItemGunBaseNT) gun).getConfigCount(); }
        @Override public Object[] receivers(Object gun, Object stack, int index) {
            return ((ItemGunBaseNT) gun).getConfig((ItemStack) stack, index).getReceivers((ItemStack) stack);
        }
        @Override public Object magazine(Object receiver) { return ((BalanceReceiver) receiver).balance$magazine(); }
        @Override public boolean singleMagazine(Object magazine) { return magazine instanceof MagazineSingleTypeBase; }
        @Override public int delay(Object receiver) { return ((BalanceReceiver) receiver).balance$delay(); }
        @Override public boolean auto(Object receiver) { return ((BalanceReceiver) receiver).balance$auto(); }
        @Override public float damage(Object receiver) { return Bases.get((BalanceReceiver) receiver); }
        @Override public int capacity(Object magazine) { return ((MagazineSingleTypeBase) magazine).capacity; }
        @Override public void delay(Object receiver, int value) { ((BalanceReceiver) receiver).balance$setDelay(value); }
        @Override public void auto(Object receiver, boolean value) { ((BalanceReceiver) receiver).balance$setAuto(value); }
        @Override public void damage(Object receiver, float value) { Bases.set((BalanceReceiver) receiver, value); }
        @Override public void capacity(Object magazine, int value) { ((MagazineSingleTypeBase) magazine).capacity = value; }
    }

    /** the final scheme's reads are there (their port comes with the damage part): without them no shot has its pair */
    static boolean scheme() {
        return BalanceFinalBase.ShotsPort.READS != FinalShots.MISSING;
    }

    // ---------------------------------------------------------------- a shot

    /**
     * A shot of {@code shooter}'s with {@code ammo} has been made with NTM's damage {@code damage}: its damage after the
     * balance; the projectile keeps the pair's additions.
     */
    public static float shot(Entity projectile, EntityLivingBase shooter, BulletConfig ammo, float damage) {
        return BalanceOn.damage() ? BalanceGunsBase.shot(projectile, shooter, ammo, damage) : damage;
    }

    /**
     * the pair's under= (the line's own numbers on every set) on a set of {@code tier} as changes to the hit, {damage
     * share, neg added, pen added} (the shot left with the line's mult, neg and pen); null for none
     */
    public static float[] underOf(Entity direct, int tier) {
        return BalanceGunsBase.underOf(direct, tier);
    }

    /**
     * a hit's additions to its threshold negation and piercing, its floor and the tier the floor counts from (the
     * projectile's, when it is a balanced shot)
     */
    public static float[] extra(Entity direct) {
        return BalanceGunsBase.extra(direct);
    }

    /**
     * the table's floor of the hit's shot on a set of {@code tier} (1: none, or a tier below the pair's), times
     * balanceArmorTierFloor's share for the pair's tier on that set's (no less than the table's least floor)
     */
    public static float floorOf(Entity direct, int tier) {
        return BalanceGunsBase.floorOf(direct, tier);
    }

    /** the tooltip's mult of an ammo in a gun (1 with the setting off) */
    public static float tooltipMult(Item gun, BulletConfig ammo) {
        return BalanceOn.damage() ? BalanceGunsBase.tooltipMult(gun, ammo) : 1F;
    }

    // ---------------------------------------------------------------- the receivers

    /**
     * The receivers as the setting and the table have them (called every tick on both sides; cheap when nothing changed),
     * and 1.7.10's own two: the bases that follow hbmServer.json, Morning Glory's rounds.
     */
    public static void sync() {
        // core's sync holds the same lock
        synchronized (BalanceGunsBase.class) {
            BalanceGunsBase.sync();
            Bases.follow();
            emeralds(on() && !BalanceOn.compatibility());
        }
    }

    /**
     * A receiver's base damage. NTM 1.7.10 adds the gun's number of hbmServer.json to the receiver's own field, which is 0
     * for such a gun; the balance's base is for NTM's default, so it is taken times the number's share of its default
     * (GUN_MORNING_GLORY_DAMAGE twice as high: ours is too), and the field gets what makes the sum that. All numbers here
     * are bases at NTM's defaults.
     */
    static final class Bases {
        /** NTM's defaults, which it does not keep: noted before it reads its file (its post-init) */
        private static final Map<ConfigWrapper<?>, Float> DEFAULTS = new IdentityHashMap<>();
        /** the bases of ours on receivers with a number in hbmServer.json */
        private static final Map<BalanceReceiver, Kept> KEPT = new IdentityHashMap<>();

        private static final class Kept {
            final float own;
            float wanted, config;
            boolean compatibility;

            Kept(float own) {
                this.own = own;
            }
        }

        private Bases() {
        }

        /** the defaults of every gun there is; after NTM has made its guns, before it reads hbmServer.json */
        static void note() {
            synchronized (BalanceGunsBase.class) {
                for (Object o : Item.itemRegistry) {
                    if (!(o instanceof ItemGunBaseNT gun)) continue;
                    ItemStack stack = new ItemStack(gun);
                    for (int c = 0; c < gun.getConfigCount(); c++)
                        for (Receiver r : gun.getConfig(stack, c).getReceivers(stack)) of(((BalanceReceiver) r).balance$config());
                }
            }
        }

        // a gun made later than note(): its number as it is now
        private static float of(ConfigWrapper<Float> config) {
            return config == null ? 0F : DEFAULTS.computeIfAbsent(config, w -> config.get());
        }

        static float get(BalanceReceiver rec) {
            Kept k = KEPT.get(rec);
            return k != null ? k.wanted : rec.balance$damage() + of(rec.balance$config());
        }

        static void set(BalanceReceiver rec, float base) {
            ConfigWrapper<Float> config = rec.balance$config();
            if (config == null) {
                rec.balance$setDamage(base);
                return;
            }
            Kept k = KEPT.get(rec);
            float own = k != null ? k.own : rec.balance$damage();
            // NTM's base again
            if (base == own + of(config)) {
                if (KEPT.remove(rec) != null) rec.balance$setDamage(own);
                return;
            }
            if (k == null) KEPT.put(rec, k = new Kept(own));
            k.wanted = base;
            apply(rec, k);
        }

        private static void apply(BalanceReceiver rec, Kept k) {
            ConfigWrapper<Float> config = rec.balance$config();
            float now = config.get(), def = of(config);
            k.config = now;
            k.compatibility = BalanceOn.compatibility();
            rec.balance$setDamage(k.compatibility ? k.own : (def == 0F ? k.wanted : k.wanted * now / def) - now);
        }

        /** hbmServer.json read again (NTM's command): the bases of ours after it */
        static void follow() {
            if (KEPT.isEmpty()) return;
            for (Map.Entry<BalanceReceiver, Kept> e : KEPT.entrySet()) {
                Kept k = e.getValue();
                if (k.config != e.getKey().balance$config().get() || k.compatibility != BalanceOn.compatibility()) apply(e.getKey(), k);
            }
        }
    }

    /** 26.2's armour thresholds of Morning Glory's rounds (NTM 1.7.10: 50, 50, 75) */
    private static final float[] EMERALD = {10F, 10F, 15F};
    /** NTM's own thresholds while ours are on, null otherwise */
    private static float[] emeraldsOwn;

    private static void emeralds(boolean want) {
        if (want == (emeraldsOwn != null)) return;
        BulletConfig[] rounds = {XFactoryEnergy.energy_emerald, XFactoryEnergy.energy_emerald_ir, XFactoryEnergy.energy_emerald_overcharge};
        float[] own = emeraldsOwn, kept = new float[rounds.length];
        for (int i = 0; i < rounds.length; i++) {
            if (rounds[i] == null) continue;
            kept[i] = rounds[i].armorThresholdNegation;
            rounds[i].armorThresholdNegation = want ? EMERALD[i] : own[i];
        }
        emeraldsOwn = want ? kept : null;
    }

    // ---------------------------------------------------------------- ticks

    static void register() {
        FMLCommonHandler.instance().bus().register(new Ticks());
    }

    /** Both sides' end of tick (the client's too: it draws and predicts by its own receivers and recipes). */
    public static final class Ticks {
        @SubscribeEvent
        public void server(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END) tick();
        }

        @SubscribeEvent
        public void client(TickEvent.ClientTickEvent e) {
            if (e.phase == TickEvent.Phase.END) tick();
        }

        private static void tick() {
            if (acup.gunfeel.compat.Feature.BALANCE.on()) sync();
            BalanceRecipes.sync();
            GunMechanismRecipes.sync();
        }
    }
}
