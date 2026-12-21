package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Weeping and twisting vines: a growing tip with an age and the plant behind it. */
public class BlockNetherVines extends Block implements IGrowable, IShearable {

    static final int MAX_AGE = 25;

    private final Variants variants;
    private final boolean head;
    /** Twisting vines grow up, weeping vines down. */
    private final boolean up;
    private final String family;

    BlockNetherVines(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.head = !spec.name.endsWith("_plant");
        this.up = spec.name.startsWith("twisting");
        this.family = this.up ? "twisting_vines" : "weeping_vines";
        setTickRandomly(this.head);
    }

    private Block headBlock() {
        return ModBlocks.get(this.family);
    }

    private Block bodyBlock() {
        return ModBlocks.get(this.family + "_plant");
    }

    private boolean isFamily(Block b) {
        return b == headBlock() || b == bodyBlock();
    }

    /** The way it grows: +1 up, -1 down. */
    private int dir() {
        return this.up ? 1 : -1;
    }

    @SideOnly(Side.CLIENT)
    private IIcon plantIcon;

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        this.plantIcon = register.registerIcon(FutureOld.MOD_ID + ":" + this.family + "_plant");
    }

    /** The item (26.3's: the plant's sprite, the tip's being only a part of a block). */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.plantIcon;
    }

    /** In the world: its own sprite. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return this.variants.icon(0, 0);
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

    /** 26.3's shapes: the tip 8 pixels wide and 15 (9 for the weeping tip, at the top) long, the plant 14. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        if (!this.head) {
            setBlockBounds(p, 0, p, 15 * p, 1, 15 * p);
        } else if (this.up) {
            setBlockBounds(4 * p, 0, 4 * p, 12 * p, 15 * p, 12 * p);
        } else {
            setBlockBounds(4 * p, 9 * p, 4 * p, 12 * p, 1, 12 * p);
        }
    }

    @Override
    public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
        return true;
    }

    // ------------------------------------------------------------------ where it holds

    /** The block it grows from (below twisting vines, above weeping ones) holds it. */
    private boolean held(World world, int x, int y, int z) {
        int ay = y - dir();
        Block from = world.getBlock(x, ay, z);
        return isFamily(from) || Support.full(world, x, ay, z, this.up ? ForgeDirection.UP : ForgeDirection.DOWN);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && held(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        if (!held(world, x, y, z)) {
            // Broken the next tick, as 26.3's (a long vine goes block by block, not all in one call)
            world.scheduleBlockUpdate(x, y, z, this, 1);
            return;
        }
        boolean beyond = isFamily(world.getBlock(x, y + dir(), z));
        if (this.head && beyond) {
            world.setBlock(x, y, z, bodyBlock(), 0, 3);
        } else if (!this.head && !beyond) {
            world.setBlock(x, y, z, headBlock(), 0, 3);
            TileAge te = TileAge.at(world, x, y, z);
            if (te != null) {
                te.age = 0;
            }
        }
    }

    // ------------------------------------------------------------------ growth

    @Override
    public boolean hasTileEntity(int meta) {
        return this.head;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return this.head ? new TileAge(world.rand.nextInt(MAX_AGE)) : null;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        if (!held(world, x, y, z)) {
            world.func_147480_a(x, y, z, true);
            return;
        }
        if (!this.head) {
            return;
        }
        TileAge te = TileAge.at(world, x, y, z);
        int age = te == null ? 0 : te.age;
        if (age < MAX_AGE && random.nextDouble() < 0.1D && world.isAirBlock(x, y + dir(), z)) {
            placeTip(world, x, y + dir(), z, Math.min(MAX_AGE, age + 1));
        }
    }

    /** A new tip of an age; the tip behind turns into plant. */
    private void placeTip(World world, int x, int y, int z, int age) {
        world.setBlock(x, y, z, headBlock(), 0, 3);
        TileAge te = TileAge.at(world, x, y, z);
        if (te != null) {
            te.age = age;
        }
    }

    /** The tip of the vine this block is in. */
    private int tipY(World world, int x, int y, int z) {
        while (world.getBlock(x, y, z) == bodyBlock()) {
            y += dir();
        }
        return y;
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        int tip = tipY(world, x, y, z);
        return world.getBlock(x, tip, z) == headBlock() && world.isAirBlock(x, tip + dir(), z);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    /** 26.3's performBonemeal with NetherVines.getBlocksToGrowWhenBonemealed. */
    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int tip = tipY(world, x, y, z);
        TileAge te = TileAge.at(world, x, tip, z);
        int age = Math.min(MAX_AGE, (te == null ? 0 : te.age) + 1);
        int n = 1;
        while (random.nextDouble() < 0.826D) {
            n++;
        }
        int at = tip + dir();
        for (int i = 0; i < n && world.isAirBlock(x, at, z); i++) {
            placeTip(world, x, at, z, age);
            at += dir();
            age = Math.min(MAX_AGE, age + 1);
        }
    }

    /** Shears on the tip: it grows no more. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        TileAge te = this.head ? TileAge.at(world, x, y, z) : null;
        if (held == null || held.getItem() != Items.shears || te == null || te.age >= MAX_AGE) {
            return false;
        }
        if (!world.isRemote) {
            te.age = MAX_AGE;
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.growing_plant.crop",
                1.0F,
                1.0F);
            held.damageItem(1, player);
        }
        return true;
    }

    // ------------------------------------------------------------------ drops

    /** 1 time in 3, more with fortune (0.33, 0.55, 0.77, 1). */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        float[] chances = { 0.33F, 0.55F, 0.77F, 1.0F };
        if (world.rand.nextFloat() < chances[Math.min(fortune, 3)]) {
            out.add(new ItemStack(Item.getItemFromBlock(headBlock())));
        }
        return out;
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(headBlock()));
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Item.getItemFromBlock(headBlock())));
        return out;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(headBlock());
    }

}
