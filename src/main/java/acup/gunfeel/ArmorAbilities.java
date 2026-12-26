package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.hbm.items.armor.ArmorFullSetBonus;
import com.hbm.items.armor.ModArmorItem.Suit;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * The balance's armour abilities (server settings abilities.*): what NTM's full sets give, cut to the set's tier.
 *
 * <ul>
 * <li>{@code abilities.mobilityCap}: Speed and Jump Boost by the set's tier: up to tier 6 Speed II and Jump I at most,
 * from tier 7 Speed III and Jump II (the diesel suit Speed III → II, Jump III → I; Trenchmaster Jump II → I; DNS
 * Jump III → II);
 * <li>{@code abilities.strengthCap} (2): Strength at most II on every set (NCRPA, RPA IV, CMB V, DNS X, Trenchmaster and
 * schrabidium III); 0 — NTM's;
 * <li>{@code abilities.bismuth}: the bismuth set is a tier 6 set, not a joke: Speed III, Jump II, Regeneration I, night
 * vision and two dashes (NTM: VII, VII, II, three); off — NTM's bismuth, not cut by the other two;
 * <li>{@code abilities.esp.players} (tier8 | off | all) and {@code abilities.esp.playerRange} (16): VATS and the
 * thermal vision of the sets show no players; with tier8 a tier 8 set's thermal vision (FAU, DNS) shows the ones it
 * sees within the range; all — NTM's (everyone through walls within 64 blocks). A gun's thermal sight (AMAT Penance)
 * shows players as a tier 8 set: within the range and in sight (off — none, all — NTM's).
 * </ul>
 * With the one door open (HurtDoor) every boost of a set's wearer together, potions too, makes the pace at most x1.35.
 * Everything else of the sets (haste, fire resistance, step, hard landing, DNS and euphemium immunity) is NTM's.
 */
public final class ArmorAbilities extends ArmorAbilitiesBase {
    private static final Sight<net.minecraft.world.entity.LivingEntity, net.minecraft.world.entity.Entity> SIGHT = new Sight<>() {
        public boolean player(net.minecraft.world.entity.Entity entity) { return entity instanceof net.minecraft.world.entity.player.Player; }
        public double distance(net.minecraft.world.entity.LivingEntity viewer, net.minecraft.world.entity.Entity entity) { return viewer.distanceTo(entity); }
        public boolean sees(net.minecraft.world.entity.LivingEntity viewer, net.minecraft.world.entity.Entity entity) { return viewer.hasLineOfSight(entity); }
    };
    private ArmorAbilities() {
    }

    /**
     * The thermal vision (or a gun's thermal sight, {@code tier} {@link #GUN_SIGHT_TIER}) of {@code viewer} keeps the
     * outline of {@code ent}: anything but a player as in NTM, a player by {@link #thermalShows} (its distance and the
     * viewer's line of sight, vanilla's: from eyes to eyes, blocks stop it). The client's renderer (MixinArmorEsp) asks
     * this, and so does the stand.
     */
    public static boolean thermalKeeps(String mode, double range, int tier, net.minecraft.world.entity.LivingEntity viewer,
            net.minecraft.world.entity.Entity ent) {
        return ArmorAbilitiesBase.thermalKeeps(mode, range, tier, viewer, ent, SIGHT);
    }

    /** VATS keeps the health bar of {@code ent}: anything but a player as in NTM, a player only with {@code mode} all */
    public static boolean vatsKeeps(String mode, net.minecraft.world.entity.Entity ent) {
        return !(ent instanceof net.minecraft.world.entity.player.Player) || vatsShows(mode);
    }

    /**
     * the tier of the full set whose VATS or thermal vision {@code viewer} has on, as NTM's renderer finds it
     * ({@code ArmorOverheadRenderer.activeChestBonus}: the first suit with either), 0 for none
     */
    public static int espTier(net.minecraft.world.entity.LivingEntity viewer) {
        for (Suit s : Suit.values()) {
            ArmorFullSetBonus b = ArmorFullSetBonus.get(s);
            if (b != null && (b.vats() || b.thermal()) && com.hbm.items.armor.ArmorSuitEffects.hasFullSet(viewer, s)) return tierOf(b);
        }
        return 0;
    }

    // ---------------------------------------------------------------- NTM's side

    /** the suit NTM registered the bonus for (AJR and AJRO share one: the first, same tier) */
    public static Suit suitOf(ArmorFullSetBonus bonus) {
        for (Suit s : Suit.values()) if (ArmorFullSetBonus.get(s) == bonus) return s;
        return null;
    }

    public static int tierOf(ArmorFullSetBonus bonus) {
        Suit s = bonus == null ? null : suitOf(bonus);
        return s == null ? 0 : tier(s.name());
    }

    /** NTM's effects of the set, cut; the same list when nothing changes */
    public static List<ArmorFullSetBonus.EffectBonus> effects(ArmorFullSetBonus bonus, List<ArmorFullSetBonus.EffectBonus> ntm) {
        if (ntm.isEmpty() || !acup.gunfeel.compat.Feature.BALANCE.on()) return ntm;
        Suit suit = suitOf(bonus);
        if (suit == null) return ntm;
        Keys k = keys();
        List<ArmorFullSetBonus.EffectBonus> out = null;
        for (int i = 0; i < ntm.size(); i++) {
            ArmorFullSetBonus.EffectBonus e = ntm.get(i);
            Identifier id = BuiltInRegistries.MOB_EFFECT.getKey(e.effect().value());
            String path = id != null && id.getNamespace().equals("minecraft") ? id.getPath() : "";
            int amp = amplifier(suit.name(), path, e.amplifier(), k);
            if (amp == e.amplifier()) continue;
            if (out == null) out = new ArrayList<>(ntm);
            out.set(i, new ArmorFullSetBonus.EffectBonus(e.effect(), amp));
        }
        return out == null ? ntm : List.copyOf(out);
    }

    private static final Identifier PACE_ID = Identifier.fromNamespaceAndPath("ntmgunfeel", "suit_pace");

    /** with {@code cut} every boost of {@code p}'s pace together gives no more than {@link #PACE}, a sprint's own aside */
    static void pace(net.minecraft.server.level.ServerPlayer p, boolean cut) {
        var speed = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        var had = speed.getModifier(PACE_ID);
        double k = 1;
        if (cut) {
            double added = 0, byBase = 0, byTotal = 1;
            for (AttributeModifier m : speed.getModifiers()) {
                if (m.amount() <= 0 || m.id().equals(SPRINT_ID)) continue;
                switch (m.operation()) {
                    case ADD_VALUE -> added += m.amount();
                    case ADD_MULTIPLIED_BASE -> byBase += m.amount();
                    case ADD_MULTIPLIED_TOTAL -> byTotal *= 1 + m.amount();
                }
            }
            k = paceCut(speed.getBaseValue(), added, byBase, byTotal);
        }
        if (k >= 1) {
            if (had != null) speed.removeModifier(PACE_ID);
        } else if (had == null || Math.abs(had.amount() - (k - 1)) > 1e-6) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(PACE_ID, k - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    // the game's own (LivingEntity.SPEED_MODIFIER_SPRINTING)
    private static final Identifier SPRINT_ID = Identifier.withDefaultNamespace("sprinting");

    public static int dashes(ArmorFullSetBonus bonus, int ntm) {
        if (ntm <= 0 || !acup.gunfeel.compat.Feature.BALANCE.on()) return ntm;
        Suit suit = suitOf(bonus);
        return suit == null ? ntm : dashes(suit.name(), ntm, keys());
    }
}
