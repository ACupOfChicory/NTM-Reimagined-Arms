package acup.gunfeel;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.items.armor.ArmorFSB;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.Body;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.potion.Potion;
import net.minecraft.util.Vec3;

/**
 * The balance's armour abilities (server settings abilities.*): what NTM's full sets give, cut to the set's tier.
 *
 * <ul>
 * <li>{@code abilities.mobilityCap}: Speed and Jump Boost by the set's tier: up to tier 6 Speed II and Jump I at most,
 * from tier 7 Speed III and Jump II;
 * <li>{@code abilities.strengthCap} (2): Strength at most II on every set; 0: NTM's;
 * <li>{@code abilities.bismuth}: the bismuth set is a tier 6 set, not a joke: Speed III, Jump II, Regeneration I, night
 * vision and two dashes (NTM: VII, VII, II, three); off: NTM's bismuth, not cut by the other two;
 * <li>{@code abilities.esp.players} (tier8 | off | all) and {@code abilities.esp.playerRange} (16): VATS and the
 * thermal vision of the sets show no players; with tier8 a tier 8 set's thermal vision (FAU, DNS) shows the ones it
 * sees within the range; all: NTM's (everyone through walls). A gun's thermal sight shows players as a tier 8 set.
 * </ul>
 * Everything else of the sets (haste, fire resistance, step, hard landing) is NTM's. 1.7.10's NTM keeps a set's effects
 * on its pieces (ArmorFSB), the chestplate says which set it is: the same list is shared by every piece, so the cut is
 * made where NTM puts an effect on (MixinArmorAbilities), not in the list.
 */
public final class ArmorAbilities extends ArmorAbilitiesBase {
    /** core's suits (26.2's names) by the pieces' names on 1.7.10 */
    private static final Map<String, String> SUITS = new HashMap<>();

    static {
        for (String suit : TIER.keySet()) SUITS.put(suit.toLowerCase(Locale.ROOT), suit);
        SUITS.put("dieselsuit", "DIESEL");
        SUITS.put("steamsuit", "DESH");
        SUITS.put("fau", "DIGAMMA");
    }

    private static final Sight<EntityLivingBase, Entity> SIGHT = new Sight<>() {
        @Override
        public boolean player(Entity e) {
            return e instanceof EntityPlayer;
        }

        @Override
        public double distance(EntityLivingBase viewer, Entity e) {
            Body a = EntityBody.of(viewer), b = EntityBody.of(e);
            double x = a.x() - b.x(), y = a.y() - b.y(), z = a.z() - b.z();
            return Math.sqrt(x * x + y * y + z * z);
        }

        // 26.2's hasLineOfSight: from eyes to eyes, what one walks through does not stop it (1.7.10's canEntityBeSeen
        // is stopped by grass, and takes the client's own player's eyes too high)
        @Override
        public boolean sees(EntityLivingBase viewer, Entity e) {
            if (viewer.worldObj != e.worldObj) return false;
            double[] from = new double[3], to = new double[3];
            EntityBody.of(viewer).eye(from);
            EntityBody.of(e).eye(to);
            return viewer.worldObj.func_147447_a(Vec3.createVectorHelper(from[0], from[1], from[2]), Vec3.createVectorHelper(to[0], to[1], to[2]),
                    false, true, false) == null;
        }
    };

    private ArmorAbilities() {
    }

    /**
     * The thermal vision (or a gun's thermal sight, {@code tier} {@link #GUN_SIGHT_TIER}) of {@code viewer} keeps the
     * outline of {@code ent}: anything but a player as in NTM, a player by {@link #thermalShows} (its distance and the
     * viewer's line of sight).
     */
    public static boolean thermalKeeps(String mode, double range, int tier, EntityLivingBase viewer, Entity ent) {
        return ArmorAbilitiesBase.thermalKeeps(mode, range, tier, viewer, ent, SIGHT);
    }

    /** VATS keeps the health bar of {@code ent}: anything but a player as in NTM, a player only with {@code mode} all */
    public static boolean vatsKeeps(String mode, Entity ent) {
        return !(ent instanceof EntityPlayer) || vatsShows(mode);
    }

    /** the tier of the full set whose VATS or thermal vision {@code viewer} has on, 0 for none */
    public static int espTier(EntityLivingBase viewer) {
        ArmorFSB chest = ArmorSuitsPort.suit(viewer);
        return chest != null && (chest.vats || chest.thermal) ? tierOf(chest) : 0;
    }

    /** core's name of the suit this chestplate is of; the pieces' own name for a set core has no tier for; null: not NTM's */
    static @Nullable String suitOf(@Nullable Item chest) {
        if (chest == null) return null;
        String set = BalanceArmorBase.setOfItem(ItemNumbers.number(chest), Body.CHEST);
        return set == null ? null : SUITS.getOrDefault(set, set);
    }

    public static int tierOf(@Nullable Item chest) {
        String suit = suitOf(chest);
        return suit == null ? 0 : tier(suit);
    }

    /** the amplifier the set of this chestplate gives for the effect, instead of NTM's {@code ntm} */
    public static int amplifier(@Nullable Item chest, int potion, int ntm) {
        // the only effects core cuts
        String effect = potion == Potion.moveSpeed.id ? "speed" : potion == Potion.jump.id ? "jump_boost"
                : potion == Potion.damageBoost.id ? "strength" : potion == Potion.regeneration.id ? "regeneration" : null;
        if (effect == null || !Feature.BALANCE.on()) return ntm;
        String suit = suitOf(chest);
        return suit == null ? ntm : amplifier(suit, effect, ntm, keys());
    }

    public static int dashes(@Nullable Item chest, int ntm) {
        if (ntm <= 0 || !Feature.BALANCE.on()) return ntm;
        String suit = suitOf(chest);
        return suit == null ? ntm : dashes(suit, ntm, keys());
    }
}
