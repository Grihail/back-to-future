package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.compat.BreakData;
import com.futureold.content.Spec;
import com.futureold.entity.EntityTurtle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Turtle eggs: up to 4, hatch on sand over time, break when stepped on; Silk Touch drops one. */
public class BlockTurtleEgg extends Block implements BakedModels.Holder, BakedModels.Keyed {

    public static final int MAX_HATCH_LEVEL = 2;
    public static final int MAX_EGGS = 4;
    /** EnvironmentAttributes.TURTLE_EGG_HATCH_CHANCE: its default, and the day timeline's keyframes. */
    private static final float HATCH_CHANCE = 0.002F;
    private static final long HATCH_ALWAYS_FROM = 21062L;
    private static final long HATCH_ALWAYS_TO = 21905L;
    /** LevelEvent.PARTICLES_TURTLE_EGG_PLACEMENT (2012): 1.7.10's bone meal particles. */
    private static final int PLACEMENT_PARTICLES = 2005;

    private final String name;
    private final String item;

    BlockTurtleEgg(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.item = spec.variants.get(0).item;
        setTickRandomly(true);
    }

    public static int eggs(int meta) {
        return (meta & 3) + 1;
    }

    public static int hatch(int meta) {
        return Math.min(MAX_HATCH_LEVEL, meta >> 2 & 3);
    }

    private static int meta(int eggs, int hatch) {
        return eggs - 1 | hatch << 2;
    }

    /** The block's meta with that many eggs, not cracked (what a turtle lays). */
    public static int metaOf(int eggs) {
        return meta(eggs, 0);
    }

    // ------------------------------------------------------------------ look

    @Override
    public String modelName() {
        return this.name;
    }

