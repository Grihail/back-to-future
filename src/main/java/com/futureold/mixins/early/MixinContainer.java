package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.Bundles;

/** A bundle takes a plain click before vanilla's slot handling. */
@Mixin(Container.class)
public abstract class MixinContainer {

    /** The dragging state (quickcraftStatus): a click while dragging only ends the drag. */
    @Shadow
    private int field_94536_g;

    @Inject(method = "slotClick", at = @At("HEAD"), cancellable = true)
    private void futureold$bundleClick(int slotId, int button, int mode, EntityPlayer player,
        CallbackInfoReturnable<ItemStack> cir) {
        Container self = (Container) (Object) this;
        if (slotId < 0 || slotId >= self.inventorySlots.size()) {
            return;
        }
        Slot slot = self.getSlot(slotId);
        if (slot == null) {
            return;
        }
        Bundles.takeClientSelection(slot, mode, player);
        ItemStack before = slot.getStack() == null ? null
            : slot.getStack()
                .copy();
        if (Bundles.slotClick(self, slotId, button, mode, player, this.field_94536_g != 0)) {
            cir.setReturnValue(before);
        }
    }
}
