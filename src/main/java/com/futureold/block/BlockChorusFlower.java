package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.compat.BreakData;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Chorus flower: grows up or branches on random ticks, breaks without support or when hit by a projectile. */
public class BlockChorusFlower extends Block implements BakedModels.Holder {

    private static final int DEAD_AGE = 5;

    private final String name;
    private final Variants variants;

    BlockChorusFlower(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
        setTickRandomly(true);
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

    private static int age(int meta) {
        return Math.min(DEAD_AGE, meta & 7);
    }

    private Block plant() {
        return ModBlocks.get("chorus_plant");
    }

    private boolean support(World world, int x, int y, int z) {
        return ModBlocks.isAny(this.variants.get(0).support, world, x, y, z);
    }

    // ------------------------------------------------------------------ growing

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (!canSurvive(world, x, y, z)) {
            // destroyBlock without a breaker: its loot table gives nothing
            world.playAuxSFX(2001, x, y, z, BreakData.of(this, world.getBlockMetadata(x, y, z)));
            world.setBlockToAir(x, y, z);
            return;
        }
        int age = age(world.getBlockMetadata(x, y, z));
        if (age >= DEAD_AGE || !world.isAirBlock(x, y + 1, z) || y + 1 > com.futureold.compat.Height.maxY(world)) {
            return;
        }
        Block plant = plant();
        boolean growUp = false;
        boolean pillarOnSupport = false;
        Block below = world.getBlock(x, y - 1, z);
        if (support(world, x, y - 1, z)) {
            growUp = true;
        } else if (below == plant) {
            int height = 1;
            for (int i = 0; i < 4; i++) {
                if (world.getBlock(x, y - height - 1, z) != plant) {
                    if (support(world, x, y - height - 1, z)) {
                        pillarOnSupport = true;
                    }
                    break;
                }
                height++;
            }
            if (height < 2 || height <= random.nextInt(pillarOnSupport ? 5 : 4)) {
                growUp = true;
            }
        } else if (world.isAirBlock(x, y - 1, z)) {
            growUp = true;
        }
        if (growUp && allNeighborsEmpty(world, x, y + 1, z, -1) && world.isAirBlock(x, y + 2, z)) {
            world.setBlock(x, y, z, plant, 0, 2);
            placeGrown(world, x, y + 1, z, age);
        } else if (age < 4) {
            int attempts = random.nextInt(4) + (pillarOnSupport ? 1 : 0);
            boolean branched = false;
            for (int i = 0; i < attempts; i++) {
                int side = 2 + random.nextInt(4);
                int tx = x + Facing.offsetsXForSide[side];
                int tz = z + Facing.offsetsZForSide[side];
                if (world.isAirBlock(tx, y, tz) && world.isAirBlock(tx, y - 1, tz)
                    && allNeighborsEmpty(world, tx, y, tz, Facing.oppositeSide[side])) {
                    placeGrown(world, tx, y, tz, age + 1);
                    branched = true;
                }
            }
            if (branched) {
                world.setBlock(x, y, z, plant, 0, 2);
            } else {
                placeDead(world, x, y, z);
            }
        } else {
            placeDead(world, x, y, z);
        }
    }

    private void placeGrown(World world, int x, int y, int z, int age) {
        world.setBlock(x, y, z, this, age, 2);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.chorus_flower.grow", 1.0F, 1.0F);
    }

    private void placeDead(World world, int x, int y, int z) {
        world.setBlock(x, y, z, this, DEAD_AGE, 2);
        world
            .playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.chorus_flower.death", 1.0F, 1.0F);
    }

    /** Air on each side but the one ignored (-1: none). */
    private static boolean allNeighborsEmpty(World world, int x, int y, int z, int ignore) {
        for (int s = 2; s < 6; s++) {
            if (s != ignore && !world.isAirBlock(x + Facing.offsetsXForSide[s], y, z + Facing.offsetsZForSide[s])) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ where it stands

    /** canSurvive. */
    private boolean canSurvive(World world, int x, int y, int z) {
        Block plant = plant();
        if (world.getBlock(x, y - 1, z) == plant || support(world, x, y - 1, z)) {
            return true;
        }
        if (!world.isAirBlock(x, y - 1, z)) {
            return false;
        }
        boolean one = false;
        for (int s = 2; s < 6; s++) {
            int nx = x + Facing.offsetsXForSide[s];
            int nz = z + Facing.offsetsZForSide[s];
            if (world.getBlock(nx, y, nz) == plant) {
                if (one) {
                    return false;
                }
                one = true;
            } else if (!world.isAirBlock(nx, y, nz)) {
                return false;
            }
        }
        return one;
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canSurvive(world, x, y, z);
    }

    /** updateShape: not from above; one that can't stay breaks on the next tick. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canSurvive(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, 1);
        }
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        world.setBlockMetadataWithNotify(x, y, z, 0, 2);
    }

    // ------------------------------------------------------------------ projectiles

    /** An impact projectile breaks it if its owner may (a builder player, else mob griefing). */
    public static void projectileHit(World world, int x, int y, int z, Entity projectile) {
        if (world.isRemote || !(world.getBlock(x, y, z) instanceof BlockChorusFlower)
            || !(projectile instanceof EntityArrow || projectile instanceof EntitySnowball
                || projectile instanceof EntityEgg
                || projectile instanceof com.futureold.entity.EntityIceBall
                || projectile instanceof EntityFireball
                || projectile instanceof com.futureold.entity.EntityModFirework)) {
            return;
        }
        Entity owner = projectile instanceof EntityArrow ? ((EntityArrow) projectile).shootingEntity
            : projectile instanceof EntityFireball ? ((EntityFireball) projectile).shootingEntity
                : projectile instanceof com.futureold.entity.EntityModFirework
                    ? ((com.futureold.entity.EntityModFirework) projectile).owner()
                    : ((net.minecraft.entity.projectile.EntityThrowable) projectile).getThrower();
        boolean may = owner instanceof EntityPlayer ? ((EntityPlayer) owner).capabilities.allowEdit
            : owner == null || world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing");
        if (may) {
            world.func_147480_a(x, y, z, true);
        }
    }

    /** An arrow that sticks in it. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (entity instanceof EntityArrow) {
            projectileHit(world, x, y, z, entity);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(this, 1, 0));
        return out;
    }

}
