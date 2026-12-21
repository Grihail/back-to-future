package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Refs;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Coral fan item: placed on top as a fan, on a side as a wall fan; drawn flat. */
public class ItemCoralFan extends ItemBlockVariants {

    /** Clicked side (north, south, west, east) -> the wall fan's facing (south 0, west 1, north 2, east 3). */
    private static final int[] FACING_OF_SIDE = { -1, -1, 2, 0, 1, 3 };

    public ItemCoralFan(Block block) {
        super(block);
    }

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    @Override
    @SideOnly(Side.CLIENT)
    public int getSpriteNumber() {
        return 1;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        Variants variants = ((ModBlocks.HasVariants) this.field_150939_a).variants();
        this.icons = new IIcon[16];
        for (int damage = 0; damage < 16; damage++) {
            String item = variants.get(damage).flat;
            this.icons[damage] = item == null ? null : register.registerIcon(FutureOld.MOD_ID + ":" + item);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int damage) {
        IIcon icon = this.icons == null ? null : this.icons[damage & 15];
        return icon != null ? icon : super.getIconFromDamage(damage);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        if (side == 0) {
            return false;
        }
        if (side == 1 || world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            return super.onItemUse(stack, player, world, x, y, z, side, hx, hy, hz);
        }
        String wallRef = ((ModBlocks.HasVariants) this.field_150939_a).variants()
            .get(stack.getItemDamage()).wall;
        BlockCoral wall = (BlockCoral) Refs.block(wallRef);
        int meta = wall.variants()
            .withVariant(Refs.meta(wallRef), FACING_OF_SIDE[side]);
        x += side == 4 ? -1 : side == 5 ? 1 : 0;
        z += side == 2 ? -1 : side == 3 ? 1 : 0;
        if (!player.canPlayerEdit(x, y, z, side, stack) || !world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) || !wall.supported(world, x, y, z, meta)) {
            return false;
        }
        if (!world.isRemote) {
            world.setBlock(x, y, z, wall, meta, 3);
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            wall.stepSound.func_150496_b(),
            (wall.stepSound.getVolume() + 1.0F) / 2.0F,
            wall.stepSound.getPitch() * 0.8F);
        stack.stackSize--;
        return true;
    }

}
