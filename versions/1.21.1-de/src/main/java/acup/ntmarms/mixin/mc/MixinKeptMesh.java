package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.mojang.blaze3d.vertex.MeshData;

import acup.ntmarms.KeptParts;

@Mixin(MeshData.class)
public abstract class MixinKeptMesh implements KeptParts.Mesh {
    @Unique private KeptParts.@Nullable Taken ntmarms$taken;

    @Override
    public KeptParts.@Nullable Taken ntmarms$parts() {
        return ntmarms$taken;
    }

    @Override
    public void ntmarms$parts(KeptParts.@Nullable Taken parts) {
        ntmarms$taken = parts;
    }
}
