package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.recipe.Workstations;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Smoker and blast furnace: cook only their own recipes twice as fast, burning fuel twice as fast. */
public class BlockModFurnace extends BlockContainer implements BakedModels.Holder {

    public static final int GUI = 2;
    static final int LIT = 4;

    private final String name;
    final boolean blast;

    BlockModFurnace(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.blast = spec.name.equals("blast_furnace");
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && (world.getBlockMetadata(x, y, z) & LIT) != 0 ? 13 : 0;
    }

    /** Facing the placer. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
        if (stack.hasDisplayName() && world.getTileEntity(x, y, z) instanceof Tile) {
            ((Tile) world.getTileEntity(x, y, z)).func_145951_a(stack.getDisplayName());
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof Tile) {
            player.openGui(FutureOld.instance, GUI, world, x, y, z);
        }
        return true;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            BlockBarrel.dropContents(world, x, y, z, (Tile) te);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return Container.calcRedstoneFromInventory((Tile) world.getTileEntity(x, y, z));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random r) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & LIT) == 0) {
            return;
        }
        if (r.nextDouble() < 0.1D) {
            world.playSound(
                x + 0.5D,
                y,
                z + 0.5D,
                FutureOld.MOD_ID + (this.blast ? ":block.blastfurnace.fire_crackle" : ":block.smoker.smoke"),
                1.0F,
                1.0F,
                false);
        }
        if (this.blast) {
            // 26.3's: smoke and flames before its front
            int f = meta & 3;
            double[][] dirs = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };
            double side = r.nextDouble() * 0.6D - 0.3D;
            double px = x + 0.5D + dirs[f][0] * 0.52D + (dirs[f][0] == 0 ? side : 0);
            double pz = z + 0.5D + dirs[f][1] * 0.52D + (dirs[f][1] == 0 ? side : 0);
            double py = y + r.nextDouble() * 9.0D / 16.0D;
            world.spawnParticle("smoke", px, py, pz, 0.0D, 0.0D, 0.0D);
        } else {
            // 26.3's smoker: smoke from its top
            world.spawnParticle("smoke", x + 0.5D, y + 1.1D, z + 0.5D, 0.0D, 0.0D, 0.0D);
        }
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** Vanilla's furnace at twice the pace, cooking its block's recipes only. */
    public static class Tile extends TileEntityFurnace {

        static final int COOK_TIME = 100;

        private boolean blast() {
            Block b = this.worldObj == null ? null : this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord);
            return b instanceof BlockModFurnace && ((BlockModFurnace) b).blast;
        }

        @Override
        public String getInventoryName() {
            return hasCustomInventoryName() ? super.getInventoryName()
                : blast() ? "container.blast_furnace" : "container.smoker";
        }

        private ItemStack result() {
            return Workstations.cooked(getStackInSlot(0), blast());
        }

        private boolean canCook() {
            ItemStack out = result();
            if (out == null) {
                return false;
            }
            ItemStack has = getStackInSlot(2);
            if (has == null) {
                return true;
            }
            if (!has.isItemEqual(out)) {
                return false;
            }
            int n = has.stackSize + out.stackSize;
            return n <= getInventoryStackLimit() && n <= has.getMaxStackSize();
        }

        @Override
        public void smeltItem() {
            if (!canCook()) {
                return;
            }
            ItemStack out = result();
            ItemStack has = getStackInSlot(2);
            if (has == null) {
                setInventorySlotContents(2, out.copy());
            } else {
                has.stackSize += out.stackSize;
            }
            decrStackSize(0, 1);
        }

        /** Vanilla's updateEntity: fuel burning (twice as fast), cooking COOK_TIME ticks, the block lit. */
        @Override
        public void updateEntity() {
            boolean was = this.furnaceBurnTime > 0;
            boolean changed = false;
            if (this.furnaceBurnTime > 0) {
                this.furnaceBurnTime = Math.max(0, this.furnaceBurnTime - 2);
            }
            if (this.worldObj.isRemote) {
                return;
            }
            ItemStack fuel = getStackInSlot(1);
            if (this.furnaceBurnTime != 0 || fuel != null && getStackInSlot(0) != null) {
                if (this.furnaceBurnTime == 0 && canCook()) {
                    this.currentItemBurnTime = this.furnaceBurnTime = getItemBurnTime(fuel);
                    if (this.furnaceBurnTime > 0) {
                        changed = true;
                        if (fuel != null) {
                            fuel.stackSize--;
                            if (fuel.stackSize == 0) {
                                setInventorySlotContents(
                                    1,
                                    fuel.getItem()
                                        .getContainerItem(fuel));
                            }
                        }
                    }
                }
                if (isBurning() && canCook()) {
                    if (++this.furnaceCookTime >= COOK_TIME) {
                        this.furnaceCookTime = 0;
                        smeltItem();
                        changed = true;
                    }
                } else {
                    this.furnaceCookTime = 0;
                }
            }
            if (was != this.furnaceBurnTime > 0) {
                changed = true;
                int meta = getBlockMetadata();
                int now = this.furnaceBurnTime > 0 ? meta | LIT : meta & ~LIT;
                this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, now, 3);
                this.worldObj.func_147451_t(this.xCoord, this.yCoord, this.zCoord);
            }
            if (changed) {
                markDirty();
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getCookProgressScaled(int scale) {
            return this.furnaceCookTime * scale / COOK_TIME;
        }

        /** The burning flame in the screen: the fuel's time halved by the double pace is shown as vanilla's. */
        @Override
        @SideOnly(Side.CLIENT)
        public int getBurnTimeRemainingScaled(int scale) {
            if (this.currentItemBurnTime == 0) {
                this.currentItemBurnTime = 200;
            }
            return this.furnaceBurnTime * scale / this.currentItemBurnTime;
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return slot == 2 ? false : slot == 1 ? isItemFuel(stack) : Workstations.cooked(stack, blast()) != null;
        }
    }

}
