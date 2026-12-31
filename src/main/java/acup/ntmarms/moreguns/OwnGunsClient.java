package acup.ntmarms.moreguns;

import acup.ntmarms.BalanceTips;
import acup.ntmarms.gas.GasRules;
import com.hbm.client.model.Meshes;
import com.hbm.client.render.BulletMK4Renderer;
import com.hbm.items.weapon.sedna.factory.LegoClient;
import com.hbm.items.weapon.sedna.hud.GunHudWidget;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.hbm.render.loader.HFRWavefrontObject;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
//? if >=26 {
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
//?} else {
/*import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
*///?}
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** The client's side of the mod's own guns: how they, their plasma and their lump are drawn, put in after every reload of the resources. */
public final class OwnGunsClient {
    private OwnGunsClient() {
    }

    public static void init(IEventBus modBus) {
        //? if >=26 {
        // after NTM's own setting up of its guns
        modBus.addListener(AddClientReloadListenersEvent.class, e -> {
            Identifier id = Identifier.fromNamespaceAndPath("ntmarms", "more_guns");
            e.addListener(id, (ResourceManagerReloadListener) manager -> setup());
            e.addDependency(com.hbm.client.ClientRegistry.GUN_CLIENT_SETUP_ID, id);
        });
        //?} else {
        /*modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) manager -> setup()));
        *///?}
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, e -> {
            if (e.getItemStack().is(OwnGuns.GUNS.get(GunMoves.NAUSEATOR).get())) BalanceTips.addOfGun(e.getToolTip(), BalanceTips.corrosion(GasRules.ACID_K_HIT));
        });
    }

    static void setup() {
        gun(GunMoves.MANDRAKE, LegoClient.HUD_COMPONENT_DURABILITY, LegoClient.HUD_COMPONENT_AMMO);
        gun(GunMoves.SELF_CHARGER, LegoClient.HUD_COMPONENT_DURABILITY);
        gun(GunMoves.NAUSEATOR, LegoClient.HUD_COMPONENT_DURABILITY, LegoClient.HUD_COMPONENT_AMMO);
        BulletMK4Renderer.setRenderer(OwnGuns.PLASMA, LegoClient.RENDER_DU_BULLET);
        HFRWavefrontObject mesh = Meshes.load(Identifier.fromNamespaceAndPath("ntmarms", "models/weapons/nauseator.obj"));
        RenderType type = RenderTypes.entityCutout(Identifier.fromNamespaceAndPath("ntmarms", "textures/models/weapons/nauseator.png"));
        int ball = mesh.partId("Ball");
        BulletMK4Renderer.setRenderer(OwnGuns.LUMP, (state, pose, collector) -> {
            pose.pushPose();
            pose.scale(OwnGunHold.LUMP_SIZE, OwnGunHold.LUMP_SIZE, OwnGunHold.LUMP_SIZE);
            pose.translate(-OwnGunHold.LUMP_X, -OwnGunHold.LUMP_Y, -OwnGunHold.LUMP_Z);
            collector.submitCustomGeometry(pose, type, (p, buffer) -> mesh.renderPart(p, buffer, state.light, -1, ball));
            pose.popPose();
        });
    }

    private static void gun(String name, GunHudWidget... hud) {
        //? if >=26 {
        com.hbm.client.weapon.GunClientProperties.register(OwnGuns.GUNS.get(name).get(), java.util.List.of(hud));
        //?} else {
        /*OwnGuns.GUNS.get(name).get().getConfig(null, 0).hud(hud);
        *///?}
        WeaponItemRenderer.register(OwnGuns.GUNS.get(name)::get, new ItemRenderOwnGun(name));
    }
}
