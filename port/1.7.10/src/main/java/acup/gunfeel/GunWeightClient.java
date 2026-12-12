package acup.gunfeel;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/** The client's half of GunWeight: the view and the tooltip. A class of its own, the server has no FOVUpdateEvent. */
public final class GunWeightClient {
    private GunWeightClient() {
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new GunWeightClient());
    }

    /**
     * The game narrows the view as the speed falls ({@code EntityPlayerSP.getFOVMultiplier}: the speed's share of the
     * walking speed, plus 1, halved); a heavy gun is no reason for it, so its share is taken out of that factor again, and
     * only it: running, flying and the rest stay as they were. Last of all: NTM's own listener sets the view from the
     * game's factor while a gun is held and would lose what was added before it.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void fov(FOVUpdateEvent e) {
        IAttributeInstance speed = e.entity.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (speed == null) return;
        AttributeModifier gun = speed.getModifier(GunWeight.MODIFIER);
        float walking = e.entity.capabilities.getWalkSpeed();
        if (gun == null || walking == 0F) return;
        double g = 1.0 + gun.getAmount();
        if (!(g > 0.0)) return;
        float r = (float) speed.getAttributeValue() / walking;
        e.newfov += e.fov * (float) ((r / g + 1.0) / (r + 1.0)) - e.fov;
    }

    /** the tooltip's line, the class and what it costs in speed (the client key {@code gunWeightTooltip}) */
    @SubscribeEvent
    public void tooltip(ItemTooltipEvent e) {
        if (!Config.gunWeightTooltip) return;
        GunWeightBase.Gun g = GunWeight.gun(e.itemStack);
        if (g != null) e.toolTip.add(GunWeight.text(g));
    }
}