    /** The model of its state turned as 26.3's random variant of the place (WeightedVariants of 4 alike). */
    @Override
    public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
        return new String[] { world.getBlockMetadata(x, y, z) + "/" + new Random(seed(x, y, z)).nextInt(4) };
    }

    /** Mth.getSeed. */
    private static long seed(int x, int y, int z) {
        long seed = x * 3129871 ^ z * 116129781L ^ y;
        seed = seed * seed * 42317861L + seed * 11L;
        return seed >> 16;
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

    /** The item is flat, as 26.3's (item/turtle_egg). */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return FutureOld.MOD_ID + ":" + this.item;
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

    /** SHAPE_SINGLE (box 3, 0, 3 to 12, 7, 12), SHAPE_MULTIPLE (a column 14 wide, 7 high). */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16.0F;
        if (eggs(world.getBlockMetadata(x, y, z)) == 1) {
            setBlockBounds(3 * p, 0.0F, 3 * p, 12 * p, 7 * p, 12 * p);
        } else {
            setBlockBounds(p, 0.0F, p, 15 * p, 7 * p, 15 * p);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ sand and hatching

    /** onSand: sand under it. */
    public static boolean onSand(IBlockAccess world, int x, int y, int z) {
        return isSand(world, x, y - 1, z);
    }

    /** isSand: of the sand tag. */
    public static boolean isSand(IBlockAccess world, int x, int y, int z) {
        return ModBlocks.isAny(EntityTurtle.data().sand, world, x, y, z);
    }

    /** onPlace: on sand, the particles (15). */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        onPlace(world, x, y, z);
    }

    /** Called on every meta change, since 1.7.10's onBlockAdded runs only on placement. */
    static void onPlace(World world, int x, int y, int z) {
        if (onSand(world, x, y, z) && !world.isRemote) {
            world.playAuxSFX(PLACEMENT_PARTICLES, x, y, z, 15);
        }
    }

    /** shouldUpdateHatchLevel: the day timeline's turtle_egg_hatch_chance (worlds with days), else its default. */
    private static boolean shouldUpdateHatchLevel(World world) {
        float chance = HATCH_CHANCE;
        if (world.provider.isSurfaceWorld()) {
            long t = world.getWorldTime() % 24000L;
            if (t >= HATCH_ALWAYS_FROM && t < HATCH_ALWAYS_TO) {
                chance = 1.0F;
            }
        }
        return chance > 0.0F && world.rand.nextFloat() < chance;
    }

    /** randomTick: on sand, now and then a crack more; the third hatches a baby turtle an egg. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote || !shouldUpdateHatchLevel(world) || !onSand(world, x, y, z)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int hatch = hatch(meta);
        if (hatch < MAX_HATCH_LEVEL) {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":entity.turtle.egg_crack",
                0.7F,
                0.9F + random.nextFloat() * 0.2F);
            world.setBlockMetadataWithNotify(x, y, z, meta(eggs(meta), hatch + 1), 2);
            onPlace(world, x, y, z);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, null); // block_change
        } else {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":entity.turtle.egg_hatch",
                0.7F,
                0.9F + random.nextFloat() * 0.2F);
            world.setBlockToAir(x, y, z);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 12, null); // block_destroy
            for (int i = 0; i < eggs(meta); i++) {
                world.playAuxSFX(2001, x, y, z, BreakData.of(this, meta));
                EntityTurtle turtle = new EntityTurtle(world);
                turtle.setGrowingAge(-24000);
                turtle.setHomePos(x, y, z);
                turtle.setLocationAndAngles(x + 0.3D + i * 0.2D, y, z + 0.3D, 0.0F, 0.0F);
                world.spawnEntityInWorld(turtle);
            }
        }
    }

    // ------------------------------------------------------------------ breaking

    /** stepOn: an entity on the ground standing in it (its feet's place 0.2 down: getOnPosLegacy), each tick. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (entity.onGround && MathHelper.floor_double(entity.posX) == x
            && MathHelper.floor_double(entity.posY - 0.2D - entity.yOffset) == y
            && MathHelper.floor_double(entity.posZ) == z
            && !entity.isSneaking()) {
            destroyEgg(world, x, y, z, entity, 100);
        }
    }

    /** fallOn: not by zombies. */
    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float fallDistance) {
        if (!(entity instanceof net.minecraft.entity.monster.EntityZombie)
            && !(entity instanceof com.futureold.entity.EntityModZombie)) {
            destroyEgg(world, x, y, z, entity, 3);
        }
        super.onFallenUpon(world, x, y, z, entity, fallDistance);
    }

    private void destroyEgg(World world, int x, int y, int z, Entity entity, int randomness) {
        if (!world.isRemote && world.getBlock(x, y, z) == this
            && canDestroyEgg(world, x, y, z, entity)
            && world.rand.nextInt(randomness) == 0) {
            decreaseEggs(world, x, y, z, world.getBlockMetadata(x, y, z));
        }
    }

    /** decreaseEggs: its break sound; the last egg breaks the block, else one fewer (with its break particles). */
    private void decreaseEggs(World world, int x, int y, int z, int meta) {
        playBreakSound(world, x, y, z);
        int eggs = eggs(meta);
        if (eggs <= 1) {
            world.func_147480_a(x, y, z, false);
        } else {
            if (world.getBlock(x, y, z) == this) {
                world.setBlockMetadataWithNotify(x, y, z, meta(eggs - 1, hatch(meta)), 2);
                onPlace(world, x, y, z);
            } else {
                // after a player's breaking: put back (onBlockAdded)
                world.setBlock(x, y, z, this, meta(eggs - 1, hatch(meta)), 2);
            }
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 12, null); // block_destroy
            world.playAuxSFX(2001, x, y, z, BreakData.of(this, meta));
        }
    }

    /** SoundEvents.TURTLE_EGG_BREAK as decreaseEggs plays it (and a zombie's stamping at the end). */
    public static void playBreakSound(World world, int x, int y, int z) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":entity.turtle.egg_break",
            0.7F,
            0.9F + world.rand.nextFloat() * 0.2F);
    }

    /** canDestroyEgg: not turtles nor bats; a player out of spawn protection; other living things by mob griefing. */
    private static boolean canDestroyEgg(World world, int x, int y, int z, Entity entity) {
        if (entity instanceof EntityTurtle || entity instanceof EntityBat) {
            return false;
        }
        if (entity instanceof EntityPlayer) {
            MinecraftServer server = MinecraftServer.getServer();
            return server == null || !server.isBlockProtected(world, x, y, z, (EntityPlayer) entity);
        }
        return entity instanceof EntityLivingBase && world.getGameRules()
            .getGameRuleBooleanValue("mobGriefing");
    }

    /** Drops one egg only with Silk Touch, then puts back the remaining eggs. */
    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, meta);
        decreaseEggs(world, x, y, z, meta);
    }

    /** blocks/turtle_egg: nothing but with Silk Touch (one egg). */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    protected boolean canSilkHarvest() {
        return true;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(this, 1, 0);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** PushReaction.POPPED: a piston breaks it. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    // ------------------------------------------------------------------ the item

    /** Its item: on eggs of fewer than 4 (not sneaking), one more (canBeReplaced, getStateForPlacement). */
    public static class ItemTurtleEgg extends ItemBlock {

        public ItemTurtleEgg(Block block) {
            super(block);
        }

        /** The eggs one more goes to: the ones clicked, else the ones beside the face clicked; null if neither. */
        private int[] target(World world, int x, int y, int z, int side, EntityPlayer player) {
            if (player.isSneaking()) {
                return null;
            }
            Block egg = this.field_150939_a;
            if (world.getBlock(x, y, z) == egg) {
                return eggs(world.getBlockMetadata(x, y, z)) < MAX_EGGS ? new int[] { x, y, z } : null;
            }
            int ax = x + Facing.offsetsXForSide[side];
            int ay = y + Facing.offsetsYForSide[side];
            int az = z + Facing.offsetsZForSide[side];
            return world.getBlock(ax, ay, az) == egg && eggs(world.getBlockMetadata(ax, ay, az)) < MAX_EGGS
                ? new int[] { ax, ay, az }
                : null;
        }

        /** The client asks this before sending a click: vanilla's would look for room beside the eggs. */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
            return target(world, x, y, z, side, player) != null
                || super.func_150936_a(world, x, y, z, side, player, stack);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            int[] t = target(world, x, y, z, side, player);
            if (t == null) {
                return super.onItemUse(stack, player, world, x, y, z, side, hx, hy, hz);
            }
            Block egg = this.field_150939_a;
            int meta = world.getBlockMetadata(t[0], t[1], t[2]);
            if (!player.canPlayerEdit(t[0], t[1], t[2], side, stack)) {
                return false;
            }
            if (!world.isRemote) {
                // getStateForPlacement: one more, the hatch kept (its onPlace)
                world.setBlockMetadataWithNotify(
                    t[0],
                    t[1],
                    t[2],
                    meta(Math.min(MAX_EGGS, eggs(meta) + 1), hatch(meta)),
                    3);
                onPlace(world, t[0], t[1], t[2]);
                if (player instanceof EntityPlayerMP) {
                    Vibrations.emit(world, t[0] + 0.5D, t[1] + 0.5D, t[2] + 0.5D, 13, player); // block_place
                }
            }
            world.playSoundEffect(
                t[0] + 0.5D,
                t[1] + 0.5D,
                t[2] + 0.5D,
                egg.stepSound.func_150496_b(),
                (egg.stepSound.getVolume() + 1.0F) / 2.0F,
                egg.stepSound.getPitch() * 0.8F);
            if (!player.capabilities.isCreativeMode) {
                stack.stackSize--;
            }
            return true;
        }
    }
}
