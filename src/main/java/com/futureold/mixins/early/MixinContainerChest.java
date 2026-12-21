package com.futureold.mixins.early;

import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.Jukebox;

/** Sends the jukebox playlist position to the player of a chest above a jukebox. */
@Mixin(ContainerChest.class)
public abstract class MixinContainerChest extends Container implements Jukebox.Menu {

    @Shadow
    private IInventory lowerChestInventory;
    /** Server: the jukebox under the chest, or null. */
    @Unique
    private Jukebox.State futureold$jukebox;
    /** The position last sent (server) or told (client). */
    @Unique
    private int futureold$playlistPos;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$findJukebox(IInventory player, IInventory chest, CallbackInfo ci) {
        this.futureold$playlistPos = Jukebox.NO_JUKEBOX;
        this.futureold$jukebox = Jukebox.under(chest);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (this.futureold$jukebox != null && this.futureold$jukebox.futureold$playlistPos() != this.futureold$playlistPos) {
            this.futureold$playlistPos = this.futureold$jukebox.futureold$playlistPos();
            for (Object crafter : this.crafters) {
                ((ICrafting) crafter).sendProgressBarUpdate(this, Jukebox.DATA_PLAYLIST_POS, this.futureold$playlistPos);
            }
        }
    }

    /** Client. */
    @Override
    public void updateProgressBar(int id, int value) {
        if (id == Jukebox.DATA_PLAYLIST_POS) {
            this.futureold$playlistPos = value;
        }
    }

    @Override
    public int futureold$playingNextPos() {
        return this.futureold$playlistPos == Jukebox.NO_JUKEBOX ? -1
            : Jukebox.findNextPlaylistPosition(this.lowerChestInventory, this.futureold$playlistPos);
    }
}
