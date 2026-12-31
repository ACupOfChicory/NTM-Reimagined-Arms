package acup.ntmarms.mixin;

import java.util.function.BiFunction;
import java.util.function.BiConsumer;
import acup.ntmarms.Grips;
import acup.ntmarms.GunClips;
import acup.ntmarms.MagazineInspect;
import acup.ntmarms.NtmApi;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.BusAnimation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=GunConfig.class,remap=false)
public abstract class MixinG3Inspect {
    private static float ntmarms$release(ItemStack stack) {
        String setting=Grips.overrides(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).get("armInspectReleaseMs");
        try{return Float.parseFloat(setting);}catch(RuntimeException e){return -1;}
    }
    private static final BiFunction<ItemStack,GunAnimation,BusAnimation> INSPECT=(stack,type)->{
        var animation=XFactory556mm.LAMBDA_G3_ANIMS.apply(stack,type);
        if(type!=GunAnimation.INSPECT || animation==null)return animation;
        float value=ntmarms$release(stack);
        if(!Float.isFinite(value) || value<0)return animation;
        return GunClips.magazineInspect(animation,MagazineInspect.release(value));
    };
    private static final BiConsumer<ItemStack,GunBaseNTItem.LambdaContext> SOUNDS=(stack,ctx)->{
        int index=ctx.configIndex();float value=ntmarms$release(stack);
        if(GunBaseNTItem.getLastAnim(stack,index)!=GunAnimation.INSPECT || !Float.isFinite(value) || value<0){
            NtmApi.g3Sounds().accept(stack,ctx);return;
        }
        int timer=GunBaseNTItem.getAnimTimer(stack,index), r=MagazineInspect.release(value);
        int original=timer==(MagazineInspect.PREPARE+(r-MagazineInspect.PREPARE)/3+25)/50?2:
                timer==(r+1100+25)/50?28:-1;
        if(original<0)return;
        GunBaseNTItem.setAnimTimer(stack,index,original);
        try{NtmApi.g3Sounds().accept(stack,ctx);}
        finally{GunBaseNTItem.setAnimTimer(stack,index,timer);}
    };
    @Inject(method="getOrchestra",at=@At("RETURN"),cancellable=true)
    private void ntmarms$inspectSounds(ItemStack stack,CallbackInfoReturnable<BiConsumer<ItemStack,GunBaseNTItem.LambdaContext>> cir){
        if(cir.getReturnValue()==NtmApi.g3Sounds())cir.setReturnValue(SOUNDS);
    }
    @Inject(method="getAnims",at=@At("RETURN"),cancellable=true)
    private void ntmarms$inspect(ItemStack stack,CallbackInfoReturnable<BiFunction<ItemStack,GunAnimation,BusAnimation>> cir){
        if(cir.getReturnValue()==XFactory556mm.LAMBDA_G3_ANIMS)cir.setReturnValue(INSPECT);
    }
    @Inject(method="getInspectDuration",at=@At("RETURN"),cancellable=true)
    private void ntmarms$inspectDuration(ItemStack stack,CallbackInfoReturnable<Integer> cir){
        float value=ntmarms$release(stack);
        if(Float.isFinite(value) && value>=0 && ((GunConfig)(Object)this).getAnims(stack)==INSPECT)
            cir.setReturnValue((MagazineInspect.release(value)+1350+49)/50);
    }
}
