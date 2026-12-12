package acup.gunfeel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmoSecret;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Every NTM gun with every round its receivers take, as the game has them, in the columns and with the ids of 26.2's
 * GunDump, so the two files can be set side by side (26.2's is in src/test/gundata). A dev run's only.
 */
public final class GunDump {
    static final List<String> COLUMNS = List.of("gun", "config", "receiver", "ammo", "baseDamage", "split", "damageMult",
            "projectilesMin", "projectilesMax", "headshotMult", "thresholdNegation", "piercing", "spreadInnate", "spreadAmmoMult",
            "ammoSpread", "spreadHipfire", "spreadDurability", "velocity", "delayAfterFire", "roundsPerCycle", "auto", "durability",
            "type");

    private GunDump() {
    }

    public static void write(Path file) throws IOException {
        List<String> out = new ArrayList<>();
        out.add(String.join("\t", COLUMNS));
        out.addAll(lines());
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Files.write(file, out, StandardCharsets.UTF_8);
    }

    /** the file's lines in their order, the columns' names left out */
    public static List<String> lines() {
        List<String> lines = new ArrayList<>();
        for (Object item : Item.itemRegistry) {
            if (!(item instanceof ItemGunBaseNT gun)) continue;
            String id = ItemNames.of(gun);
            ItemStack stack = new ItemStack(gun);
            for (int c = 0; c < gun.getConfigCount(); c++) {
                GunConfig cfg = gun.getConfig(stack, c);
                Receiver[] recs = cfg.getReceivers(stack);
                for (int r = 0; r < recs.length; r++) {
                    Receiver rec = recs[r];
                    for (BulletConfig b : NtmGunsPort.accepted(rec.getMagazine(stack))) {
                        List<String> f = new ArrayList<>();
                        f.add(id);
                        f.add(Integer.toString(c));
                        f.add(Integer.toString(r));
                        f.add(ammo(b.ammo));
                        f.add(num(rec.getBaseDamage(stack)));
                        f.add(num(rec.getSplitProjectiles(stack)));
                        f.add(num(b.damageMult));
                        f.add(Integer.toString(b.projectilesMin));
                        f.add(Integer.toString(b.projectilesMax));
                        f.add(num(b.headshotMult));
                        f.add(num(b.armorThresholdNegation));
                        f.add(num(b.armorPiercingPercent));
                        f.add(num(rec.getInnateSpread(stack)));
                        f.add(num(rec.getAmmoSpread(stack)));
                        f.add(num(b.spread));
                        f.add(num(rec.getHipfireSpread(stack)));
                        f.add(num(rec.getDurabilitySpread(stack)));
                        f.add(num(b.velocity));
                        f.add(Integer.toString(rec.getDelayAfterFire(stack)));
                        f.add(Integer.toString(rec.getRoundsPerCycle(stack)));
                        f.add(Boolean.toString(rec.getRefireOnHold(stack)));
                        f.add(num(cfg.getDurability(stack)));
                        f.add(b.pType.name());
                        lines.add(String.join("\t", f));
                    }
                }
            }
        }
        lines.sort(null);
        return lines;
    }

    /** the round's item as 26.2 has it: there each of NTM's ammo is an item of its own, here a meta of one item */
    private static String ammo(ComparableStack ammo) {
        if (ammo == null) return "-";
        String id = ItemNames.of(ammo.item);
        if (ammo.item == ModItems.ammo_standard) return id + "_" + EnumAmmo.values()[ammo.meta].name().toLowerCase(Locale.ROOT);
        if (ammo.item == ModItems.ammo_secret) return id + "_" + EnumAmmoSecret.values()[ammo.meta].name().toLowerCase(Locale.ROOT);
        if (ammo.item == ModItems.ammo_fireext && ammo.meta > 0) return id + (ammo.meta == 1 ? "_foam" : "_sand");
        return ammo.meta == 0 ? id : id + ":" + ammo.meta;
    }

    private static String num(float v) {
        return BlockFacts.num(v);
    }
}
