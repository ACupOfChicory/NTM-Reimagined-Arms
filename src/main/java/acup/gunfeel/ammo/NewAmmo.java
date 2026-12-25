package acup.gunfeel.ammo;

import java.util.List;
import java.util.function.Predicate;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.registration.Registrar;
import com.hbm.registration.RegistryHandle;

import acup.gunfeel.NtmApi;
import acup.gunfeel.ModRegistrar;
import acup.gunfeel.host.AmmoCatalog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * What the mod's rounds for NTM's guns share (the shock shell's way, ShockAmmo): an item of the mod's own in NTM's
 * weapons tab, and its config put into the magazines of the guns that take a given NTM round, at the common setup (on
 * both sides in the same order, so the configs' ids agree).
 */
public final class NewAmmo extends NewAmmoBase {
    private NewAmmo() {
    }

    /** an item of the mod's, {@code ntmgunfeel:<name>}, a stack of 64, in NTM's weapons tab */
    static RegistryHandle<Item> item(IEventBus modBus, String name) {
        ModRegistrar.subscribe(modBus);
        RegistryHandle<Item> h = Registrar.registerItem(ModRegistrar.NAMESPACE + ":" + name, Item::new, () -> new Item.Properties().stacksTo(64));
        ResourceKey<CreativeModeTab> weapons = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath("hbm", "weapons"));
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(weapons)) e.accept(new ItemStack(h.get()));
        });
        return h;
    }

    /**
     * {@code config} into every magazine (of a single type) of the guns {@code gun} picks whose ammo {@code takes}
     * accepts; how many magazines
     */
    static int addTo(BulletConfig config, Predicate<GunBaseNTItem> gun, Predicate<List<BulletConfig>> takes) {
        int n = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof GunBaseNTItem g) || !gun.test(g)) continue;
            // the gun's own configs (stacks cannot be made yet at the common setup)
            ItemStack stack = NtmApi.unfitted();
            for (int c = 0; c < g.getConfigCount(); c++) {
                for (Receiver rec : NtmApi.receivers(g.getConfig(stack, c), stack)) {
                    Magazine<?> mag = rec.getMagazine(stack);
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
     * BulletMK4Renderer's by its config): a Duplex round its calibre's SP, the rubber slug and the shock shell (one shot
     * each) the 12 gauge slug, the nuclear .50 the .50 SP; any other round (or null) itself
     */
    public static BulletConfig lookalike(BulletConfig c) {
        return (BulletConfig) NewAmmoBase.lookalike(c);
    }

    /** as lookalike, for what the round does in water (by its ammo's name): the nuclear .50 stays itself (no SP there) */
    public static BulletConfig waterLike(BulletConfig c) {
        return (BulletConfig) NewAmmoBase.waterLike(c);
    }

    /** a round of the mod's that leaves no hole where it hits: the rubber slug (it bounces off), the shock shell, the nuclear .50 (it goes off) */
    public static boolean noHole(BulletConfig c) {
        return NewAmmoBase.noHole(c);
    }

    /** the gun's id path ("gun_amat"), or "" */
    static String gunId(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "" : id.getPath();
    }

    /** 26.2's live catalog; constructing it reads no game state. */
    public static final class Reads implements AmmoCatalog {
        @Override public Object duplex556() { return Duplex.r556(); }
        @Override public Object duplex762() { return Duplex.r762(); }
        @Override public boolean rubber(Object round) { return RubberSlug.is((BulletConfig) round); }
        @Override public Object shock() { return acup.gunfeel.shock.ShockAmmo.config(); }
        @Override public boolean nuclear(Object round) { return NuclearBmg.is((BulletConfig) round); }
        @Override public Object sp556() { return XFactory556mm.r556_sp; }
        @Override public Object sp762() { return XFactory762mm.r762_sp; }
        @Override public Object slug() { return XFactory12ga.g12_slug; }
        @Override public Object sp50() { return XFactory50.bmg50_sp; }
    }
}
