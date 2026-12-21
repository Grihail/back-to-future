package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Glow lichen: a six-face mask split over four block ids, meta holds the low four bits. */
public class BlockGlowLichen extends Block {

    /** Render type of the client's renderer (set by the client). */
    public static int renderType;

    /** The four ids, by mask >> 4. */
    final BlockGlowLichen[] parts;
    private final int part;
    private final String texture;
    /** Its item's own sprite (resin clump's item/resin_clump), or null: the block's. */
    private final String itemSprite;
    /** Sculk vein: taken by silk touch only, 1 experience otherwise. */
    final boolean sculk;
    @SideOnly(Side.CLIENT)
    private IIcon icon;

    BlockGlowLichen(Spec.BlockSpec spec, int part) {
        this(spec, part, new BlockGlowLichen[4]);
    }

    private BlockGlowLichen(Spec.BlockSpec spec, int part, BlockGlowLichen[] parts) {
        super(Material.vine);
        this.parts = parts;
        this.part = part;
        this.texture = Variants.sprites(spec.variants.get(0))[0];
        this.itemSprite = spec.variants.get(0).item;
        this.sculk = spec.name.equals("sculk_vein");
        parts[part] = this;
    }

    /** The other three ids; call once on the first. */
    BlockGlowLichen[] makeParts(Spec.BlockSpec spec) {
        for (int k = 1; k < 4; k++) {
            new BlockGlowLichen(spec, k, this.parts);
        }
        return this.parts;
    }

    public int mask(int meta) {
        return this.part << 4 | meta & 15;
    }

    int mask(IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b instanceof BlockGlowLichen && ((BlockGlowLichen) b).parts == this.parts
            ? ((BlockGlowLichen) b).mask(world.getBlockMetadata(x, y, z))
            : 0;
    }

    /** Sets the faces of a cell: the id and meta of the mask, or air for none. */
    void set(World world, int x, int y, int z, int mask) {
        if (mask == 0) {
            world.setBlockToAir(x, y, z);
        } else {
            world.setBlock(x, y, z, this.parts[mask >> 4], mask & 15, 3);
        }
    }

    static boolean holds(IBlockAccess world, int x, int y, int z, int face) {
        ForgeDirection d = ForgeDirection.getOrientation(face);
        return CaveBlocks.solidSide(world, x + d.offsetX, y + d.offsetY, z + d.offsetZ, d.getOpposite());
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.icon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.icon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return this.itemSprite == null ? null : FutureOld.MOD_ID + ":" + this.itemSprite;
    }

    @Override
    public int getRenderType() {
        return renderType;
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
    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    /** The box around all its faces. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int mask = mask(world, x, y, z);
        float t = 1.0F / 16;
        float[] lo = { 1, 1, 1 };
        float[] hi = { 0, 0, 0 };
        for (int face = 0; face < 6; face++) {
            if ((mask & 1 << face) == 0) {
                continue;
            }
            float[] a = { 0, 0, 0 };
            float[] b = { 1, 1, 1 };
            int axis = face < 2 ? 1 : face < 4 ? 2 : 0;
            if ((face & 1) == 0) {
                b[axis] = t;
            } else {
                a[axis] = 1 - t;
            }
            for (int i = 0; i < 3; i++) {
                lo[i] = Math.min(lo[i], a[i]);
                hi[i] = Math.max(hi[i], b[i]);
            }
        }
        if (mask == 0) {
            setBlockBounds(0, 0, 0, 1, 1, 1);
        } else {
            setBlockBounds(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]);
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    /** One face's thin box (a pixel deep), in the block. */
    private void faceBounds(int face) {
        float t = 1.0F / 16;
        float[] a = { 0, 0, 0 };
        float[] b = { 1, 1, 1 };
        int axis = face < 2 ? 1 : face < 4 ? 2 : 0;
        if ((face & 1) == 0) {
            b[axis] = t;
        } else {
            a[axis] = 1 - t;
        }
        setBlockBounds(a[0], a[1], a[2], b[0], b[1], b[2]);
    }

    /** The face last aimed at (its place and face), whose box the selection shows. */
    private int aimX;
    private int aimY = -1;
    private int aimZ;
    private int aimFace;

    /** Aimed at by its faces only, as 26.3's shape (the box round them all was most of the block). */
    @Override
    public net.minecraft.util.MovingObjectPosition collisionRayTrace(World world, int x, int y, int z,
        net.minecraft.util.Vec3 from, net.minecraft.util.Vec3 to) {
        int mask = mask(world, x, y, z);
        net.minecraft.util.MovingObjectPosition best = null;
        double dist = Double.MAX_VALUE;
        int bestFace = -1;
        for (int face = 0; face < 6; face++) {
            if ((mask & 1 << face) == 0) {
                continue;
            }
            faceBounds(face);
            net.minecraft.util.MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, from, to);
            if (hit != null && hit.hitVec.squareDistanceTo(from) < dist) {
                dist = hit.hitVec.squareDistanceTo(from);
                best = hit;
                bestFace = face;
            }
        }
        if (bestFace >= 0) {
            this.aimX = x;
            this.aimY = y;
            this.aimZ = z;
            this.aimFace = bestFace;
        }
        setBlockBoundsBasedOnState(world, x, y, z);
        return best;
    }

