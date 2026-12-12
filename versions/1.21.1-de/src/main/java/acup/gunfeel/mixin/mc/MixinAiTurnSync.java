package acup.gunfeel.mixin.mc;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ai.AiBots;
import acup.gunfeel.ai.AiPose;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// 1.21.1's copy of the shared file: the angles kept as ints, the packets out through ServerEntity.broadcast.
// The game sends a mob's yaw and its head's to those who see it every third tick (its type's update interval): an AI
// mob turning by its aim 30 degrees a tick comes to them 90 degrees at a time, and the client draws its turn either
// that much late or in jerks. An AI mob's yaw and head go out every tick they change, as the rest is sent: nothing
// more is sent of a mob standing still or of any other, and nothing the server does changes. The yaw goes with the
// mob's place: a turn alone starts the client's move to the place it last had over again (InterpolationHandler), and
// a mob walking and turning would come there ever slower between the places sent.
@Mixin(ServerEntity.class)
public abstract class MixinAiTurnSync {
    @Shadow
    @Final
    private Entity entity;
    @Shadow
    @Final
    private Consumer<Packet<?>> broadcast;
    @Shadow
    @Final
    private VecDeltaCodec positionCodec;
    @Shadow
    private int lastSentYRot;
    @Shadow
    private int lastSentXRot;
    @Shadow
    private int lastSentYHeadRot;

    @Inject(method = "sendChanges", at = @At("TAIL"))
    private void gunfeel$aiTurnEveryTick(CallbackInfo ci) {
        // a mob under the mob AI, or one posed as one (the bot stands)
        if (!(entity instanceof LivingEntity mob) || entity.isPassenger()
                || AiBots.get(mob) == null && !mob.hasData(AiPose.Sync.TYPE)) return;
        int y = gunfeel$packed(entity.getYRot()), x = gunfeel$packed(entity.getXRot());
        if (y != lastSentYRot || x != lastSentXRot) {
            Vec3 at = entity.trackingPosition();
            long i = positionCodec.encodeX(at), j = positionCodec.encodeY(at), k = positionCodec.encodeZ(at);
            if (gunfeel$short(i) && gunfeel$short(j) && gunfeel$short(k)) {
                broadcast.accept(new ClientboundMoveEntityPacket.PosRot(entity.getId(), (short) i, (short) j, (short) k, (byte) y, (byte) x,
                        entity.onGround()));
                positionCodec.setBase(at);
            } else {
                // too far for a move: the game's own teleport follows on its tick
                broadcast.accept(new ClientboundMoveEntityPacket.Rot(entity.getId(), (byte) y, (byte) x, entity.onGround()));
            }
            lastSentYRot = y;
            lastSentXRot = x;
        }
        int head = gunfeel$packed(mob.getYHeadRot());
        if (head != lastSentYHeadRot) {
            broadcast.accept(new ClientboundRotateHeadPacket(entity, (byte) head));
            lastSentYHeadRot = head;
        }
    }

    // 1.21.1's ServerEntity keeps an angle as Mth.floor(degrees * 256 / 360), an int (26.2: Mth.packDegrees, a byte)
    private static int gunfeel$packed(float degrees) {
        return Mth.floor(degrees * 256.0F / 360.0F);
    }

    private static boolean gunfeel$short(long v) {
        return v >= Short.MIN_VALUE && v <= Short.MAX_VALUE;
    }
}
