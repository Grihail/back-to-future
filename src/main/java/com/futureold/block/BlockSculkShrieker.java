package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Sculk shrieker: shrieks at player vibrations or steps; meta 1 can summon a warden, meta 2 shrieking. */
public class BlockSculkShrieker extends Block implements BakedModels.Holder, ITileEntityProvider {

    static final int SHRIEKING = 2;

    private final String name;

    BlockSculkShrieker(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        setBlockBounds(0, 0, 0, 1, 0.5F, 1);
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

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 0.5F, 1);
    }

    /** The shriekers within 8 blocks of a clicking sensor hear it, when a player made the vibration. */
    static void hear(World world, int x, int y, int z, Entity source) {
        EntityPlayerMP player = tryGetPlayer(source);
        if (player == null) {
            return;
        }
        for (Object o : new java.util.ArrayList<Object>(world.loadedTileEntityList)) {
            if (o instanceof Tile) {
                Tile t = (Tile) o;
                double dx = t.xCoord - x;
                double dy = t.yCoord - y;
                double dz = t.zCoord - z;
                if (dx * dx + dy * dy + dz * dz <= 64.0D) {
                    tryShriek(world, t.xCoord, t.yCoord, t.zCoord, player);
                }
            }
        }
    }

    /** tryGetPlayer: the player, the one riding it, or the shooter or thrower of a projectile. */
    private static EntityPlayerMP tryGetPlayer(Entity source) {
        if (source instanceof EntityPlayerMP) {
            return (EntityPlayerMP) source;
        }
        if (source != null && source.riddenByEntity instanceof EntityPlayerMP) {
            return (EntityPlayerMP) source.riddenByEntity;
        }
        Entity owner = null;
        if (source instanceof net.minecraft.entity.projectile.EntityArrow) {
            owner = ((net.minecraft.entity.projectile.EntityArrow) source).shootingEntity;
        } else if (source instanceof net.minecraft.entity.projectile.EntityThrowable) {
            owner = ((net.minecraft.entity.projectile.EntityThrowable) source).getThrower();
        } else if (source instanceof net.minecraft.entity.projectile.EntityFireball) {
            owner = ((net.minecraft.entity.projectile.EntityFireball) source).shootingEntity;
        }
        return owner instanceof EntityPlayerMP ? (EntityPlayerMP) owner : null;
    }

    /** tryShriek: not shrieking; one that can summon shrieks only once it warned the player. */
    static void tryShriek(World world, int x, int y, int z, EntityPlayerMP player) {
        int meta = world.getBlockMetadata(x, y, z);
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(world.getBlock(x, y, z) instanceof BlockSculkShrieker) || (meta & SHRIEKING) != 0
            || !(te instanceof Tile)) {
            return;
        }
        Tile tile = (Tile) te;
        tile.warningLevel = 0;
        if (!canRespond(world, meta)) {
            shriek(world, x, y, z, player);
            return;
        }
        int level = com.futureold.entity.WardenSpawnTracker.tryWarn(world, x, y, z, player);
        if (level >= 0) {
            tile.warningLevel = level;
            tile.markDirty();
            shriek(world, x, y, z, player);
        }
    }

    /** 26.3's spawn_wardens (doWardenSpawning before it). */
    public static final String SPAWN_WARDENS = "doWardenSpawning";

    /** canRespond: can_summon, not in peaceful, the game rule on. */
    private static boolean canRespond(World world, int meta) {
        return (meta & 1) != 0 && world.difficultySetting != net.minecraft.world.EnumDifficulty.PEACEFUL
            && world.getGameRules()
                .getGameRuleBooleanValue(SPAWN_WARDENS);
    }

    /** tryRespond: at the 4th warning a warden comes up, else its sound; darkness to the players within 40. */
    private static void tryRespond(World world, int x, int y, int z, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof Tile) || !canRespond(world, meta) || ((Tile) te).warningLevel <= 0) {
            return;
        }
        int level = ((Tile) te).warningLevel;
        if (level < 4 || !trySummonWarden(world, x, y, z)) {
            String[] sounds = { null, "nearby_close", "nearby_closer", "nearby_closest", "listening_angry" };
            if (level < sounds.length && sounds[level] != null) {
                Random random = world.rand;
                world.playSoundEffect(
                    x + random.nextInt(21) - 10,
                    y + random.nextInt(21) - 10,
                    z + random.nextInt(21) - 10,
                    FutureOld.MOD_ID + ":entity.warden." + sounds[level],
                    5.0F,
                    1.0F);
            }
        }
        com.futureold.entity.Darkness.applyAround(world, x + 0.5D, y + 0.5D, z + 0.5D, null, 40.0D);
    }

    /** Tries 20 spots within 5 across and 6 up or down to summon a warden coming out of the ground. */
    private static boolean trySummonWarden(World world, int x, int y, int z) {
        Random random = world.rand;
        for (int i = 0; i < 20; i++) {
            int sx = x + random.nextInt(11) - 5;
            int sz = z + random.nextInt(11) - 5;
            for (int sy = y + 6; sy >= y - 6; sy--) {
                // moveToPossibleSpawnPosition: the block under a full top, nothing that collides in it
                int below = sy - 1;
                if (com.futureold.compat.Height.isOutside(world, below)) {
                    continue;
                }
                if (World.doesBlockHaveSolidTopSurface(world, sx, below, sz)
                    && world.getBlock(sx, sy, sz)
                        .getCollisionBoundingBoxFromPool(world, sx, sy, sz) == null) {
                    com.futureold.entity.EntityWarden warden = new com.futureold.entity.EntityWarden(world);
                    warden.setLocationAndAngles(sx + 0.5D, sy, sz + 0.5D, random.nextFloat() * 360.0F, 0.0F);
                    if (warden.canSpawnHere()) {
                        warden.onSpawnWithEgg(null);
                        warden.emerge();
                        world.spawnEntityInWorld(warden);
                        warden.playLivingSound();
                        return true;
                    }
                    break;
                }
            }
        }
        return false;
    }

    static void shriek(World world, int x, int y, int z, EntityPlayerMP player) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!(b instanceof BlockSculkShrieker) || (meta & SHRIEKING) != 0) {
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, meta | SHRIEKING, 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.sculk_shrieker.shriek",
            2.0F,
            0.6F + world.rand.nextFloat() * 0.4F);
        // The rings: a block event the clients see
        world.addBlockEvent(x, y, z, b, 1, 0);
        world.scheduleBlockUpdate(x, y, z, b, 90);
        // GameEvent.SHRIEK: heard by wardens
        Vibrations.emitToWardens(world, x + 0.5D, y + 0.5D, z + 0.5D, player);
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int data) {
        if (id == 1) {
            if (world.isRemote) {
                FutureOld.proxy.shriek(world, x, y, z);
            }
            return true;
        }
        return super.onBlockEventReceived(world, x, y, z, id, data);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & SHRIEKING) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & ~SHRIEKING, 2);
            tryRespond(world, x, y, z, meta);
        }
    }

    /** A player stepping on it (not sneaking). */
    @Override
    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (!world.isRemote && entity instanceof EntityPlayerMP && !entity.isSneaking()) {
            tryShriek(world, x, y, z, (EntityPlayerMP) entity);
        }
    }

    // ------------------------------------------------------------------ drops: silk touch only, 5 experience

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return true;
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(this);
    }

    @Override
    public int getExpDrop(IBlockAccess world, int meta, int fortune) {
        return 5;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        // preRemoveSideEffects: broken while shrieking, it answers at once
        if (!world.isRemote && (meta & SHRIEKING) != 0) {
            tryRespond(world, x, y, z, meta);
        }
        super.breakBlock(world, x, y, z, block, meta);
        world.removeTileEntity(x, y, z);
    }

    /** Marks a shrieker among the world's loaded tiles, so that clicking sensors find it; its warning level. */
    public static class Tile extends TileEntity {

        int warningLevel;

        @Override
        public void writeToNBT(net.minecraft.nbt.NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("warning_level", this.warningLevel);
        }

        @Override
        public void readFromNBT(net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.warningLevel = tag.getInteger("warning_level");
        }

        /** Updated (doing nothing) so that 1.7.10 keeps it in loadedTileEntityList, where it is looked for. */
        @Override
        public boolean canUpdate() {
            return true;
        }
    }

}
