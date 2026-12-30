package acup.gunfeel.moreguns;

import org.joml.Matrix4f;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.backport.client.rendertype.RenderTypes;
import com.hbm.client.model.Meshes;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.hbm.render.item.weapon.sedna.RestBody;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import acup.gunfeel.NtmClient;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * One of the mod's own guns in the hand and in the world (OwnGuns): each part of its model on the bus of its name
 * (GunMoves), what is put on it when it is, the lump of biomass only as it is loaded.
 */
public final class ItemRenderOwnGun extends ItemRenderWeaponBase {
    /**
     * Where a gun is held at the hip (before NTM's 0.8) and aimed, with a scope {@code scopeY} of it; {@code zoom}, {@code scoped}:
     * how much of the view the aim takes off; the muzzle in the model and how big its flash is (0: none).
     */
    record Held(float size, float hipX, float hipY, float hipZ, float aimX, float aimY, float aimZ, float scopeY, float zoom, float scoped, float muzzleY, float muzzleZ, float flash) {
    }

    static final Held MANDRAKE = new Held(0.5F, -1.45F, -1.95F, 1.45F, 0F, -1.0F, 0.6F, -1.12F, 0.25F, 0.5F, 1.23F, 4.95F, 9F),
            SELF_CHARGER = new Held(0.5F, -1.5F, -2.0F, 2.55F, 0F, -1.13F, 1.2F, -1.28F, 0.25F, 0.75F, 1.34F, 4.2F, 0F),
            NAUSEATOR = new Held(0.42F, -1.75F, -1.85F, 2.6F, -1.0F, -1.15F, 1.7F, -1.15F, 0.2F, 0.2F, 1.39F, 4.0F, 0F);
    private static final float HIP = 0.8F, AHEAD = 0.875F;
    private static final String LUMP = "Ball";

    private static final java.util.Map<String, HFRWavefrontObject> MESHES = new java.util.HashMap<>();

    private final Held held;
    private final HFRWavefrontObject mesh;
    private final ResourceLocation texture;
    private final RenderType body;
    /** the attachment a part of the model is, or null */
    private final String[] attachment;

    ItemRenderOwnGun(String gun, Held held) {
        this.held = held;
        String file = GunMoves.NAMES.get(gun);
        mesh = Meshes.load(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "models/weapons/" + file + ".obj"));
        MESHES.put(gun, mesh);
        texture = ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "textures/models/weapons/" + file + ".png");
        body = RenderTypes.entityCutout(texture);
        attachment = new String[mesh.groups.length];
        for (String part : GunParts.NAMES) {
            if (!part.startsWith(file)) continue;
            for (int i = 0; i < attachment.length; i++) if (mesh.groups[i].name.equals(GunParts.DRAWN.get(part))) attachment[i] = part;
        }
    }

    /** the model a gun is drawn with */
    public static HFRWavefrontObject mesh(String gun) {
        return MESHES.get(gun);
    }

    private static boolean scoped(ItemStack stack) {
        return GunParts.on(stack, GunParts.SCOPE_2X) || GunParts.on(stack, GunParts.SCOPE_4X);
    }

    private boolean shown(ItemStack stack, int part, boolean loading) {
        String name = mesh.groups[part].name;
        if (name.equals(LUMP)) return GunMoves.lumpShown(loading);
        // the scope stands where the gun's own sight is
        if (name.equals("Sight") && scoped(stack)) return false;
        return attachment[part] == null || GunParts.on(stack, attachment[part]);
    }

    @Override
    protected float aimZoom(ItemStack stack) {
        return scoped(stack) ? held.scoped : held.zoom;
    }

    @Override
    public void setupFirstPerson(ItemStack stack, PoseStack pose) {
        pose.translate(0F, 0F, AHEAD);
        standardAimingTransform(stack, pose, held.hipX * HIP, held.hipY * HIP, held.hipZ * HIP, held.aimX, scoped(stack) ? held.scopeY : held.aimY, held.aimZ);
    }

    // the part's bus, turned about the part's own point
    private static void move(PoseStack pose, String part) {
        double[] at = GunMoves.pivot(part), t = HbmAnimations.getRelevantTransformation(part);
        pose.translate(t[0] + at[0], t[1] + at[1], t[2] + at[2]);
        pose.mulPose(Axis.XP.rotationDegrees((float) t[3]));
        pose.mulPose(Axis.YP.rotationDegrees((float) t[4]));
        pose.mulPose(Axis.ZP.rotationDegrees((float) t[5]));
        pose.translate(-at[0], -at[1], -at[2]);
    }

    @Override
    public void renderFirstPerson(ItemStack stack, PoseStack pose, SubmitNodeCollector collector, int light) {
        // NTM's picture of a scope is over the whole screen then
        if (scoped(stack) && !acup.gunfeel.scope.ScopeGlass.on(stack) && ItemGunBaseNT.prevAimingProgress == 1F && ItemGunBaseNT.aimingProgress == 1F) return;
        ItemGunBaseNT gun = (ItemGunBaseNT) stack.getItem();
        pose.scale(held.size, held.size, held.size);
        boolean loading = NtmClient.playing() && NtmClient.lastAnimation(0) == GunAnimation.RELOAD;
        pose.pushPose();
        double[] whole = HbmAnimations.getRelevantTransformation("Gun");
        // at the eye a shot only pushes the scope back (ModelRecoil)
        if (NtmClient.playing() && NtmClient.lastAnimation(0) == GunAnimation.CYCLE) {
            whole = whole.clone();
            for (int i = 0; i < 6; i++) whole[i] *= 1F - NtmClient.eased.looking();
        }
        pose.translate(whole[0], whole[1], whole[2]);
        pose.mulPose(Axis.XP.rotationDegrees((float) whole[3]));
        pose.mulPose(Axis.YP.rotationDegrees((float) whole[4]));
        pose.mulPose(Axis.ZP.rotationDegrees((float) whole[5]));
        for (int i = 0; i < mesh.groups.length; i++) {
            if (!shown(stack, i, loading)) continue;
            String name = mesh.groups[i].name;
            pose.pushPose();
            if (!name.equals("Gun")) move(pose, name);
            submitPart(collector, pose, body, mesh, i, light);
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(0F, held.muzzleY, held.muzzleZ);
        pose.mulPose(Axis.YP.rotationDegrees(90F));
        pose.pushPose();
        pose.scale(0.25F, 0.25F, 0.25F);
        renderSmokeNodes(collector, pose, gun.getConfig(stack, 0).smokeNodes, 1D, light);
        pose.popPose();
        if (held.flash > 0F) {
            pose.mulPose(Axis.XP.rotationDegrees((float) (90 * gun.shotRand)));
            pose.scale(0.5F, 0.5F, 0.5F);
            renderMuzzleFlash(collector, pose, gun.lastShot[0], 75, held.flash);
        }
        pose.popPose();
        pose.popPose();
    }

    @Override
    public void restBody(ItemStack stack, RestBody rest) {
        Matrix4f m = new Matrix4f().translate(0F, 0F, AHEAD).translate(held.hipX * HIP, held.hipY * HIP, held.hipZ * HIP).scale(held.size);
        for (int i = 0; i < mesh.groups.length; i++) if (shown(stack, i, false)) rest.part(m, mesh, i, texture);
    }
}