    /** The selection: the face aimed at. */
    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        if (x == this.aimX && y == this.aimY && z == this.aimZ && (mask(world, x, y, z) & 1 << this.aimFace) != 0) {
            faceBounds(this.aimFace);
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                x + this.minX,
                y + this.minY,
                z + this.minZ,
                x + this.maxX,
                y + this.maxY,
                z + this.maxZ);
            setBlockBoundsBasedOnState(world, x, y, z);
            return box;
        }
        return super.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        int mask = mask(world, x, y, z);
        int kept = 0;
        for (int face = 0; face < 6; face++) {
            if ((mask & 1 << face) != 0 && holds(world, x, y, z, face)) {
                kept |= 1 << face;
            }
        }
        if (kept != mask) {
            int lost = Integer.bitCount(mask & ~kept);
            dropBlockAsItem(world, x, y, z, new ItemStack(Item.getItemFromBlock(this.parts[0]), lost));
            set(world, x, y, z, kept);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (this.sculk) {
            // Silk touch only (createStackedBlock)
            return out;
        }
        out.add(new ItemStack(Item.getItemFromBlock(this.parts[0]), Integer.bitCount(mask(meta))));
        return out;
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return this.sculk || super.canSilkHarvest(world, player, x, y, z, meta);
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(this.parts[0]), Integer.bitCount(mask(meta)));
    }

    @Override
    public int getExpDrop(IBlockAccess world, int meta, int fortune) {
        return this.sculk ? 1 : 0;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return Item.getItemFromBlock(this.parts[0]);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(this.parts[0]);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        for (int face = 0; face < 6; face++) {
            if (holds(world, x, y, z, face)) {
                return true;
            }
        }
        return false;
    }

    /** Lichen item: adds a face to an existing lichen or starts a new one. */
    public static class ItemLichen extends ItemBlock {

        public ItemLichen(Block block) {
            super(block);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            BlockGlowLichen lichen = (BlockGlowLichen) this.field_150939_a;
            int cx = x;
            int cy = y;
            int cz = z;
            int[] order;
            if (lichen.mask(world, x, y, z) != 0) {
                int back = ForgeDirection.getOrientation(side)
                    .getOpposite()
                    .ordinal();
                order = new int[] { back, 0, 1, 2, 3, 4, 5 };
            } else {
                ForgeDirection d = ForgeDirection.getOrientation(side);
                cx += d.offsetX;
                cy += d.offsetY;
                cz += d.offsetZ;
                order = new int[] { d.getOpposite()
                    .ordinal() };
            }
            if (!player.canPlayerEdit(cx, cy, cz, side, stack)) {
                return false;
            }
            int mask = lichen.mask(world, cx, cy, cz);
            if (mask == 0 && !world.getBlock(cx, cy, cz)
                .isReplaceable(world, cx, cy, cz)) {
                return false;
            }
            for (int face : order) {
                if ((mask & 1 << face) == 0 && holds(world, cx, cy, cz, face)) {
                    if (!world.isRemote) {
                        lichen.set(world, cx, cy, cz, mask | 1 << face);
                    }
                    world.playSoundEffect(
                        cx + 0.5D,
                        cy + 0.5D,
                        cz + 0.5D,
                        lichen.stepSound.func_150496_b(),
                        (lichen.stepSound.getVolume() + 1.0F) / 2.0F,
                        lichen.stepSound.getPitch() * 0.8F);
                    stack.stackSize--;
                    return true;
                }
            }
            return false;
        }
    }

}
