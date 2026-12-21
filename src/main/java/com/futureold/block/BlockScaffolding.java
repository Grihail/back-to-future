package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.Direction;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.compat.Height;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Scaffolding: meta is distance from support | 8 bottom; solid only from above when not sneaking. */
public class BlockScaffolding extends Block implements BakedModels.Holder {

    public static final int STABILITY_MAX_DISTANCE = 7;

    private static final float POST = 2.0F / 16, TOP = 14.0F / 16;

    private final String name;

    BlockScaffolding(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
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

    public static int distanceOf(int meta) {
        return meta & 7;
    }

    public static boolean isBottom(int meta) {
        return (meta & 8) != 0;
    }

    // ------------------------------------------------------------------ shapes

    /** Placing (CollisionContext.isPlacement) collides with nothing: it goes where entities are. */
    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    /** getCollisionShape by the entity: no entity is 26.3's empty context, to which it is stable. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        int meta = world.getBlockMetadata(x, y, z);
        if (entity == null || isAbove(entity, y + 1) && !entity.isSneaking()) {
            // SHAPE_STABLE: the top, 14 to 16, and the four posts
            add(list, mask, x, y + TOP, z, x + 1, y + 1, z + 1);
            add(list, mask, x, y, z, x + POST, y + 1, z + POST);
            add(list, mask, x + 1 - POST, y, z, x + 1, y + 1, z + POST);
            add(list, mask, x, y, z + 1 - POST, x + POST, y + 1, z + 1);
            add(list, mask, x + 1 - POST, y, z + 1 - POST, x + 1, y + 1, z + 1);
        } else if (distanceOf(meta) != 0 && isBottom(meta) && isAbove(entity, y)) {
            // SHAPE_UNSTABLE_BOTTOM, for what is above the block below
            add(list, mask, x, y, z, x + 1, y + POST, z + 1);
        }
    }

    private static void add(List<AxisAlignedBB> list, AxisAlignedBB mask, double x0, double y0, double z0, double x1,
        double y1, double z1) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1);
        if (mask.intersectsWith(box)) {
            list.add(box);
        }
    }

    /** EntityCollisionContext.isAbove: the entity's bottom over the shape's top. */
    private static boolean isAbove(Entity entity, double top) {
        return entity.boundingBox.minY > top - 1.0E-5F;
    }

    /** In the tag climbable. */
    @Override
    public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
        return true;
    }

