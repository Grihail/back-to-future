package com.futureold.block;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockIce;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.StatList;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.futureold.FutureOld;
import com.futureold.compat.BreakData;
import com.futureold.content.Spec;
import com.futureold.entity.EntityShulker;
import com.futureold.entity.EntityTags;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** 26.4 brittle ice: cracks a step under living entities and breaks at age 3, leaving air. */
public class BlockBrittleIce extends BlockIce implements ModBlocks.HasVariants {

    private static final int TICK_DELAY = 24;
    private static final int MAX_AGE = 3;

    private final Variants variants;

    /** The places with a tick scheduled (CrackingIceBlock's): the world's time it ends, per world. */
    private static final Map<World, Map<Long, Long>> TICKS = new WeakHashMap<>();

    BlockBrittleIce(Spec.BlockSpec spec) {
        super();
        this.variants = new Variants(spec);
        setTickRandomly(false);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    /** brittle_ice_<age>. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, Math.min(meta & 3, MAX_AGE));
    }

    /** IceBlock.skipRendering: no face against face_occluding_ice_blocks (ice, brittle ice, frosted ice). */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.ice || b instanceof BlockBrittleIce || b instanceof BlockFrostedIce) {
            return false;
        }
        return super.shouldSideBeRendered(world, x, y, z, side);
    }

    /** No random ticks; a scheduled tick does nothing (CrackingIceBlock has no tick of its own). */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {}

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(this, 1, 0);
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    /** IceBlock.playerDestroy, melting into air: only Silk Touch drops it, else nothing is left. */
    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        if (EnchantmentHelper.getSilkTouchModifier(player)) {
            super.harvestBlock(world, player, x, y, z, meta);
            return;
        }
        player.addStat(StatList.mineBlockStatArray[Block.getIdFromBlock(this)], 1);
        player.addExhaustion(0.025F);
    }

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    /** Only polar bears spawn on it (isValidSpawn); 1.7.10 does not say which creature asks, so none does. */
    @Override
    public boolean canCreatureSpawn(EnumCreatureType type, IBlockAccess world, int x, int y, int z) {
        return false;
    }

    // ------------------------------------------------------------------ cracking

    /** BrittleIceBlock.stepOn (server). */
    private void stepOn(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || !shouldEntityIncreaseCracking(entity, world, x, y, z) || scheduled(world, x, y, z)) {
            return;
        }
        if (slightlyMelt(world, x, y, z)) {
            propagateMelting(world, x, y, z);
        }
        schedule(world, x, y, z);
    }

    private static boolean shouldEntityIncreaseCracking(Entity entity, World world, int x, int y, int z) {
        if (!(entity instanceof EntityLivingBase) || EntityTags.is(entity, "does_not_break_brittle_ice")) {
            return false;
        }
        if (entity instanceof EntityPlayer) {
            MinecraftServer server = MinecraftServer.getServer();
            return server == null || !server.isBlockProtected(world, x, y, z, (EntityPlayer) entity);
        }
        return world.getGameRules()
            .getGameRuleBooleanValue("mobGriefing");
    }

    /** CrackingIceBlock.propagateMelting. */
    private void propagateMelting(World world, int x, int y, int z) {
        for (int side = 0; side < 6; side++) {
            int nx = x + Facing.offsetsXForSide[side];
            int ny = y + Facing.offsetsYForSide[side];
            int nz = z + Facing.offsetsZForSide[side];
            if (world.getBlock(nx, ny, nz) == this && !slightlyMelt(world, nx, ny, nz)) {
                schedule(world, nx, ny, nz);
            }
        }
    }

    /** CrackingIceBlock.slightlyMelt: a step older, or broken at age 3 (true). */
    private boolean slightlyMelt(World world, int x, int y, int z) {
        int age = world.getBlockMetadata(x, y, z) & 3;
        if (age < MAX_AGE) {
            world.setBlockMetadataWithNotify(x, y, z, age + 1, 2);
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.brittle_ice.crack",
                1.0F,
                1.0F);
            if (age == 0) {
                // Level event 2014 (addDestroyBlockEffect) of the state before
                world.playAuxSFX(BlockStrawBed.DESTROY_PARTICLES, x, y, z, BreakData.of(this, 0));
            }
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, null);
            return false;
        }
        // melt: destroyBlock(pos, false)
        world.func_147480_a(x, y, z, false);
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 12, null);
        return true;
    }

    private static boolean scheduled(World world, int x, int y, int z) {
        Map<Long, Long> ticks = TICKS.get(world);
        if (ticks == null) {
            return false;
        }
        Long end = ticks.get(key(x, y, z));
        return end != null && end > world.getTotalWorldTime();
    }

    /** scheduleTick: kept if one is already scheduled there. */
    private static void schedule(World world, int x, int y, int z) {
        long now = world.getTotalWorldTime();
        Map<Long, Long> ticks = TICKS.computeIfAbsent(world, w -> new HashMap<>());
        if (ticks.size() > 256) {
            for (Iterator<Long> it = ticks.values()
                .iterator(); it.hasNext();) {
                if (it.next() <= now) {
                    it.remove();
                }
            }
        }
        Long end = ticks.get(key(x, y, z));
        if (end == null || end <= now) {
            ticks.put(key(x, y, z), now + TICK_DELAY);
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    /** The stepOn of living entities: on the ground, the block 0.2 under their feet; a shulker on the block below. */
    public static final class Steps {

        @SubscribeEvent
        public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
            EntityLivingBase e = event.entityLiving;
            if (e.worldObj.isRemote) {
                return;
            }
            int x = MathHelper.floor_double(e.posX);
            int z = MathHelper.floor_double(e.posZ);
            int y;
            if (e instanceof EntityShulker) {
                if (((EntityShulker) e).getAttachFace() != 0) {
                    return;
                }
                y = MathHelper.floor_double(e.posY) - 1;
            } else if (e.onGround) {
                y = MathHelper.floor_double(e.boundingBox.minY - 0.2D);
            } else {
                return;
            }
            Block b = e.worldObj.getBlock(x, y, z);
            if (b instanceof BlockBrittleIce) {
                ((BlockBrittleIce) b).stepOn(e.worldObj, x, y, z, e);
            }
        }
    }
}
