package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;
import com.futureold.entity.ConduitPower;
import com.google.gson.Gson;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** The conduit: powers players in water around it and hunts monsters with a full frame. */
public class BlockConduit extends Block implements ITileEntityProvider {

    /** Block.cube(6.0): 6 pixels across, in the middle of the block. */
    private static final float MIN = 5.0F / 16;
    private static final float MAX = 11.0F / 16;

    private final String sprite;
    private IIcon particle;

    BlockConduit(Spec.BlockSpec spec, Material material) {
        super(material);
        this.sprite = Variants.sprites(spec.variants.get(0))[0];
        this.isBlockContainer = true;
        setBlockBounds(MIN, MIN, MIN, MAX, MAX, MAX);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.particle = register.registerIcon(FutureOld.MOD_ID + ":" + this.sprite);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.particle;
    }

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

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(MIN, MIN, MIN, MAX, MAX, MAX);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(MIN, MIN, MIN, MAX, MAX, MAX);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x + MIN, y + MIN, z + MIN, x + MAX, y + MAX, z + MAX);
    }

    /** isPathfindable: never. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    // ------------------------------------------------------------------ the frame (conduit.json)

    /** 26.3's tag conduit_effect_block (references). */
    static final class Data {

        List<String> frame = Collections.emptyList();
    }

    private static Data data;

    static Data data() {
        if (data == null) {
            try (InputStream in = BlockConduit.class.getResourceAsStream("/assets/futureold/conduit.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("conduit.json", e);
                data = new Data();
            }
        }
        return data;
    }

    // ------------------------------------------------------------------ the tile

    /** ConduitBlockEntity: its shape, effect and target, on both sides (the client draws and makes particles). */
    public static class Tile extends TileEntity {

        private static final int MIN_ACTIVE_SIZE = 16;
        private static final int MIN_KILL_SIZE = 42;
        private static final int KILL_RANGE = 8;

        public int tickCount;
        private float activeRotation;
        private boolean active;
        private boolean hunting;
        /** The frame's blocks found: x, y, z of each. */
        private final List<int[]> effectBlocks = new ArrayList<>();
        private long nextAmbientSoundActivation;
        /** EntityReference: the target's UUID (saved), the entity last found for it, its id for the client. */
        private UUID destroyTarget;
        private EntityLivingBase targetEntity;
        private int targetId = -1;

        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote) {
                clientTick();
            } else {
                serverTick();
            }
        }

        private void clientTick() {
            this.tickCount++;
            long gameTime = this.worldObj.getTotalWorldTime();
            if (gameTime % 40L == 0L) {
                this.active = updateShape();
                updateHunting();
            }
            Entity target = this.targetId >= 0 ? this.worldObj.getEntityByID(this.targetId) : null;
            animationTick(target instanceof EntityLivingBase ? (EntityLivingBase) target : null);
            if (this.active) {
                this.activeRotation++;
            }
        }

        private void serverTick() {
            this.tickCount++;
            long gameTime = this.worldObj.getTotalWorldTime();
            if (gameTime % 40L == 0L) {
                boolean active = updateShape();
                if (active != this.active) {
                    sound(active ? "activate" : "deactivate");
                }
                this.active = active;
                updateHunting();
                if (active) {
                    applyEffects();
                    updateAndAttackTarget(this.effectBlocks.size() >= MIN_KILL_SIZE);
                }
            }
            if (this.active) {
                if (gameTime % 80L == 0L) {
                    sound("ambient");
                }
                if (gameTime > this.nextAmbientSoundActivation) {
                    this.nextAmbientSoundActivation = gameTime + 60L + this.worldObj.rand.nextInt(40);
                    sound("ambient.short");
                }
            }
        }

        private void sound(String event) {
            this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.conduit." + event,
                1.0F,
                1.0F);
        }

        private void updateHunting() {
            this.hunting = this.effectBlocks.size() >= MIN_KILL_SIZE;
        }

        /** Water all about it (the conduit itself holding some), then the frame's blocks counted: 16 make it active. */
        private boolean updateShape() {
            this.effectBlocks.clear();
            World w = this.worldObj;
            int x = this.xCoord;
            int y = this.yCoord;
            int z = this.zCoord;
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        if (!Water.has(w, x + ox, y + oy, z + oz)) {
                            return false;
                        }
                    }
                }
            }
            List<String> frame = data().frame;
            for (int ox = -2; ox <= 2; ox++) {
                for (int oy = -2; oy <= 2; oy++) {
                    for (int oz = -2; oz <= 2; oz++) {
                        int ax = Math.abs(ox);
                        int ay = Math.abs(oy);
                        int az = Math.abs(oz);
                        if ((ax > 1 || ay > 1 || az > 1)
                            && (ox == 0 && (ay == 2 || az == 2) || oy == 0 && (ax == 2 || az == 2)
                                || oz == 0 && (ax == 2 || ay == 2))
                            && ModBlocks.isAny(frame, w, x + ox, y + oy, z + oz)) {
                            this.effectBlocks.add(new int[] { x + ox, y + oy, z + oz });
                        }
                    }
                }
            }
            return this.effectBlocks.size() >= MIN_ACTIVE_SIZE;
        }

        /** Vec3i.closerThan: the block positions' squared distance under the range's square. */
        private boolean closerThan(Entity e, double range) {
            double dx = MathHelper.floor_double(e.posX) - this.xCoord;
            double dy = MathHelper.floor_double(e.posY) - this.yCoord;
            double dz = MathHelper.floor_double(e.posZ) - this.zCoord;
            return dx * dx + dy * dy + dz * dz < range * range;
        }

        /** Conduit power for 13 s to the players in water or rain within 16 blocks per 7 of the frame (up to 96). */
        private void applyEffects() {
            int effectRange = this.effectBlocks.size() / 7 * 16;
            int x = this.xCoord;
            int y = this.yCoord;
            int z = this.zCoord;
            int height = Height.maxY(this.worldObj) - Height.minY(this.worldObj) + 1;
            AxisAlignedBB bb = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1)
                .expand(effectRange, effectRange, effectRange)
                .addCoord(0.0D, height, 0.0D);
            List<?> players = this.worldObj.getEntitiesWithinAABB(EntityPlayer.class, bb);
            for (Object o : players) {
                EntityPlayer player = (EntityPlayer) o;
                if (closerThan(player, effectRange) && player.isWet()) {
                    ConduitPower.give(player, 260);
                }
            }
        }

        private EntityLivingBase resolve(UUID id) {
            if (id == null) {
                return null;
            }
            EntityLivingBase e = this.targetEntity;
            if (e != null && !e.isDead && e.worldObj == this.worldObj && id.equals(e.getUniqueID())) {
                return e;
            }
            for (Object o : this.worldObj.loadedEntityList) {
                if (o instanceof EntityLivingBase && id.equals(((EntityLivingBase) o).getUniqueID())) {
                    return (EntityLivingBase) o;
                }
            }
            return null;
        }

        private void updateAndAttackTarget(boolean isActive) {
            UUID newTarget = updateDestroyTarget(isActive);
            EntityLivingBase target = resolve(newTarget);
            this.targetEntity = target;
            if (target != null) {
                this.worldObj.playSoundEffect(
                    target.posX,
                    target.posY,
                    target.posZ,
                    FutureOld.MOD_ID + ":block.conduit.attack.target",
                    1.0F,
                    1.0F);
                target.attackEntityFrom(DamageSource.magic, 4.0F);
            }
            int id = target != null ? target.getEntityId() : -1;
            if (!java.util.Objects.equals(newTarget, this.destroyTarget) || id != this.targetId) {
                this.destroyTarget = newTarget;
                this.targetId = id;
                markDirty();
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }
        }

        private UUID updateDestroyTarget(boolean isActive) {
            if (!isActive) {
                return null;
            }
            if (this.destroyTarget == null) {
                return selectNewTarget();
            }
            EntityLivingBase e = resolve(this.destroyTarget);
            return e != null && e.isEntityAlive() && closerThan(e, KILL_RANGE) ? this.destroyTarget : null;
        }

        /** A monster in water or rain within 8 blocks of it, at random. */
        private UUID selectNewTarget() {
            AxisAlignedBB bb = AxisAlignedBB
                .getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 1, this.zCoord + 1)
                .expand(KILL_RANGE, KILL_RANGE, KILL_RANGE);
            List<EntityLivingBase> candidates = new ArrayList<>();
            for (Object o : this.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, bb)) {
                EntityLivingBase e = (EntityLivingBase) o;
                if (e instanceof IMob && e.isWet()) {
                    candidates.add(e);
                }
            }
            return candidates.isEmpty() ? null
                : candidates.get(this.worldObj.rand.nextInt(candidates.size()))
                    .getUniqueID();
        }

        /** The nautilus particles: from the frame's blocks now and then to above it, and about its target. */
        private void animationTick(EntityLivingBase target) {
            java.util.Random random = this.worldObj.rand;
            double hh = MathHelper.sin((this.tickCount + 35) * 0.1F) / 2.0F + 0.5F;
            hh = (hh * hh + hh) * 0.3F;
            double ex = this.xCoord + 0.5D;
            double ey = this.yCoord + 1.5D + hh;
            double ez = this.zCoord + 0.5D;
            for (int[] pos : this.effectBlocks) {
                if (random.nextInt(50) == 0) {
                    float dx = -0.5F + random.nextFloat() + (pos[0] - this.xCoord);
                    float dy = -2.0F + random.nextFloat() + (pos[1] - this.yCoord);
                    float dz = -0.5F + random.nextFloat() + (pos[2] - this.zCoord);
                    FutureOld.proxy.nautilus(this.worldObj, ex, ey, ez, dx, dy, dz);
                }
            }
            if (target != null) {
                float randx = (-0.5F + random.nextFloat()) * (3.0F + target.width);
                float randy = -1.0F + random.nextFloat() * target.height;
                float randz = (-0.5F + random.nextFloat()) * (3.0F + target.width);
                FutureOld.proxy.nautilus(
                    this.worldObj,
                    target.posX,
                    target.boundingBox.minY + target.getEyeHeight(),
                    target.posZ,
                    randx,
                    randy,
                    randz);
            }
        }

        public boolean isActive() {
            return this.active;
        }

        public boolean isHunting() {
            return this.hunting;
        }

        /** getActiveRotation: in radians, turning back a little each tick while active. */
        public float getActiveRotation(float partial) {
            return (this.activeRotation + partial) * -0.0375F;
        }

        /** Render box reaches past the block so the wind and cage stay drawn. */
        @Override
        @SideOnly(Side.CLIENT)
        public AxisAlignedBB getRenderBoundingBox() {
            return AxisAlignedBB
                .getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 2, this.zCoord + 1);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.destroyTarget != null) {
                tag.setLong("TargetMost", this.destroyTarget.getMostSignificantBits());
                tag.setLong("TargetLeast", this.destroyTarget.getLeastSignificantBits());
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.destroyTarget = tag.hasKey("TargetMost")
                ? new UUID(tag.getLong("TargetMost"), tag.getLong("TargetLeast"))
                : null;
        }

        /** getUpdatePacket: the target (its id, which the client finds it by). */
        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            EntityLivingBase target = resolve(this.destroyTarget);
            tag.setInteger("TargetId", target != null ? target.getEntityId() : -1);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            this.targetId = packet.func_148857_g()
                .getInteger("TargetId");
        }
    }

    // ------------------------------------------------------------------ the item

    /** The conduit's item: uncommon (Items.CONDUIT). */
    public static class ItemConduit extends ItemBlock {

        public ItemConduit(Block block) {
            super(block);
        }

        @Override
        public EnumRarity getRarity(ItemStack stack) {
            return EnumRarity.uncommon;
        }
    }
}