    /** Its top is whole: a sturdy face (torches and the like stand on it). */
    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return side == ForgeDirection.UP;
    }

    /** isValidSpawn never. */
    @Override
    public boolean canCreatureSpawn(EnumCreatureType type, IBlockAccess world, int x, int y, int z) {
        return false;
    }

    /** The entity stands in scaffolding (getInBlockState: its block). */
    public static boolean isIn(Entity entity) {
        return entity.worldObj.getBlock(
            MathHelper.floor_double(entity.posX),
            MathHelper.floor_double(entity.boundingBox.minY),
            MathHelper.floor_double(entity.posZ)) instanceof BlockScaffolding;
    }

    // ------------------------------------------------------------------ stability

    /** ScaffoldingBlock.getDistance. */
    public static int getDistance(IBlockAccess world, int x, int y, int z) {
        Block below = world.getBlock(x, y - 1, z);
        int distance = STABILITY_MAX_DISTANCE;
        if (below instanceof BlockScaffolding) {
            distance = distanceOf(world.getBlockMetadata(x, y - 1, z));
        } else if (below.isSideSolid(world, x, y - 1, z, ForgeDirection.UP)) {
            return 0;
        }
        for (int d = 0; d < 4; d++) {
            int nx = x + Direction.offsetX[d];
            int nz = z + Direction.offsetZ[d];
            if (world.getBlock(nx, y, nz) instanceof BlockScaffolding) {
                distance = Math.min(distance, distanceOf(world.getBlockMetadata(nx, y, nz)) + 1);
                if (distance == 1) {
                    break;
                }
            }
        }
        return distance;
    }

    private static boolean isBottom(IBlockAccess world, int x, int y, int z, int distance) {
        return distance > 0 && !(world.getBlock(x, y - 1, z) instanceof BlockScaffolding);
    }

    /** getStateForPlacement. */
    public static int metaAt(IBlockAccess world, int x, int y, int z) {
        int distance = getDistance(world, x, y, z);
        return distance | (isBottom(world, x, y, z, distance) ? 8 : 0);
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        return metaAt(world, x, y, z);
    }

    /** canSurvive (a falling one lands only where it stays). */
    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && getDistance(world, x, y, z) < STABILITY_MAX_DISTANCE;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (!world.isRemote) {
            world.scheduleBlockUpdate(x, y, z, this, 1);
        }
    }

    /** updateShape: looks again a tick later. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote) {
            world.scheduleBlockUpdate(x, y, z, this, 1);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        int now = metaAt(world, x, y, z);
        if (distanceOf(now) == STABILITY_MAX_DISTANCE) {
            if (distanceOf(meta) == STABILITY_MAX_DISTANCE) {
                // FallingBlockEntity.fall: the entity takes the block away on its first tick
                world.spawnEntityInWorld(new EntityFallingBlock(world, x + 0.5D, y + 0.5D, z + 0.5D, this, now));
            } else {
                world.func_147480_a(x, y, z, true);
            }
        } else if (now != meta) {
            world.setBlockMetadataWithNotify(x, y, z, now, 3);
        }
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** Scaffolding item: extends a line of scaffolding up to 7 out, or places where a support is within 7. */
    public static class ItemScaffolding extends ItemBlock {

        public ItemScaffolding(Block block) {
            super(block);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            if (stack.stackSize == 0) {
                return false;
            }
            Block clicked = world.getBlock(x, y, z);
            if (!(clicked instanceof BlockScaffolding)) {
                // As ItemBlock: the clicked block itself when it gives way (snow layer, tall grass...), else beside it
                if (!(clicked == net.minecraft.init.Blocks.snow_layer && (world.getBlockMetadata(x, y, z) & 7) < 1)
                    && !clicked.isReplaceable(world, x, y, z)) {
                    x += net.minecraft.util.Facing.offsetsXForSide[side];
                    y += net.minecraft.util.Facing.offsetsYForSide[side];
                    z += net.minecraft.util.Facing.offsetsZForSide[side];
                }
                if (Height.isOutside(world, y) || getDistance(world, x, y, z) == STABILITY_MAX_DISTANCE) {
                    return false;
                }
                return place(stack, player, world, x, y, z, side, hx, hy, hz);
            }
            int dir;
            if (player.isSneaking()) {
                dir = side;
            } else if (side == 1) {
                // context.getHorizontalDirection: south, west, north, east
                dir = net.minecraft.util.Direction.directionToFacing[MathHelper
                    .floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3];
            } else {
                dir = 1;
            }
            int dx = net.minecraft.util.Facing.offsetsXForSide[dir];
            int dy = net.minecraft.util.Facing.offsetsYForSide[dir];
            int dz = net.minecraft.util.Facing.offsetsZForSide[dir];
            int px = x + dx, py = y + dy, pz = z + dz;
            int out = 0;
            while (out < STABILITY_MAX_DISTANCE) {
                if (Height.isOutside(world, py)) {
                    if (!world.isRemote && player instanceof EntityPlayerMP && py > Height.maxY(world)) {
                        ChatComponentTranslation m = new ChatComponentTranslation("build.tooHigh", Height.maxY(world));
                        m.getChatStyle()
                            .setColor(EnumChatFormatting.RED);
                        player.addChatComponentMessage(m);
                    }
                    break;
                }
                Block b = world.getBlock(px, py, pz);
                if (!(b instanceof BlockScaffolding)) {
                    return b.isReplaceable(world, px, py, pz) && place(stack, player, world, px, py, pz, dir, hx, hy,
                        hz);
                }
                px += dx;
                py += dy;
                pz += dz;
                if (dy == 0) {
                    out++;
                }
            }
            return false;
        }

        /** BlockItem.place without the survival and the entities' check. */
        private boolean place(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            if (!player.canPlayerEdit(x, y, z, side, stack)) {
                return false;
            }
            int meta = this.field_150939_a.onBlockPlaced(world, x, y, z, side, hx, hy, hz, 0);
            if (placeBlockAt(stack, player, world, x, y, z, side, hx, hy, hz, meta)) {
                world.playSoundEffect(
                    x + 0.5D,
                    y + 0.5D,
                    z + 0.5D,
                    this.field_150939_a.stepSound.func_150496_b(),
                    (this.field_150939_a.stepSound.getVolume() + 1.0F) / 2.0F,
                    this.field_150939_a.stepSound.getPitch() * 0.8F);
                stack.stackSize--;
            }
            return true;
        }

        /** The click on scaffolding goes on to the server (ItemBlock's would check the block beside it). */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player,
            ItemStack stack) {
            return true;
        }
    }
}
