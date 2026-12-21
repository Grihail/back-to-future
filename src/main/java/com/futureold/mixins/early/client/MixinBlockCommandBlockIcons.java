package com.futureold.mixins.early.client;

import net.minecraft.block.BlockCommandBlock;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.futureold.FutureOld;

/** Command block faces as in 26.3: front, back and sides. */
@Mixin(BlockCommandBlock.class)
public abstract class MixinBlockCommandBlockIcons extends BlockContainer {

    @Unique
    private IIcon futureold$front;
    @Unique
    private IIcon futureold$back;
    @Unique
    private IIcon futureold$side;

    protected MixinBlockCommandBlockIcons(Material material) {
        super(material);
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        this.blockIcon = register.registerIcon(FutureOld.MOD_ID + ":command_block_side");
        this.futureold$front = register.registerIcon(FutureOld.MOD_ID + ":command_block_front");
        this.futureold$back = register.registerIcon(FutureOld.MOD_ID + ":command_block_back");
        this.futureold$side = this.blockIcon;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        int facing = (meta >> 1 & 7) ^ 1;
        if (facing > 5) {
            facing = 1;
        }
        if (side == facing) {
            return this.futureold$front;
        }
        return side == (facing ^ 1) ? this.futureold$back : this.futureold$side;
    }
}
