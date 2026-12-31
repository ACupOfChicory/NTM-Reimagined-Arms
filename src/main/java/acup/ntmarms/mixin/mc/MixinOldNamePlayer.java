package acup.ntmarms.mixin.mc;

import java.util.Optional;

import acup.ntmarms.OldNameWorld;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.storage.PlayerDataStorage;

// a player's file (OldNameWorld)
@Mixin(PlayerDataStorage.class)
public abstract class MixinOldNamePlayer {
    //? if >=26 {
    @Inject(method = "load(Lnet/minecraft/server/players/NameAndId;Ljava/lang/String;)Ljava/util/Optional;", at = @At("RETURN"))
    private void ntmarms$renew(net.minecraft.server.players.NameAndId who, String suffix, CallbackInfoReturnable<Optional<CompoundTag>> ci) {
    //?} else {
    /*@Inject(method = "load(Lnet/minecraft/world/entity/player/Player;Ljava/lang/String;)Ljava/util/Optional;", at = @At("RETURN"))
    private void ntmarms$renew(net.minecraft.world.entity.player.Player who, String suffix, CallbackInfoReturnable<Optional<CompoundTag>> ci) {
    *///?}
        ci.getReturnValue().ifPresent(OldNameWorld::renew);
    }
}
