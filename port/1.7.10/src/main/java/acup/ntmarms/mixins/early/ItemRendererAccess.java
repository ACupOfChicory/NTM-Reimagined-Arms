package acup.ntmarms.mixins.early;

// (26.2: MixinItemInHandRenderer's @Shadow fields) The item ItemRenderer draws in first person
// and its height, for InstantSwitch.take.

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.item.ItemStack;

@Mixin(ItemRenderer.class)
public interface ItemRendererAccess {
    @Accessor("itemToRender")
    ItemStack ntmarms$getItemToRender();

    @Accessor("itemToRender")
    void ntmarms$setItemToRender(ItemStack stack);

    @Accessor("equippedProgress")
    void ntmarms$setEquippedProgress(float v);

    @Accessor("prevEquippedProgress")
    void ntmarms$setPrevEquippedProgress(float v);

    @Accessor("equippedItemSlot")
    void ntmarms$setEquippedItemSlot(int slot);
}
