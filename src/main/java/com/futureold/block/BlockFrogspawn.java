package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.entity.EntityTadpole;
import com.futureold.entity.ai.RandomPos;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Frogspawn: a film on water that hatches 2-5 tadpoles after 3-10 minutes. */
public class BlockFrogspawn extends Block implements BakedModels.Holder {

    private static final int MIN_HATCH_TICK_DELAY = 3600;
    private static final int MAX_HATCH_TICK_DELAY = 12000;

    private final String name;
    private final Variants variants;

    BlockFrogspawn(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.5F / 16.0F, 1.0F);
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

    /** The item is flat, as 26.3's. */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return FutureOld.MOD_ID + ":" + this.variants.get(0).item;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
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
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    /** mayPlaceOn: water under it. */
    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return RandomPos.isWater(world, x, y - 1, z);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canBlockStay(world, x, y, z);
    }

    /** onPlace: it hatches in 3 to 10 min. */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        world.scheduleBlockUpdate(
            x,
            y,
            z,
            this,
            MIN_HATCH_TICK_DELAY + world.rand.nextInt(MAX_HATCH_TICK_DELAY - MIN_HATCH_TICK_DELAY));
    }

    /** updateShape: gone (as broken) without water under it. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canBlockStay(world, x, y, z)) {
            world.func_147480_a(x, y, z, true);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.getBlock(x, y, z) != this) {
            return;
        }
        world.func_147480_a(x, y, z, false);
        if (canBlockStay(world, x, y, z)) {
            hatchFrogspawn(world, x, y, z, random);
        }
    }

    /** entityInside: a falling block breaks it. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (!world.isRemote && entity instanceof EntityFallingBlock) {
            world.func_147480_a(x, y, z, false);
        }
    }

    private void hatchFrogspawn(World world, int x, int y, int z, Random random) {
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.frogspawn.hatch", 1.0F, 1.0F);
        int tadpoleAmount = 2 + random.nextInt(4);
        for (int i = 1; i <= tadpoleAmount; i++) {
            EntityTadpole tadpole = new EntityTadpole(world);
            double xPos = x + MathHelper.clamp_double(random.nextDouble(), 0.2F, 0.7999999970197678D);
            double zPos = z + MathHelper.clamp_double(random.nextDouble(), 0.2F, 0.7999999970197678D);
            int yRot = 1 + random.nextInt(360);
            tadpole.setLocationAndAngles(xPos, y - 0.5D, zPos, yRot, 0.0F);
            tadpole.func_110163_bv();
            world.spawnEntityInWorld(tadpole);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return this.variants.drops(this, meta, fortune, world.rand);
    }

    @Override
    protected boolean canSilkHarvest() {
        return false;
    }

    /** PlaceOnWaterBlockItem: put on the water source aimed at (through it), not by using it on a block. */
    public static class ItemFrogspawn extends ItemBlock {

        public ItemFrogspawn(Block block) {
            super(block);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            return false;
        }

        @Override
        public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
            MovingObjectPosition hit = getMovingObjectPositionFromPlayer(world, player, true);
            if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
                return stack;
            }
            int x = hit.blockX;
            int y = hit.blockY + 1;
            int z = hit.blockZ;
            if (!world.canMineBlock(player, hit.blockX, hit.blockY, hit.blockZ)
                || !player.canPlayerEdit(x, y, z, 1, stack)) {
                return stack;
            }
            Block block = this.field_150939_a;
            if (world.getBlock(hit.blockX, hit.blockY, hit.blockZ)
                .getMaterial() != Material.water || world.getBlockMetadata(hit.blockX, hit.blockY, hit.blockZ) != 0
                || !block.canPlaceBlockAt(world, x, y, z)) {
                return stack;
            }
            if (!world.isRemote) {
                world.setBlock(x, y, z, block, 0, 3);
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 13, player);
            }
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                block.stepSound.func_150496_b(),
                (block.stepSound.getVolume() + 1.0F) / 2.0F,
                block.stepSound.getPitch() * 0.8F);
            if (!player.capabilities.isCreativeMode) {
                stack.stackSize--;
            }
            return stack;
        }
    }
}
