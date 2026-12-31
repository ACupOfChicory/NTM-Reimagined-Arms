package acup.ntmarms.mixin.mc;

import acup.ntmarms.GpuPoseAccess;
import acup.ntmarms.ModelHitClient;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Чтение persistently mapped GPU-памяти дорого. Сохраняем готовые CPU-числа
// только у обнаруженных частей мобов; экземпляры машин ничего не копируют.
@Pseudo
@Mixin(targets="dev.engine_room.flywheel.lib.instance.TransformedInstance",remap=false)
public abstract class MixinGpuPoseShadow implements GpuPoseAccess {
    @Unique private volatile boolean ntmarms$watched;
    @Unique private volatile Matrix4f ntmarms$shadow;
    @Unique private volatile long ntmarms$revision;
    public Matrix4fc ntmarms$pose() { ntmarms$watched=true; return ntmarms$shadow; }
    public long ntmarms$revision() { return ntmarms$revision; }
    public void ntmarms$seed(Matrix4fc pose) { ntmarms$shadow=new Matrix4f(pose); ntmarms$revision++; }
    public void ntmarms$touched() { ntmarms$revision++; }
    // Новый экземпляр может изменить состав частей моба: обход visual повторяется.
    @Inject(method="<init>",at=@At("RETURN"))
    private void ntmarms$created(CallbackInfo ci) { acup.ntmarms.GpuModelHits.created(); }
    @Inject(method="setTransform",at=@At("HEAD"))
    private void ntmarms$copy(Matrix4fc pose,CallbackInfoReturnable<?> cir) {
        if(!ntmarms$watched) return;
        if(!ModelHitClient.enabled()) { if(ntmarms$shadow!=null) { ntmarms$shadow=null; ntmarms$revision++; } return; }
        Matrix4f copy=ntmarms$shadow;
        if(copy!=null && copy.equals(pose)) return;
        if(copy==null) copy=new Matrix4f();
        copy.set(pose); ntmarms$shadow=copy; ntmarms$revision++;
    }
}
