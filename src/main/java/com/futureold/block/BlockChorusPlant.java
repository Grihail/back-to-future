package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Chorus plant: arms connect to neighbours, it breaks without a proper support. */
public class BlockChorusPlant extends Block implements BakedModels.Holder, BakedModels.Keyed {

    /** 1.7.10's sides, in CHORUS_SIDES' order of the keyed models. */
    private static final String[] SIDES = { "down", "up", "north", "south", "west", "east" };
    /** PipeBlock(10): its core and arms, 5 pixels each way of the middle. */
    private static final float LO = 3.0F / 16.0F;
    private static final float HI = 13.0F / 16.0F;

    private final String name;
    private final Variants variants;

    BlockChorusPlant(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
        String[] keys = new String[6];
        for (int s = 0; s < 6; s++) {
            keys[s] = SIDES[s] + (connects(world, x, y, z, s) ? "/on" : "/off");
        }
        return keys;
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
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    // ------------------------------------------------------------------ arms

    /** getStateWithConnections: an arm to a side where its kind or a flower is (below: or what it stands on). */
    private boolean connects(IBlockAccess world, int x, int y, int z, int side) {
        int nx = x + Facing.offsetsXForSide[side];
        int ny = y + Facing.offsetsYForSide[side];
        int nz = z + Facing.offsetsZForSide[side];
        Block b = world.getBlock(nx, ny, nz);
        return b == this || b instanceof BlockChorusFlower
            || side == 0 && ModBlocks.isAny(this.variants.get(0).support, world, nx, ny, nz);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float[] b = { LO, LO, LO, HI, HI, HI };
        for (int s = 0; s < 6; s++) {
            if (connects(world, x, y, z, s)) {
                extend(b, s);
            }
        }
        setBlockBounds(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    /** The box (min x, y, z, max x, y, z) reaching to a side. */
    private static void extend(float[] b, int side) {
        switch (side) {
            case 0:
                b[1] = 0;
                break;
            case 1:
                b[4] = 1;
                break;
            case 2:
                b[2] = 0;
                break;
            case 3:
                b[5] = 1;
                break;
            case 4:
                b[0] = 0;
                break;
            default:
                b[3] = 1;
                break;
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    /** The core and each arm, as 26.3's shape. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        setBlockBounds(LO, LO, LO, HI, HI, HI);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        for (int s = 0; s < 6; s++) {
            if (connects(world, x, y, z, s)) {
                float[] b = { LO, LO, LO, HI, HI, HI };
                extend(b, s);
                setBlockBounds(b[0], b[1], b[2], b[3], b[4], b[5]);
                super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
            }
        }
        setBlockBoundsBasedOnState(world, x, y, z);
    }

    // ------------------------------------------------------------------ where it stands

    /** canSurvive. */
    boolean canSurvive(World world, int x, int y, int z) {
        boolean aboveAndBelow = !world.isAirBlock(x, y + 1, z) && !world.isAirBlock(x, y - 1, z);
        for (int s = 2; s < 6; s++) {
            int nx = x + Facing.offsetsXForSide[s];
            int nz = z + Facing.offsetsZForSide[s];
            if (world.getBlock(nx, y, nz) == this) {
                if (aboveAndBelow) {
                    return false;
                }
                if (world.getBlock(nx, y - 1, nz) == this
                    || ModBlocks.isAny(this.variants.get(0).support, world, nx, y - 1, nz)) {
                    return true;
                }
            }
        }
        return world.getBlock(x, y - 1, z) == this || ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canSurvive(world, x, y, z);
    }

    /** updateShape: one that can't stay breaks on the next tick. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canSurvive(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, 1);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (!canSurvive(world, x, y, z)) {
            world.func_147480_a(x, y, z, true);
        }
    }

    // ------------------------------------------------------------------ drops

    /** Its loot table: 0 or 1 chorus fruit. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (world.rand.nextInt(2) == 1) {
            out.add(ModItems.stack("chorus_fruit", 1));
        }
        return out;
    }

}
