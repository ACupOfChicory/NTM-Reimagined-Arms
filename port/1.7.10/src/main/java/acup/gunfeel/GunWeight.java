package acup.gunfeel;

import java.util.UUID;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

/**
 * The guns' kinds and weight classes ({@code ntmgunfeel-gun-weight.txt}, {@code <item id> = <kind>, <weight>} a line; the
 * file is the one place they are set): the tooltip names both, and a heavy or super-heavy gun in the hand slows the player
 * who carries it a little, walking and running alike, by a speed modifier (no effect icon, no particles) that goes the
 * tick the gun leaves the hand. Not in creative (building and looking round, not fighting). Only players: the AI's
 * soldiers keep their own speeds. Server keys {@code gunWeightSlow} (on), {@code gunWeightHeavySpeed} (0.94) and
 * {@code gunWeightSuperHeavySpeed} (0.88); the speed share a class leaves, 0.5 to 1. The view and the tooltip are the
 * client's: GunWeightClient.
 */
public final class GunWeight extends GunWeightBase {
    /** 1.7.10 tells an attribute's modifiers apart by a UUID, 26.2 by a name */
    static final UUID MODIFIER = UUID.fromString("2d5e9f0a-5a0b-4c0e-9d53-7c1f6f2f8e41");
    /** a share of the whole: 26.2's ADD_MULTIPLIED_TOTAL */
    private static final int MULTIPLY = 2;

    private GunWeight() {
    }

    /** the table's line of what the stack is; null for none. The name is worked out once an item (ItemNames) */
    public static Gun gun(ItemStack stack) {
        // an item its mod took out of the registry has no name
        if (stack == null || stack.getItem() == null || Item.itemRegistry.getNameForObject(stack.getItem()) == null) return null;
        return gun(ItemNames.of(stack.getItem()));
    }

    public static Weight of(ItemStack stack) {
        Gun g = gun(stack);
        return g == null ? null : g.weight();
    }

    /** The share of its speed what the player holds leaves: 1 when nothing slows. */
    static float carried(ItemStack held, boolean exempt, boolean on) {
        return !on || exempt ? 1F : speed(of(held));
    }

    static void register() {
        FMLCommonHandler.instance().bus().register(new Events());
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.PlayerTickEvent e) {
            if (e.phase == TickEvent.Phase.END && e.player instanceof EntityPlayerMP p) GunWeight.tick(p);
        }
    }

    static void tick(EntityPlayerMP p) {
        IAttributeInstance speed = p.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (speed == null) return;
        float s = carried(p.getHeldItem(), p.capabilities.isCreativeMode, enabled());
        AttributeModifier now = speed.getModifier(MODIFIER);
        double v = s - 1.0;
        if (now != null && (s >= 1F || now.getAmount() != v)) {
            speed.removeModifier(now);
            now = null;
        }
        // not saved with the player: put on again at the next tick wherever it is still held
        if (s < 1F && now == null) speed.applyModifier(new AttributeModifier(MODIFIER, "ntmgunfeel gun weight", v, MULTIPLY).setSaved(false));
    }

    /** The tooltip's line of a gun: its kind, its weight class and what it costs in speed on this server. */
    public static String text(Gun g) {
        // a kind with no name in the language file is shown as it is in the data file
        String key = "ntmgunfeel.gun_kind." + g.kind(), named = StatCollector.translateToLocal(key);
        String kind = named.equals(key) ? g.kind().replace('_', ' ') : named;
        Weight w = g.weight();
        String line = w == null ? kind
                : StatCollector.translateToLocalFormatted("ntmgunfeel.gun_weight.line", kind, StatCollector.translateToLocal("ntmgunfeel.gun_weight." + w.key()));
        float s = enabled() ? speed(w) : 1F;
        if (s < 1F) line += StatCollector.translateToLocalFormatted("ntmgunfeel.gun_weight.slow", Math.round((1F - s) * 100F));
        return EnumChatFormatting.GRAY + line;
    }
}
