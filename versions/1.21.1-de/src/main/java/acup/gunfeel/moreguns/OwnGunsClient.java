package acup.gunfeel.moreguns;

import acup.gunfeel.BalanceTips;
import acup.gunfeel.gas.GasRules;
import com.hbm.backport.client.rendertype.RenderTypes;
import com.hbm.client.model.Meshes;
import com.hbm.client.render.RenderBulletMK4;
import com.hbm.items.weapon.sedna.factory.LegoClient;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.hbm.render.loader.HFRWavefrontObject;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** The client's side of the mod's own guns: how they, their plasma and their lump are drawn, put in after every reload of the resources. */
public final class OwnGunsClient {
    // the lump's middle in its gun's model
    private static final float[] LUMP_AT = {0F, 3.18F, 1.0F};

    private OwnGunsClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) manager -> setup()));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, e -> {
            if (e.getItemStack().is(OwnGuns.GUNS.get(GunMoves.NAUSEATOR).get())) BalanceTips.addOfGun(e.getToolTip(), BalanceTips.corrosion(GasRules.ACID_K_HIT));
        });
    }

    static void setup() {
        gun(GunMoves.MANDRAKE, ItemRenderOwnGun.MANDRAKE);
        gun(GunMoves.SELF_CHARGER, ItemRenderOwnGun.SELF_CHARGER);
        gun(GunMoves.NAUSEATOR, ItemRenderOwnGun.NAUSEATOR);
        OwnGuns.GUNS.get(GunMoves.MANDRAKE).get().getConfig(null, 0).hud(LegoClient.HUD_COMPONENT_DURABILITY, LegoClient.HUD_COMPONENT_AMMO);
        OwnGuns.GUNS.get(GunMoves.SELF_CHARGER).get().getConfig(null, 0).hud(LegoClient.HUD_COMPONENT_DURABILITY);
        OwnGuns.GUNS.get(GunMoves.NAUSEATOR).get().getConfig(null, 0).hud(LegoClient.HUD_COMPONENT_DURABILITY, LegoClient.HUD_COMPONENT_AMMO);
        RenderBulletMK4.setRenderer(OwnGuns.PLASMA, LegoClient.RENDER_DU_BULLET);
        HFRWavefrontObject mesh = Meshes.load(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "models/weapons/nauseator.obj"));
        RenderType type = RenderTypes.entityCutout(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "textures/models/weapons/nauseator.png"));
        int ball = mesh.partId("Ball");
        RenderBulletMK4.setRenderer(OwnGuns.LUMP, (state, pose, collector) -> {
            pose.pushPose();
            pose.scale(0.4F, 0.4F, 0.4F);
            pose.translate(-LUMP_AT[0], -LUMP_AT[1], -LUMP_AT[2]);
            collector.submitCustomGeometry(pose, type, (p, buffer) -> mesh.renderPart(p, buffer, state.light, -1, ball));
            pose.popPose();
        });
    }

    private static void gun(String name, ItemRenderOwnGun.Held held) {
        ItemRenderWeaponBase.register(OwnGuns.GUNS.get(name)::get, new ItemRenderOwnGun(name, held));
    }
}
