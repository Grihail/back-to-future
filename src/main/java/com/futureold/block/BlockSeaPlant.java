package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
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
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Kelp and seagrass: live only in a water source, grow on random ticks and with bone meal, shears stop them. */
public class BlockSeaPlant extends Block implements IGrowable, IShearable, ModBlocks.HasVariants, BakedModels.Holder {

    static final int MAX_AGE = 25;

    private final Variants variants;
    private final String name;
    private final boolean kelp;
    private final boolean head;
    private final boolean tall;

    BlockSeaPlant(Spec.BlockSpec spec) {
        // Not Material.water: vanilla's liquids would take it for water; it holds its own (waterlog/Waterlog)
        super(Material.plants);
        this.variants = new Variants(spec);
        this.name = spec.name;
        this.kelp = spec.kind.equals("kelp");
        this.head = spec.name.equals("kelp");
        this.tall = spec.kind.equals("tall_seagrass");
        setTickRandomly(this.head);
        // Its cell is water: it dims the light as water does (1.7.10's water: 3 a block)
        setLightOpacity(3);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    private static Block kelpHead() {
        return ModBlocks.get("kelp");
    }

    private static Block kelpBody() {
        return ModBlocks.get("kelp_plant");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        if (!this.kelp) {
            BakedModels.registerIcons(register);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, 0);
    }

    /** The item is flat, with 26.3's own sprite (kelp, seagrass). */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        String item = this.variants.get(0).item;
        return item == null ? null : FutureOld.MOD_ID + ":" + item;
    }

    @Override
    public int getRenderType() {
        return this.kelp ? 1 : BakedModels.renderType;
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
        if (this.head) {
            setBlockBounds(0, 0, 0, 1, 9 * p, 1);
        } else if (this.kelp || this.tall) {
            setBlockBounds(2 * p, 0, 2 * p, 14 * p, 1, 14 * p);
        } else {
            setBlockBounds(2 * p, 0, 2 * p, 14 * p, 12 * p, 14 * p);
        }
    }

    // ------------------------------------------------------------------ where it lives

    private boolean isKelp(Block b) {
        return b == kelpHead() || b == kelpBody();
    }

    private boolean onGround(World world, int x, int y, int z) {
        Block below = world.getBlock(x, y - 1, z);
        if (this.kelp && isKelp(below) || this.tall && world.getBlockMetadata(x, y, z) == 8 && below == this) {
            return true;
        }
        BlockCube magma = below instanceof BlockCube ? (BlockCube) below : null;
        if (magma != null && magma.isMagma(world.getBlockMetadata(x, y - 1, z))) {
            return false;
        }
        return Support.full(world, x, y - 1, z, ForgeDirection.UP);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return Water.isSource(world, x, y, z) && onGround(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!onGround(world, x, y, z) || this.tall && !otherHalf(world, x, y, z)
            || !Waterlog.isWaterlogged(world, x, y, z)) {
            world.func_147480_a(x, y, z, false);
            return;
        }
        if (this.kelp) {
            boolean above = isKelp(world.getBlock(x, y + 1, z));
            if (this.head && above) {
                world.setBlock(x, y, z, kelpBody(), 0, 3);
            } else if (!this.head && !above) {
                world.setBlock(x, y, z, kelpHead(), 0, 3);
                TileAge te = TileAge.at(world, x, y, z);
                if (te != null) {
                    te.age = 0;
                }
            }
        }
    }

    private boolean otherHalf(World world, int x, int y, int z) {
        boolean upper = world.getBlockMetadata(x, y, z) == 8;
        return world.getBlock(x, upper ? y - 1 : y + 1, z) == this;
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
        if (!this.head || world.isRemote) {
            return;
        }
        TileAge te = TileAge.at(world, x, y, z);
        int age = te == null ? 0 : te.age;
        if (age < MAX_AGE && random.nextDouble() < 0.14D) {
            grow(world, x, y, z, age);
        }
    }

    /** A new head above (in a water source), one older; the head below turns into body. */
    private void grow(World world, int x, int y, int z, int age) {
        if (Water.isSource(world, x, y + 1, z)) {
            world.setBlock(x, y + 1, z, kelpHead(), 0, 3);
            TileAge above = TileAge.at(world, x, y + 1, z);
            if (above != null) {
                above.age = Math.min(MAX_AGE, age + 1);
            }
        }
    }

    /** The head of the kelp this block belongs to. */
    private int headY(World world, int x, int y, int z) {
        while (world.getBlock(x, y, z) == kelpBody()) {
            y++;
        }
        return y;
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        if (this.tall) {
            return false;
        }
        if (this.kelp) {
            int top = headY(world, x, y, z);
            return world.getBlock(x, top, z) == kelpHead() && Water.isSource(world, x, top + 1, z);
        }
        return Water.isSource(world, x, y + 1, z);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        if (this.kelp) {
            int top = headY(world, x, y, z);
            TileAge te = TileAge.at(world, x, top, z);
            grow(world, x, top, z, te == null ? 0 : te.age);
            return;
        }
        // Seagrass: tall seagrass, its upper half in the water above
        Block tallBlock = ModBlocks.get("tall_seagrass");
        world.setBlock(x, y + 1, z, tallBlock, 8, 2);
        world.setBlock(x, y, z, tallBlock, 0, 3);
    }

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

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        if (this.kelp) {
            return this.variants.drops(this, meta, fortune, world.rand);
        }
        return new ArrayList<>();
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return !this.kelp;
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Item.getItemFromBlock(ModBlocks.get("seagrass")), this.tall ? 2 : 1));
        return out;
    }

    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        // A tall seagrass goes as a whole
        if (this.tall) {
            int oy = meta == 8 ? y - 1 : y + 1;
            if (world.getBlock(x, oy, z) == this) {
                world.setBlockToAir(x, oy, z);
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(this.kelp ? kelpHead() : ModBlocks.get("seagrass"));
    }

}
