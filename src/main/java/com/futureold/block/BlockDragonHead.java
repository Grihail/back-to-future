package com.futureold.block;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Ender dragon and piglin heads: on floor or wall, animate when powered, worn on the head, imitated by note blocks. */
public class BlockDragonHead extends Block implements ITileEntityProvider {

    private final boolean wall;
    private final boolean piglin;

    BlockDragonHead(Spec.BlockSpec spec, Material material) {
        super(material);
        this.wall = spec.name.contains("wall");
        this.piglin = spec.name.startsWith("piglin");
        this.isBlockContainer = true;
    }

    public boolean isWall() {
        return this.wall;
    }

    /** The piglin's head (else the dragon's). */
    public boolean isPiglin() {
        return this.piglin;
    }

    /** Its head on a floor (the item's block). */
    Block floor() {
        return ModBlocks.get(this.piglin ? "piglin_head" : "dragon_head");
    }

    Block wallBlock() {
        return ModBlocks.get(this.piglin ? "piglin_wall_head" : "dragon_wall_head");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {}

    /** Particles of the soul sand, as 26.3's skulls. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return Blocks.soul_sand.getIcon(side, 0);
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        // head size: 8 wide (piglin 10), 8 high; on a wall 8 out from it
        float a = (this.piglin ? 3 : 4) * p;
        float b = 1.0F - a;
        if (!this.wall) {
            setBlockBounds(a, 0, a, b, 8 * p, b);
            return;
        }
        switch (world.getBlockMetadata(x, y, z) & 3) {
            case 0:
                setBlockBounds(a, 4 * p, 0, b, 12 * p, 8 * p);
                break;
            case 1:
                setBlockBounds(8 * p, 4 * p, a, 1, 12 * p, b);
                break;
            case 2:
                setBlockBounds(a, 4 * p, 8 * p, b, 12 * p, 1);
                break;
            default:
                setBlockBounds(0, 4 * p, a, 8 * p, 12 * p, b);
                break;
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        float p = 1.0F / 16;
        float a = (this.piglin ? 3 : 4) * p;
        setBlockBounds(a, 0, a, 1.0F - a, 8 * p, 1.0F - a);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Item.getItemFromBlock(floor())));
        return out;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(floor());
    }

    /** Counts the ticks of the mouth while powered (26.3's SkullBlockEntity.animationTick). */
    public static class Tile extends TileEntity {

        public boolean animating;
        public int ticks;

        /** The head reaches past its block, so it stays drawn while any part of it is in view. */
        @Override
        @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
        public net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
            return net.minecraft.util.AxisAlignedBB.getBoundingBox(
                this.xCoord - 1,
                this.yCoord - 1,
                this.zCoord - 1,
                this.xCoord + 2,
                this.yCoord + 2,
                this.zCoord + 2);
        }

        @Override
        public void updateEntity() {
            if (this.worldObj.isBlockIndirectlyGettingPowered(this.xCoord, this.yCoord, this.zCoord)) {
                this.animating = true;
                this.ticks++;
            } else {
                this.animating = false;
            }
        }

        public float progress(float partial) {
            return this.animating ? this.ticks + partial : this.ticks;
        }
    }

    /** Head item: faces the player on a floor, hangs on a wall, worn on the head. */
    public static class ItemDragonHead extends ItemBlock {

        /** Clicked side (north, south, west, east) -> the wall head's facing (south 0, west 1, north 2, east 3). */
        private static final int[] FACING_OF_SIDE = { -1, -1, 2, 0, 1, 3 };

        public ItemDragonHead(Block block) {
            super(block);
        }

        @Override
        public boolean isValidArmor(ItemStack stack, int armorType, Entity entity) {
            return armorType == 0;
        }

        /** Items: the dragon's head epic, the piglin's uncommon. */
        @Override
        public net.minecraft.item.EnumRarity getRarity(ItemStack stack) {
            return ((BlockDragonHead) this.field_150939_a).isPiglin() ? net.minecraft.item.EnumRarity.uncommon
                : net.minecraft.item.EnumRarity.epic;
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            if (side == 0) {
                return false;
            }
            Block at = world.getBlock(x, y, z);
            if (at.isReplaceable(world, x, y, z)) {
                side = 1;
            } else {
                x += side == 4 ? -1 : side == 5 ? 1 : 0;
                y += side == 1 ? 1 : 0;
                z += side == 2 ? -1 : side == 3 ? 1 : 0;
            }
            if (!player.canPlayerEdit(x, y, z, side, stack) || !world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z)) {
                return false;
            }
            BlockDragonHead head = (BlockDragonHead) this.field_150939_a;
            Block block;
            int meta;
            if (side == 1) {
                block = head.floor();
                meta = MathHelper.floor_double(player.rotationYaw * 16.0F / 360.0F + 0.5D) & 15;
            } else {
                block = head.wallBlock();
                meta = FACING_OF_SIDE[side];
            }
            if (!world.isRemote) {
                world.setBlock(x, y, z, block, meta, 3);
            }
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                block.stepSound.func_150496_b(),
                (block.stepSound.getVolume() + 1.0F) / 2.0F,
                block.stepSound.getPitch() * 0.8F);
            stack.stackSize--;
            return true;
        }

        /** The dragon's head worn (on the head slot). */
        public static boolean worn(EntityLivingBase e) {
            return worn(e, "dragon_head");
        }

        /** That head (dragon_head, piglin_head) worn. */
        public static boolean worn(EntityLivingBase e, String head) {
            ItemStack worn = e.getEquipmentInSlot(4);
            return worn != null && worn.getItem() == Item.getItemFromBlock(ModBlocks.get(head));
        }
    }

}
