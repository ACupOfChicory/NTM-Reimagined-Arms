package acup.ntmarms.compat;

import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinErrorHandler;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

// The last net for the mixins into NTM: one that fails while Mixin prepares or applies it, past HbmMixinPlugin's
// checks, is reported and skipped instead of crashing the game, and its systems go off. So is one of the mod's into
// another mod, past ForeignMixinPlugin's. The mod's into Minecraft and other mods' own are left to Mixin as they are.
public final class HbmMixinErrors implements IMixinErrorHandler {
    @Override
    public ErrorAction onPrepareError(IMixinConfig config, Throwable th, IMixinInfo mixin, ErrorAction action) {
        return handle(config != null ? config.getName() : null, "its target", th, mixin, action);
    }

    @Override
    public ErrorAction onApplyError(String targetClassName, Throwable th, IMixinInfo mixin, ErrorAction action) {
        return handle(mixin != null && mixin.getConfig() != null ? mixin.getConfig().getName() : null, targetClassName, th, mixin, action);
    }

    private static ErrorAction handle(String config, String target, Throwable th, IMixinInfo mixin, ErrorAction action) {
        if (mixin != null && ForeignMixinPlugin.failedLate(mixin.getClassName(), target, String.valueOf(th))) return ErrorAction.WARN;
        if (config == null || !config.startsWith(Compat.MOD_ID) || mixin == null) return action;
        String name = mixin.getName();
        name = name.substring(name.lastIndexOf('.') + 1);
        // the mixins into NTM all belong to systems, the ones into Minecraft to none (CompatTest)
        if (!VersionSystems.SYSTEMS.has(name)) return action;
        HbmMixinPlugin.LOG.error("Mixin {} into NTM failed, its systems are turned off", name, th);
        try {
            Compat.failedLate(name, th == null ? "failed" : String.valueOf(th.getMessage()), VersionSystems.SYSTEMS);
        } catch (Throwable ignored) {
            // recording must never turn a skipped mixin into a crash
        }
        return ErrorAction.WARN;
    }
}
