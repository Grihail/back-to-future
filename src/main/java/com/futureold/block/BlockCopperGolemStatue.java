package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.entity.EntityCopperGolem;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Copper golem statue: four poses in meta, ages like copper, an axe wakes it into a golem. */
public class BlockCopperGolemStatue extends Block implements ITileEntityProvider {

    public static final String[] POSES = { "standing", "sitting", "running", "star" };
    /** The item's 26.3 block_state of its pose: {BlockStateTag: {copper_golem_pose: <pose>}}. */
    public static final String POSE_KEY = "copper_golem_pose";

    private final Variants variants;
    @SideOnly(Side.CLIENT)
    private IIcon particle;

    BlockCopperGolemStatue(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        // Block.column(10, 0, 14)
        setBlockBounds(3.0F / 16, 0.0F, 3.0F / 16, 13.0F / 16, 14.0F / 16, 13.0F / 16);
    }

    public static int facing(int meta) {
        return meta & 3;
    }

    public static int pose(int meta) {
        return meta >> 2 & 3;
    }

    /** The texture of its age: entity/copper_golem/<this>.png (the waxed ones the plain one's). */
    public String texture() {
        return this.variants.get(0).special;
    }

    /** Waxed: its copper's stage is past oxidized. */
    public static boolean isWaxed(Block b, int meta) {
        int[] e = Copper.of(b, meta);
        return e != null && e[1] >= 4;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.particle = register.registerIcon(FutureOld.MOD_ID + ":" + Variants.sprites(this.variants.get(0))[0]);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.particle;
    }

    /** Drawn by its tile's renderer. */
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

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** An unwaxed one ages as copper. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

    /** getStateForPlacement: facing the placer; the item's pose and name. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, (look + 2) & 3 | poseOf(stack) << 2, 2);
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile && stack.hasDisplayName()) {
            ((Tile) te).name = stack.getDisplayName();
            te.markDirty();
        }
    }

    // ------------------------------------------------------------------ use

    /** An axe or honeycomb acts as on copper; anything else switches the pose. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getHeldItem();
        int meta = world.getBlockMetadata(x, y, z);
        int[] e = Copper.of(this, meta);
        boolean waxed = e != null && e[1] >= 4;
        if (held != null && isAxe(held)) {
            if (waxed || e == null || e[1] != 0) {
                return false;
            }
            if (!world.isRemote) {
                TileEntity te = world.getTileEntity(x, y, z);
                EntityCopperGolem golem = te instanceof Tile ? ((Tile) te).removeStatue(meta) : null;
                held.damageItem(1, player);
                if (held.stackSize <= 0) {
                    player.destroyCurrentEquippedItem();
                }
                if (golem != null) {
                    world.spawnEntityInWorld(golem);
                    world.setBlockToAir(x, y, z);
                }
            }
            return true;
        }
        if (held != null && !waxed && ModItems.is(held, "honeycomb")) {
            return false;
        }
        if (!world.isRemote) {
            updatePose(world, x, y, z, meta, player);
        }
        return true;
    }

    private static boolean isAxe(ItemStack held) {
        return held.getItem() instanceof ItemAxe || held.getItem()
            .getToolClasses(held)
            .contains("axe");
    }

    /** updatePose: the next pose (after the star, standing), the sound, a vibration (block_change). */
    protected void updatePose(World world, int x, int y, int z, int meta, EntityPlayer player) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":entity.copper_golem_become_statue",
            1.0F,
            1.0F);
        int next = (pose(meta) + 1) % POSES.length;
        world.setBlockMetadataWithNotify(x, y, z, facing(meta) | next << 2, 3);
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, player);
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    /** getAnalogOutputSignal: the pose's ordinal + 1. */
    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return pose(world.getBlockMetadata(x, y, z)) + 1;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        // affectNeighborsAfterRemoval: the comparators about
        world.func_147453_f(x, y, z, block);
    }

    // ------------------------------------------------------------------ drops

    /** Kept until its drops are known (its name is its tile's). */
    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (willHarvest) {
            return true;
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, meta);
        world.setBlockToAir(x, y, z);
    }

    /** Itself, with its pose (copy_state) and name (copy_components). */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        TileEntity te = world.getTileEntity(x, y, z);
        out.add(item(this, pose(meta), te instanceof Tile ? ((Tile) te).name : null));
        return out;
    }

    /** getCloneItemStack: the item of its pose and name. */
    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        return item(this, pose(world.getBlockMetadata(x, y, z)), te instanceof Tile ? ((Tile) te).name : null);
    }

    /** CopperGolemStatueBlockEntity.getItem: the statue's item with the pose and the name. */
    public static ItemStack item(Block block, int pose, String name) {
        ItemStack out = new ItemStack(block);
        NBTTagCompound state = new NBTTagCompound();
        state.setString(POSE_KEY, POSES[pose & 3]);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("BlockStateTag", state);
        out.setTagCompound(tag);
        if (name != null) {
            out.setStackDisplayName(name);
        }
        return out;
    }

    /** The pose of an item (standing when it says none). */
    public static int poseOf(ItemStack stack) {
        if (stack != null && stack.hasTagCompound()) {
            String p = stack.getTagCompound()
                .getCompoundTag("BlockStateTag")
                .getString(POSE_KEY);
            for (int i = 0; i < POSES.length; i++) {
                if (POSES[i].equals(p)) {
                    return i;
                }
            }
        }
        return 0;
    }

    /** Its item: of the block's look (client/CopperGolemStatueRender.Item). */
    public static class ItemStatue extends ItemBlock {

        public ItemStatue(Block block) {
            super(block);
        }
    }

    // ------------------------------------------------------------------ the tile

    /** CopperGolemStatueBlockEntity: the golem's name. */
    public static class Tile extends TileEntity {

        public String name;

        @Override
        public boolean canUpdate() {
            return false;
        }

        /** createStatue: the golem's name. */
        public void createStatue(EntityCopperGolem golem) {
            this.name = golem.hasCustomNameTag() ? golem.getCustomNameTag() : null;
            markDirty();
        }

        /** Turns the statue back into a named copper golem standing in its place. */
        public EntityCopperGolem removeStatue(int meta) {
            EntityCopperGolem golem = new EntityCopperGolem(this.worldObj);
            if (this.name != null) {
                golem.setCustomNameTag(this.name);
            }
            // Direction.toYRot of south, west, north, east
            float yaw = facing(meta) * 90.0F;
            golem.setLocationAndAngles(this.xCoord + 0.5D, this.yCoord, this.zCoord + 0.5D, yaw, 0.0F);
            golem.rotationYawHead = yaw;
            golem.renderYawOffset = yaw;
            golem.playSpawnSound();
            return golem;
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.name != null) {
                tag.setString("CustomName", this.name);
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.name = tag.hasKey("CustomName") ? tag.getString("CustomName") : null;
        }
    }
}
