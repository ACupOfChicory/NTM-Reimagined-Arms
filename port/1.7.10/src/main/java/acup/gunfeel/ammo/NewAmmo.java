package acup.gunfeel.ammo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.main.MainRegistry;

import acup.gunfeel.ItemNames;
import acup.gunfeel.host.AmmoCatalog;
import acup.gunfeel.shock.ShockAmmo;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * What the mod's rounds for NTM's guns share (26.2: NewAmmo): an item of the mod's own in NTM's weapons tab, made as the
 * game loads, and its config put into the magazines of the guns that take a given NTM round, once every item is there
 * (the mod's init, on both sides in the same order, so the configs' ids agree).
 */
public final class NewAmmo extends NewAmmoBase {
    private static final List<Item> OURS = new ArrayList<>();

    private NewAmmo() {
    }

    /** an item of the mod's, {@code ntmgunfeel:<name>}, a stack of 64, in NTM's weapons tab */
    public static Item item(String name) {
        Item item = new Item().setUnlocalizedName("ntmgunfeel." + name).setTextureName("ntmgunfeel:" + name).setCreativeTab(MainRegistry.weaponTab);
        GameRegistry.registerItem(item, name);
        OURS.add(item);
        return item;
    }

    /** the mod's rounds' items (26.2: the tag ntmgunfeel:ammo_bag) */
    static List<Item> items() {
        return Collections.unmodifiableList(OURS);
    }

    /**
     * {@code config} into every magazine (of a single type) of the guns {@code gun} picks whose ammo {@code takes}
     * accepts; how many magazines
     */
    public static int addTo(BulletConfig config, Predicate<ItemGunBaseNT> gun, Predicate<List<BulletConfig>> takes) {
        int n = 0;
        for (Object item : Item.itemRegistry) {
            if (!(item instanceof ItemGunBaseNT g) || !gun.test(g)) continue;
            ItemStack stack = new ItemStack(g);
            for (int c = 0; c < g.getConfigCount(); c++) {
                Receiver[] receivers = g.getConfig(stack, c).getReceivers(stack);
                if (receivers == null) continue;
                for (Receiver rec : receivers) {
                    IMagazine<?> mag = rec.getMagazine(stack);
                    // a single type's magazine or a belt (the miniguns'): both keep their list of rounds
                    List<BulletConfig> acc = mag instanceof MagazineSingleTypeBase s ? s.acceptedBullets
                            : mag instanceof MagazineBelt b ? b.acceptedBullets : null;
                    if (acc != null && takes.test(acc) && !acc.contains(config)) {
                        acc.add(config);
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /**
     * NTM's round one of the mod's looks like where a thing is found by the round itself (NTM's tracer for it,
     * RenderBulletMK4's by its config): a Duplex round its calibre's SP, the rubber slug and the shock shell (one shot
     * each) the 12 gauge slug, the nuclear .50 the .50 SP; any other round (or null) itself
     */
    public static @Nullable BulletConfig lookalike(@Nullable BulletConfig c) {
        return (BulletConfig) NewAmmoBase.lookalike(c);
    }

    /** as lookalike, for what the round does in water (by its ammo's name): the nuclear .50 stays itself (no SP there) */
    public static @Nullable BulletConfig waterLike(@Nullable BulletConfig c) {
        return (BulletConfig) NewAmmoBase.waterLike(c);
    }

    /** a round of the mod's that leaves no hole where it hits: the rubber slug (it bounces off), the shock shell, the nuclear .50 (it goes off) */
    public static boolean noHole(@Nullable BulletConfig c) {
        return NewAmmoBase.noHole(c);
    }

    /** the gun's id path ("gun_amat"), or "" */
    static String gunId(Item item) {
        String id = ItemNames.of(item);
        return id == null ? "" : id.substring(id.indexOf(':') + 1);
    }

    /** 1.7.10's catalog for core; constructing it reads no game state. */
    public static final class Reads implements AmmoCatalog {
        @Override public @Nullable Object duplex556() { return Duplex.r556(); }
        @Override public @Nullable Object duplex762() { return Duplex.r762(); }
        @Override public boolean rubber(@Nullable Object round) { return RubberSlug.is((BulletConfig) round); }
        @Override public @Nullable Object shock() { return ShockAmmo.config(); }
        @Override public boolean nuclear(@Nullable Object round) { return NuclearBmg.is((BulletConfig) round); }
        @Override public Object sp556() { return XFactory556mm.r556_sp; }
        @Override public Object sp762() { return XFactory762mm.r762_sp; }
        @Override public Object slug() { return XFactory12ga.g12_slug; }
        @Override public Object sp50() { return XFactory50.bmg50_sp; }
    }
}
