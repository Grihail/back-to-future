package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Sculk sensor and calibrated sensor: hear vibrations and give a redstone signal by distance. */
public class BlockSculkSensor extends Block implements BakedModels.Holder, ITileEntityProvider {

    static final int INACTIVE = 0;
    static final int ACTIVE = 1;
    static final int COOLDOWN = 2;

    private final String name;
    final boolean calibrated;

    BlockSculkSensor(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.calibrated = spec.name.startsWith("calibrated");
        float p = 1.0F / 16;
        setBlockBounds(0, 0, 0, 1, 8 * p, 1);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    int phase(int meta) {
        return this.calibrated ? meta >> 2 & 3 : meta & 3;
    }

    int withPhase(int meta, int phase) {
        return this.calibrated ? meta & 3 | phase << 2 : phase;
    }

    int range() {
        return this.calibrated ? 16 : 8;
    }

    int activeTicks() {
        return this.calibrated ? 10 : 30;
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

    /** The calibrated one faces the way the placer looked (its amethyst away, its input before it). */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (this.calibrated) {
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            world.setBlockMetadataWithNotify(x, y, z, look, 2);
        }
    }

    /** The calibrated one's input: the redstone power from before it. */
    int input(World world, int x, int y, int z) {
        int f = world.getBlockMetadata(x, y, z) & 3;
        int[][] dirs = { { 0, 1 }, { -1, 0 }, { 0, -1 }, { 1, 0 } };
        int nx = x + dirs[f][0];
        int nz = z + dirs[f][1];
        int side = new int[] { 3, 4, 2, 5 }[f];
        return world.getIndirectPowerLevelTo(nx, y, nz, side);
    }

    // ------------------------------------------------------------------ redstone

    @Override
    public boolean canProvidePower() {
        return true;
    }

    private int power(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile && phase(world.getBlockMetadata(x, y, z)) == ACTIVE ? ((Tile) te).power : 0;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return power(world, x, y, z);
    }

    /** Strongly to the block below. */
    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return side == 1 ? power(world, x, y, z) : 0;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile && phase(world.getBlockMetadata(x, y, z)) == ACTIVE ? ((Tile) te).frequency : 0;
    }

    // ------------------------------------------------------------------ stepped on

