package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Sweet berry bush: grows to age 3, gives berries when ripe and pricks what moves through it. */
public class BlockSweetBerryBush extends Block implements IGrowable {

    /** 26.3's sweetBerryBush damage. */
    public static final DamageSource BUSH = new DamageSource("sweetBerryBush");

    private final Variants variants;

    BlockSweetBerryBush(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        setTickRandomly(true);
    }

    public static int age(int meta) {
        return meta & 3;
    }

    /** Block.popResource of the bush: a stack dropped there (a fox's picking). */
    public void popResource(World world, int x, int y, int z, ItemStack stack) {
        dropBlockAsItem(world, x, y, z, stack);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    /** The stage's sprite (stage0 to stage3). */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, age(meta));
    }

    @Override
    public int getRenderType() {
        return 1;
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

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        if (age(world.getBlockMetadata(x, y, z)) == 0) {
            setBlockBounds(3 * p, 0, 3 * p, 13 * p, 8 * p, 13 * p);
        } else {
            setBlockBounds(p, 0, p, 15 * p, 1, 15 * p);
        }
    }

    // ------------------------------------------------------------------ where it grows

    private boolean ground(World world, int x, int y, int z) {
        return ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && ground(world, x, y, z);
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return ground(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote && !ground(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.isRemote && age(meta) < 3 && random.nextInt(5) == 0 && world.getBlockLightValue(x, y + 1, z) >= 9) {
            world.setBlockMetadataWithNotify(x, y, z, meta + 1, 2);
        }
    }

    // ------------------------------------------------------------------ thorns

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity e) {
        // entityInside: not foxes nor bees (26.3's FOX_IMMUNE_TO is this bush too)
        if (!(e instanceof EntityLivingBase) || e instanceof com.futureold.entity.EntityFox
            || e instanceof com.futureold.entity.EntityBee) {
            return;
        }
        ((Stuck) e).futureold$stick(0.8D, 0.75D, 0.8D);
        if (!world.isRemote && age(world.getBlockMetadata(x, y, z)) > 0) {
            double dx = Math.abs(e.posX - e.lastTickPosX);
            double dz = Math.abs(e.posZ - e.lastTickPosZ);
            if (dx >= 0.003D || dz >= 0.003D) {
                e.attackEntityFrom(BUSH, 1.0F);
            }
        }
    }

    // ------------------------------------------------------------------ picking and bone meal

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        int age = age(meta);
        ItemStack held = player.getCurrentEquippedItem();
        boolean boneMeal = held != null && held.getItem() == Items.dye && held.getItemDamage() == 15;
        if (age < 2 || boneMeal && age < 3) {
            return false;
        }
        if (!world.isRemote) {
            int n = 1 + world.rand.nextInt(2) + (age == 3 ? 1 : 0);
            dropBlockAsItem(world, x, y, z, ModItems.stack("sweet_berries", n));
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.sweet_berry_bush.pick_berries",
                1.0F,
                0.8F + world.rand.nextFloat() * 0.4F);
            world.setBlockMetadataWithNotify(x, y, z, 1, 2);
        }
        return true;
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return age(world.getBlockMetadata(x, y, z)) < 3;
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, Math.min(3, age(meta) + 1), 2);
    }

    // ------------------------------------------------------------------ drops: berries by age (26.3's loot)

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        int age = age(meta);
        if (age >= 2) {
            int n = (age == 3 ? 2 : 1) + world.rand.nextInt(2) + (fortune > 0 ? world.rand.nextInt(fortune + 1) : 0);
            out.add(ModItems.stack("sweet_berries", n));
        }
        return out;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return ModItems.stack("sweet_berries", 1)
            .getItem();
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return ModItems.stack("sweet_berries", 1)
            .getItemDamage();
    }

}
