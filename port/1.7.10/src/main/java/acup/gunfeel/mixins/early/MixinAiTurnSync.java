package acup.gunfeel.mixins.early;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ai.AiMob;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S19PacketEntityHeadLook;
import net.minecraft.util.MathHelper;

// The game sends a mob's yaw and its head's to those who see it every third tick (NTM registers its mobs so), and only
// a turn of 4/256 of a circle: an AI mob turning by its aim comes to them in steps, late. An AI mob's yaw and head go
// out every tick they change (26.2: MixinAiTurnSync), nothing more of a mob standing still or of any other. The yaw goes
// with the mob's place: a turn alone starts the client's 3-tick slide to the place it last had over again, and a mob
// walking and turning would come there ever slower between the places sent.
@Mixin(EntityTrackerEntry.class)
public abstract class MixinAiTurnSync {
    @Shadow public Entity myEntity;
    @Shadow public int lastScaledXPosition;
    @Shadow public int lastScaledYPosition;
    @Shadow public int lastScaledZPosition;
    @Shadow public int lastYaw;
    @Shadow public int lastPitch;
    @Shadow public int lastHeadMotion;
    @Shadow public int ticks;

    @Shadow
    public abstract void func_151259_a(Packet packet);

    @Inject(method = "sendLocationToAllClients", at = @At("TAIL"))
    private void gunfeel$aiTurnEveryTick(List<?> players, CallbackInfo ci) {
        // a mob under the mob AI, not riding, past its first tick (the game's own sends nothing in that one either)
        if (!(myEntity instanceof AiMob m) || !m.gunfeel$ai() || myEntity.ridingEntity != null || ticks <= 1) return;
        Entity e = myEntity;
        int yaw = MathHelper.floor_float(e.rotationYaw * 256.0F / 360.0F), pitch = MathHelper.floor_float(e.rotationPitch * 256.0F / 360.0F);
        if (yaw != lastYaw || pitch != lastPitch) {
            int x = e.myEntitySize.multiplyBy32AndRound(e.posX), y = MathHelper.floor_double(e.posY * 32.0D), z = e.myEntitySize.multiplyBy32AndRound(e.posZ);
            int dx = x - lastScaledXPosition, dy = y - lastScaledYPosition, dz = z - lastScaledZPosition;
            if (gunfeel$byte(dx) && gunfeel$byte(dy) && gunfeel$byte(dz)) {
                func_151259_a(new S14PacketEntity.S17PacketEntityLookMove(e.getEntityId(), (byte) dx, (byte) dy, (byte) dz, (byte) yaw, (byte) pitch));
                lastScaledXPosition = x;
                lastScaledYPosition = y;
                lastScaledZPosition = z;
            } else {
                // too far for a move: the game's own teleport follows on its tick
                func_151259_a(new S14PacketEntity.S16PacketEntityLook(e.getEntityId(), (byte) yaw, (byte) pitch));
            }
            lastYaw = yaw;
            lastPitch = pitch;
        }
        int head = MathHelper.floor_float(e.getRotationYawHead() * 256.0F / 360.0F);
        if (head != lastHeadMotion) {
            func_151259_a(new S19PacketEntityHeadLook(e, (byte) head));
            lastHeadMotion = head;
        }
    }

    private static boolean gunfeel$byte(int v) {
        return v >= -128 && v < 128;
    }
}
