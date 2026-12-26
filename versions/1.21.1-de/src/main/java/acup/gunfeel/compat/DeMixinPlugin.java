package acup.gunfeel.compat;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The plugin of all five of 1.21.1's mixin configs. 26.2 keeps the mixins into NTM and the others in a config each, with
 * a plugin each; here every part of the port has its own config with both kinds, so each mixin is put to both: it goes
 * in when its system fits this DE (HbmMixinPlugin) and, into another mod, when it fits that mod (ForeignMixinPlugin).
 */
public final class DeMixinPlugin implements IMixinConfigPlugin {
    // one check of DE for all the configs, before the first of them is applied
    private static boolean checked;
    private final HbmMixinPlugin ntm = new HbmMixinPlugin();
    private final ForeignMixinPlugin foreign = new ForeignMixinPlugin();

    @Override
    public void onLoad(String mixinPackage) {
        synchronized (DeMixinPlugin.class) {
            if (checked) return;
            checked = true;
        }
        ntm.onLoad(mixinPackage);
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return ntm.shouldApplyMixin(targetClassName, mixinClassName) && foreign.shouldApplyMixin(targetClassName, mixinClassName);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
