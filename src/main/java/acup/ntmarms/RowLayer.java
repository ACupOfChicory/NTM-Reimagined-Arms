package acup.ntmarms;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
//? if >=26 {
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//?} else {
/*import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.network.PacketDistributor;
*///?}
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class RowLayer {
    private static final Map<UUID, ItemStack> BACKS = new HashMap<>();

    private RowLayer() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.AddLayers.class, e -> {
            //? if >=26 {
            for (PlayerModelType skin : e.getSkins()) {
                AvatarRenderer<AbstractClientPlayer> renderer = e.getPlayerRenderer(skin);
                if (renderer != null) renderer.addLayer(new Layer(renderer));
            }
            //?} else {
            /*for (PlayerSkin.Model skin : e.getSkins()) if (e.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer(renderer));
            *///?}
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            //? if >=26 {
            if (mc.gui.screen() != null) return;
            //?} else {
            /*if (mc.screen != null) return;
            *///?}
            if (mc.player == null || !mc.options.keyShift.isDown() || !mayTurn(mc.player)) return;
            while (mc.options.keySwapOffhand.consumeClick()) {
                //? if >=26 {
                ClientPacketDistributor.sendToServer(new RowTurnPayload());
                //?} else {
                /*PacketDistributor.sendToServer(new RowTurnPayload());
                *///?}
            }
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> BACKS.clear());
    }

    private static boolean mayTurn(AbstractClientPlayer player) {
        ItemStack held = player.getMainHandItem();
        return held.isEmpty() ? BACKS.containsKey(player.getUUID()) : StackRows.of(held) != null;
    }

    static void receive(RowStackPayload p) {
        if (p.gun().isEmpty()) BACKS.remove(p.who());
        else BACKS.put(p.who(), p.gun());
    }

    private static void place(PoseStack pose, boolean armour) {
        pose.translate(-0.14F, 0.27F, armour ? 0.27F : 0.2F);
        pose.mulPose(Axis.ZP.rotationDegrees(180F - 50F));
    }

    //? if >=26 {
    static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
        private final ItemStackRenderState drawn = new ItemStackRenderState();

        Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float headYaw, float headPitch) {
            Minecraft mc = Minecraft.getInstance();
            if (BACKS.isEmpty() || state.isInvisible || mc.level == null || !(mc.level.getEntity(state.id) instanceof AbstractClientPlayer player)) return;
            ItemStack gun = BACKS.get(player.getUUID());
            if (gun == null || RowSkins.of(gun) == null) return;
            mc.getItemModelResolver().updateForLiving(drawn, gun, ItemDisplayContext.FIXED, player);
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            place(pose, !state.chestEquipment.isEmpty());
            drawn.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
    }
    //?} else {
    /*static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float swingAmount,
                float partial, float age, float headYaw, float headPitch) {
            ItemStack gun = BACKS.get(player.getUUID());
            if (gun == null || player.isInvisible() || RowSkins.of(gun) == null) return;
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            place(pose, !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty());
            Minecraft.getInstance().getItemRenderer().renderStatic(player, gun, ItemDisplayContext.FIXED, false, pose, buffers, player.level(), light,
                    OverlayTexture.NO_OVERLAY, player.getId());
            pose.popPose();
        }
    }
    *///?}
}
