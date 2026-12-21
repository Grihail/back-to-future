package com.futureold.block;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;
import com.futureold.entity.EntityHappyGhast;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Dried ghast: hydrates step by step while waterlogged and becomes a ghastling, dries out otherwise. */
public class BlockDriedGhast extends Block implements BakedModels.Holder {

    public static final int MAX_HYDRATION_LEVEL = 3;
    public static final int HYDRATION_TICK_DELAY = 5000;

    private final String name;

    BlockDriedGhast(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        // Block.column(10, 10, 0, 10)
        setBlockBounds(3.0F / 16, 0.0F, 3.0F / 16, 13.0F / 16, 10.0F / 16, 13.0F / 16);
        setTickRandomly(true);
    }

    public static int facing(int meta) {
        return meta & 3;
    }

    public static int hydration(int meta) {
        return meta >> 2 & 3;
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
        return BakedModels.particle(this.name, meta);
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
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(3.0F / 16, 0.0F, 3.0F / 16, 13.0F / 16, 10.0F / 16, 13.0F / 16);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x + 3.0D / 16, y, z + 3.0D / 16, x + 13.0D / 16, y + 10.0D / 16,
            z + 13.0D / 16);
    }

    /** isPathfindable: never. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    /** getStateForPlacement: facing the player; setPlacedBy: its placing sound, in water its own. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3, 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + (Waterlog.isWaterlogged(world, x, y, z) ? ":block.dried_ghast.place_in_water"
                : ":block.dried_ghast.place"),
            1.0F,
            1.0F);
    }

    /** placeLiquid: the soak's sound when water is put in one (WaterlogState.setKey). */
    public static void onFilled(World world, int x, int y, int z) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.dried_ghast.place_in_water",
            1.0F,
            1.0F);
    }

    /** randomTick (no tick of its own waiting: 1.7.10 keeps one only) and tick (one scheduled for now). */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean water = Waterlog.isWaterlogged(world, x, y, z);
        if (!world.isBlockTickScheduledThisTick(x, y, z, this)) {
            if (water || hydration(meta) > 0) {
                world.scheduleBlockUpdate(x, y, z, this, HYDRATION_TICK_DELAY);
            }
            return;
        }
        if (water) {
            tickWaterlogged(world, x, y, z, meta);
        } else if (hydration(meta) > 0) {
            world.setBlockMetadataWithNotify(x, y, z, facing(meta) | hydration(meta) - 1 << 2, 2);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, null);
        }
    }

    private void tickWaterlogged(World world, int x, int y, int z, int meta) {
        if (hydration(meta) != MAX_HYDRATION_LEVEL) {
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.dried_ghast.transition",
                1.0F, 1.0F);
            world.setBlockMetadataWithNotify(x, y, z, facing(meta) | hydration(meta) + 1 << 2, 2);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, null);
        } else {
            spawnGhastling(world, x, y, z, meta);
        }
    }

    /** spawnGhastling: the block gone (its water left), a ghastling at its bottom's middle, facing its way. */
    private void spawnGhastling(World world, int x, int y, int z, int meta) {
        world.setBlock(x, y, z, Waterlog.isWaterlogged(world, x, y, z) ? Blocks.water : Blocks.air, 0, 3);
        EntityHappyGhast ghastling = new EntityHappyGhast(world);
        ghastling.setGrowingAge(-24000);
        // Direction.getYRot: south 0, west 90, north 180, east 270
        float blockRotation = facing(meta) * 90.0F;
        ghastling.setLocationAndAngles(x + 0.5D, y, z + 0.5D, blockRotation, 0.0F);
        ghastling.rotationYawHead = blockRotation;
        ghastling.renderYawOffset = blockRotation;
        world.spawnEntityInWorld(ghastling);
        world.playSoundAtEntity(ghastling, FutureOld.MOD_ID + ":entity.ghastling.spawn", 1.0F, 1.0F);
    }

    /** animateTick. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        double px = x + 0.5D;
        double py = y + 0.5D;
        double pz = z + 0.5D;
        if (!Waterlog.isWaterlogged(world, x, y, z)) {
            if (random.nextInt(40) == 0 && ModBlocks.isAnyBlock(dryAmbientOn(), world, x, y - 1, z)) {
                world.playSound(px, py, pz, FutureOld.MOD_ID + ":block.dried_ghast.ambient", 1.0F, 1.0F, false);
            }
            if (random.nextInt(6) == 0) {
                // WhiteSmokeParticle: the ash smoke of its color
                net.minecraft.client.particle.EntitySmokeFX fx = new net.minecraft.client.particle.EntitySmokeFX(
                    world, px, py, pz, 0.0D, 0.02D, 0.0D);
                fx.setRBGColorF(0.7294118F, 0.69411767F, 0.7607843F);
                net.minecraft.client.Minecraft.getMinecraft().effectRenderer.addEffect(fx);
            }
        } else {
            if (random.nextInt(40) == 0) {
                world.playSound(px, py, pz, FutureOld.MOD_ID + ":block.dried_ghast.ambient_water", 1.0F, 1.0F, false);
            }
            if (random.nextInt(6) == 0) {
                world.spawnParticle(
                    "happyVillager",
                    px + (random.nextFloat() * 2.0F - 1.0F) / 3.0F,
                    py + 0.4D,
                    pz + (random.nextFloat() * 2.0F - 1.0F) / 3.0F,
                    0.0D,
                    random.nextFloat(),
                    0.0D);
            }
        }
    }

    /** triggers_ambient_dried_ghast_block_sounds (happy_ghasts.json). */
    private static List<String> dryAmbientOn() {
        List<String> l = EntityHappyGhast.data().dried_ghast_ambient_on;
        return l == null ? Collections.<String>emptyList() : l;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }
}