    @Override
    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (!world.isRemote && !entity.isSneaking()
            && phase(world.getBlockMetadata(x, y, z)) == INACTIVE
            && world.getTileEntity(x, y, z) instanceof Tile) {
            Tile t = (Tile) world.getTileEntity(x, y, z);
            t.activate(15, t.frequency > 0 ? t.frequency : 1, entity);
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
    public int damageDropped(int meta) {
        return 0;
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
        super.breakBlock(world, x, y, z, block, meta);
        world.removeTileEntity(x, y, z);
    }

    /** The sensor's listening: the vibration on its way, its phase's time, its power and last frequency. */
    public static class Tile extends TileEntity {

        int power;
        int frequency;
        /** The world tick the vibration on its way arrives at (-1: none), and what it brings. */
        private long travel = -1;
        private int travelPower;
        private int travelFrequency;
        private Entity travelSource;
        /** The nearest vibration offered (distance squared; -1: none), and the tick it was offered at. */
        private double best = -1;
        private long bestTick;
        private double bx;
        private double by;
        private double bz;
        private int bf;
        private Entity bs;
        /** The world tick the phase ends at (26.3's scheduled tick; 0: none). */
        private long phaseEnd;
        /** Ticks left of the phase and of the way, as read from NBT (-1: none). */
        private int phaseLeft = -1;
        private int travelLeft = -1;

        private BlockSculkSensor block() {
            Block b = this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord);
            return b instanceof BlockSculkSensor ? (BlockSculkSensor) b : null;
        }

        /** A vibration of a tick: kept if it is heard and nearer than the others of the tick. */
        void offer(double x, double y, double z, int frequency, Entity source) {
            BlockSculkSensor b = block();
            if (b == null || this.travel >= 0 || b.phase(getBlockMetadata()) != INACTIVE) {
                return;
            }
            double cx = this.xCoord + 0.5D;
            double cy = this.yCoord + 0.5D;
            double cz = this.zCoord + 0.5D;
            double d = (x - cx) * (x - cx) + (y - cy) * (y - cy) + (z - cz) * (z - cz);
            int r = b.range();
            // Its own place's events (it clicking) are not heard
            if (d > r * r || d < 0.25D || this.best >= 0 && d >= this.best) {
                return;
            }
            if (b.calibrated) {
                int in = b.input(this.worldObj, this.xCoord, this.yCoord, this.zCoord);
                if (in > 0 && in != frequency) {
                    return;
                }
            }
            if (Vibrations.occluded(this.worldObj, x, y, z, cx, cy, cz)) {
                return;
            }
            this.best = d;
            this.bestTick = now();
            this.bx = x;
            this.by = y;
            this.bz = z;
            this.bf = frequency;
            this.bs = source;
        }

        private long now() {
            return this.worldObj.getTotalWorldTime();
        }

        /** Ends the phase on its tick and delivers a vibration a tick per block after it was made. */
        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote) {
                return;
            }
            BlockSculkSensor b = block();
            if (b == null) {
                return;
            }
            long now = now();
            if (this.phaseLeft >= 0) {
                this.phaseEnd = this.phaseLeft > 0 ? now + this.phaseLeft : 0;
                this.travel = this.travelLeft >= 0 ? now + this.travelLeft : -1;
                this.phaseLeft = -1;
            }
            if (this.phaseEnd > 0 && now >= this.phaseEnd) {
                this.phaseEnd = 0;
                int meta = getBlockMetadata();
                int phase = b.phase(meta);
                if (phase == ACTIVE) {
                    set(b, meta, COOLDOWN);
                    this.phaseEnd = now + 10;
                    this.power = 0;
                    sound("clicking_stop");
                } else if (phase == COOLDOWN) {
                    set(b, meta, INACTIVE);
                }
            }
            if (this.best >= 0 && this.travel < 0 && this.bestTick < now) {
                double dist = Math.sqrt(this.best);
                int ticks = MathHelper.floor_double(dist);
                this.travel = now + Math.max(ticks, 1) - 1;
                this.travelFrequency = this.bf;
                this.travelSource = this.bs;
                this.travelPower = Math.max(1, 15 - MathHelper.floor_double(15.0D / b.range() * dist));
                FutureOld.proxy.vibrationTo(
                    this.worldObj,
                    this.bx,
                    this.by,
                    this.bz,
                    this.xCoord + 0.5D,
                    this.yCoord + 0.5D,
                    this.zCoord + 0.5D,
                    Math.max(1, ticks));
                this.best = -1;
                this.bs = null;
            }
            if (this.travel >= 0 && now >= this.travel) {
                this.travel = -1;
                // 26.3's onReceiveVibration: only if it can still activate
                if (b.phase(getBlockMetadata()) == INACTIVE) {
                    activate(this.travelPower, this.travelFrequency, this.travelSource);
                }
                this.travelSource = null;
            }
        }

        private void set(BlockSculkSensor b, int meta, int phase) {
            this.worldObj
                .setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, b.withPhase(meta, phase), 3);
            this.worldObj.notifyBlocksOfNeighborChange(this.xCoord, this.yCoord - 1, this.zCoord, b);
            this.worldObj.func_147453_f(this.xCoord, this.yCoord, this.zCoord, b);
        }

        /** 26.3's activate: active at a power, the frequency kept; amethyst resonates, shriekers hear it. */
        void activate(int power, int frequency, Entity source) {
            BlockSculkSensor b = block();
            if (b == null) {
                return;
            }
            this.power = power;
            this.frequency = frequency;
            set(b, getBlockMetadata(), ACTIVE);
            this.phaseEnd = now() + b.activeTicks();
            sound("clicking");
            BlockSculkShrieker.hear(this.worldObj, this.xCoord, this.yCoord, this.zCoord, source);
            // GameEvent.SCULK_SENSOR_TENDRILS_CLICKING: wardens hear it (its source the vibration's)
            Vibrations.emitToWardens(this.worldObj, this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, source);
            resonate(frequency);
        }

        /** 26.3's tryResonateVibration: amethyst blocks next to it sound and pass the frequency on. */
        private void resonate(int frequency) {
            int[][] dirs = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
            for (int[] d : dirs) {
                int x = this.xCoord + d[0];
                int y = this.yCoord + d[1];
                int z = this.zCoord + d[2];
                if ("amethyst_block".equals(ModBlocks.idAt(this.worldObj, x, y, z))) {
                    this.worldObj.playSoundEffect(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        FutureOld.MOD_ID + ":block.amethyst_block.resonate",
                        1.0F,
                        1.0F);
                    Vibrations.emit(this.worldObj, x + 0.5D, y + 0.5D, z + 0.5D, frequency, null);
                }
            }
        }

        private void sound(String s) {
            this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.sculk_sensor." + s,
                1.0F,
                this.worldObj.rand.nextFloat() * 0.2F + 0.8F);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setByte("Power", (byte) this.power);
            tag.setByte("Frequency", (byte) this.frequency);
            if (this.phaseLeft >= 0) {
                // Read, not updated yet
                tag.setShort("PhaseTicks", (short) this.phaseLeft);
                tag.setShort("Travel", (short) this.travelLeft);
            } else {
                tag.setShort("PhaseTicks", (short) (this.phaseEnd > 0 ? Math.max(1, this.phaseEnd - now()) : 0));
                // The vibration on its way (its source is not kept)
                tag.setShort("Travel", (short) (this.travel >= 0 ? Math.max(0, this.travel - now()) : -1));
            }
            tag.setByte("TravelPower", (byte) this.travelPower);
            tag.setByte("TravelFrequency", (byte) this.travelFrequency);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.power = tag.getByte("Power");
            this.frequency = tag.getByte("Frequency");
            // Ticks left, made world ticks when the tile first updates (the world is not set yet)
            this.phaseLeft = tag.getShort("PhaseTicks");
            this.travelLeft = tag.hasKey("Travel") ? tag.getShort("Travel") : -1;
            this.travelPower = tag.getByte("TravelPower");
            this.travelFrequency = tag.getByte("TravelFrequency");
        }
    }

}
