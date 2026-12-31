package acup.ntmarms.gl54;

import java.util.List;

// What the ammo press (BlockEntityMachineAmmoPress, through MixinAmmoPress) remembers: the layouts of the magazines it
// loaded freely (PressLayouts). The list is replaced, never changed in place, so a screen can tell it changed by identity.
public interface PressMemory {
    List<List<String>> ntmarms$layouts();

    void ntmarms$layouts(List<List<String>> layouts);
}
