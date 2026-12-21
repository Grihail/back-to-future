package com.futureold.mixins.early;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockJukebox;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Jukebox;
import com.futureold.item.ItemModRecord;

/** Jukebox: redstone while playing, comparator by song, and playlist discs popping out above the chest. */
@Mixin(BlockJukebox.class)
public abstract class MixinBlockJukebox extends BlockContainer {

    private MixinBlockJukebox(Material material) {
        super(material);
    }

    @Inject(method = "getComparatorInputOverride", at = @At("HEAD"), cancellable = true)
    private void futureold$songSignal(World world, int x, int y, int z, int side, CallbackInfoReturnable<Integer> cir) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof BlockJukebox.TileEntityJukebox) {
            ItemStack disc = ((BlockJukebox.TileEntityJukebox) te).func_145856_a();
            ItemModRecord.Song song = disc != null && disc.getItem() instanceof ItemRecord
                ? ItemModRecord.song(((ItemRecord) disc.getItem()).recordName)
                : null;
            cir.setReturnValue(song == null ? 0 : song.comparator);
        }
    }

    /** func_149926_b (the disc put in, server): the song starts. */
    @Inject(method = "func_149926_b", at = @At("RETURN"))
    private void futureold$play(World world, int x, int y, int z, ItemStack disc, CallbackInfo ci) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!world.isRemote && te instanceof Jukebox.State) {
            Jukebox.play(world, x, y, z, (Jukebox.State) te);
        }
    }

    /** Pops a disc out 2.2 above the jukebox in playlist mode, not at random. */
    @Redirect(
        method = "func_149925_e",
        at = @At(value = "NEW", target = "(Lnet/minecraft/world/World;DDDLnet/minecraft/item/ItemStack;)Lnet/minecraft/entity/item/EntityItem;"))
    private EntityItem futureold$popOut(World world, double x, double y, double z, ItemStack stack, World w, int bx,
        int by, int bz) {
        return Jukebox.isInPlaylistMode(world, bx, by, bz)
            ? new EntityItem(world, bx + 0.5D, by + 2.2D, bz + 0.5D, stack)
            : new EntityItem(world, x, y, z, stack);
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Jukebox.State && Jukebox.isPlaying((Jukebox.State) te) ? 15 : 0;
    }
}
