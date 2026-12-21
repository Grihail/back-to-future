package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import com.futureold.compat.Height;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** End gateway: invisible, unbreakable block that teleports entities to its exit and then cools down. */
public class BlockEndGateway extends BlockContainer {

    /** LevelEvent.END_GATEWAY_SPAWN: the explosion and the gateway's sound (client/EffectParticles). */
    public static final int SPAWN_EVENT = 3000;
    /** TheEndGatewayBlockEntity's times. */
    private static final int SPAWN_TIME = 200, COOLDOWN_TIME = 40, ATTENTION_INTERVAL = 2400;

    BlockEndGateway(Spec.BlockSpec spec, Material material) {
        super(material);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {}

    /** Its model's particle: obsidian. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return Blocks.obsidian.getIcon(side, 0);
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
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return null;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    /** PushReaction.BLOCK. */
    @Override
    public int getMobilityFlag() {
        return 2;
    }

    /** dragon_immune, wither_immune. */
    @Override
    public boolean canEntityDestroy(IBlockAccess world, int x, int y, int z, Entity entity) {
        return !(entity instanceof EntityDragon) && !(entity instanceof EntityWither);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** animateTick: a portal particle for each face it shows, thrown out of the middle along x or z. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (!(world.getTileEntity(x, y, z) instanceof Tile tile)) {
            return;
        }
        int count = tile.particleAmount();
        for (int i = 0; i < count; i++) {
            double px = x + random.nextDouble();
            double py = y + random.nextDouble();
            double pz = z + random.nextDouble();
            double xa = (random.nextDouble() - 0.5D) * 0.5D;
            double ya = (random.nextDouble() - 0.5D) * 0.5D;
            double za = (random.nextDouble() - 0.5D) * 0.5D;
            int flip = random.nextInt(2) * 2 - 1;
            if (random.nextBoolean()) {
                pz = z + 0.5D + 0.25D * flip;
                za = random.nextFloat() * 2.0F * flip;
            } else {
                px = x + 0.5D + 0.25D * flip;
                xa = random.nextFloat() * 2.0F * flip;
            }
            world.spawnParticle("portal", px, py, pz, xa, ya, za);
        }
    }

    /** entityInside. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof Tile tile) {
            tile.entityInside(entity);
        }
    }

    // ------------------------------------------------------------------ placing (live world)

    /** Places a gateway with bedrock above and below it, as EndGatewayFeature does. */
    public static void placeGateway(World world, int ox, int oy, int oz, int[] exit, boolean exact) {
        Block gateway = ModBlocks.get("end_gateway");
        for (int x = ox - 1; x <= ox + 1; x++) {
            for (int y = oy - 2; y <= oy + 2; y++) {
                for (int z = oz - 1; z <= oz + 1; z++) {
                    boolean sameX = x == ox, sameY = y == oy, sameZ = z == oz;
                    boolean end = Math.abs(y - oy) == 2;
                    if (sameX && sameY && sameZ) {
                        world.setBlock(x, y, z, gateway, 0, 3);
                        if (exit != null && world.getTileEntity(x, y, z) instanceof Tile tile) {
                            tile.setExitPosition(exit, exact);
                        }
                    } else if (sameY) {
                        world.setBlock(x, y, z, Blocks.air, 0, 3);
                    } else if (end && sameX && sameZ) {
                        world.setBlock(x, y, z, Blocks.bedrock, 0, 3);
                    } else if ((sameX || sameZ) && !end) {
                        world.setBlock(x, y, z, Blocks.bedrock, 0, 3);
                    } else {
                        world.setBlock(x, y, z, Blocks.air, 0, 3);
                    }
                }
            }
        }
    }

    /** Places an end island: discs of end stone shrinking downwards from the origin. */
    static void placeIsland(World world, int ox, int oy, int oz, long seed) {
        Random random = new Random(seed);
        float size = random.nextInt(3) + 4.0F;
        for (int y = 0; size > 0.5F; y--) {
            for (int x = MathHelper.floor_float(-size); x <= MathHelper.ceiling_float_int(size); x++) {
                for (int z = MathHelper.floor_float(-size); z <= MathHelper.ceiling_float_int(size); z++) {
                    if (x * x + z * z <= (size + 1.0F) * (size + 1.0F)) {
                        world.setBlock(ox + x, oy + y, oz + z, Blocks.end_stone, 0, 3);
                    }
                }
            }
            size -= random.nextInt(2) + 0.5F;
        }
    }

    /** BlockPos.asLong. */
    static long asLong(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | (long) y & 0xFFFL | ((long) z & 0x3FFFFFFL) << 12;
    }

    // ------------------------------------------------------------------ the tile

    /** TheEndGatewayBlockEntity: its age, its cooldown, its exit (saved as 26.3's: Age, exit_portal, ExactTeleport). */
    public static class Tile extends TileEntity {

        private long age;
        private int teleportCooldown;
        private int[] exitPortal;
        private boolean exactTeleport;

        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote) {
                // beamAnimationTick
                this.age++;
                if (isCoolingDown()) {
                    this.teleportCooldown--;
                }
                return;
            }
            // portalTick
            boolean spawning = isSpawning(), coolingDown = isCoolingDown();
            this.age++;
            if (coolingDown) {
                this.teleportCooldown--;
            } else if (this.age % ATTENTION_INTERVAL == 0L) {
                triggerCooldown();
            }
            if (spawning != isSpawning() || coolingDown != isCoolingDown()) {
                markDirty();
            }
            catchProjectiles();
        }

        /** Sends projectiles whose last move crossed the gateway into it. */
        private void catchProjectiles() {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1,
                this.yCoord + 1, this.zCoord + 1);
            List<?> near = this.worldObj.getEntitiesWithinAABB(Entity.class, box.expand(4.0D, 4.0D, 4.0D));
            for (Object o : near) {
                Entity e = (Entity) o;
                if (!(e instanceof EntityThrowable || e instanceof EntityArrow || e instanceof EntityFireball)
                    || e.isDead) {
                    continue;
                }
                Vec3 from = Vec3.createVectorHelper(e.prevPosX, e.prevPosY, e.prevPosZ);
                Vec3 to = Vec3.createVectorHelper(e.posX, e.posY, e.posZ);
                if (box.isVecInside(to) || box.calculateIntercept(from, to) != null) {
                    entityInside(e);
                }
            }
        }

        /** EndGatewayBlock.entityInside and the teleport (its getPortalDestination, at once). */
        void entityInside(Entity entity) {
            if (entity.ridingEntity != null || entity.isDead || isCoolingDown()) {
                return;
            }
            triggerCooldown();
            if (entity.timeUntilPortal > 0) {
                // setAsInsidePortal on the portal cooldown: it starts again
                entity.timeUntilPortal = entity.getPortalCooldown();
                return;
            }
            double[] to = portalPosition((WorldServer) this.worldObj);
            if (to == null) {
                return;
            }
            if (entity instanceof EntityPlayerMP player) {
                // the block it entered (enter_block): it is gone before the player's tick looks
                com.futureold.advancement.Triggers.block(player, "enter_block", this.worldObj, this.xCoord,
                    this.yCoord, this.zCoord);
            }
            Entity rider = entity.riddenByEntity;
            if (rider != null) {
                rider.mountEntity(null);
            }
            teleport(entity, to[0], to[1], to[2]);
            if (rider != null) {
                teleport(rider, to[0], to[1], to[2]);
                rider.mountEntity(entity);
            }
        }

        /** TeleportTransition: a pearl at rest with no look, others keep theirs (Relative.DELTA, ROTATION). */
        private static void teleport(Entity entity, double x, double y, double z) {
            if (entity instanceof EntityEnderPearl) {
                // Keep the chunks around the exit loaded, or the pearl hangs there and never lands
                int cx = MathHelper.floor_double(x) >> 4, cz = MathHelper.floor_double(z) >> 4;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        entity.worldObj.getChunkFromChunkCoords(cx + dx, cz + dz);
                    }
                }
                entity.motionX = entity.motionY = entity.motionZ = 0.0D;
                entity.setLocationAndAngles(x, y, z, 0.0F, 0.0F);
            } else if (entity instanceof EntityPlayerMP player) {
                player.playerNetServerHandler.setPlayerLocation(x, y, z, player.rotationYaw, player.rotationPitch);
            } else {
                entity.setLocationAndAngles(x, y, z, entity.rotationYaw, entity.rotationPitch);
            }
            entity.fallDistance = 0.0F;
            entity.timeUntilPortal = entity.getPortalCooldown();
        }

        boolean isSpawning() {
            return this.age < SPAWN_TIME;
        }

        boolean isCoolingDown() {
            return this.teleportCooldown > 0;
        }

        public float spawnPercent(float partialTicks) {
            return MathHelper.clamp_float((this.age + partialTicks) / SPAWN_TIME, 0.0F, 1.0F);
        }

        public float cooldownPercent(float partialTicks) {
            return 1.0F - MathHelper.clamp_float((this.teleportCooldown - partialTicks) / COOLDOWN_TIME, 0.0F, 1.0F);
        }

        public boolean spawning() {
            return isSpawning();
        }

        public boolean coolingDown() {
            return isCoolingDown();
        }

        void triggerCooldown() {
            if (!this.worldObj.isRemote) {
                this.teleportCooldown = COOLDOWN_TIME;
                this.worldObj.addBlockEvent(this.xCoord, this.yCoord, this.zCoord, getBlockType(), 1, 0);
                markDirty();
            }
        }

        @Override
        public boolean receiveClientEvent(int id, int data) {
            if (id == 1) {
                this.teleportCooldown = COOLDOWN_TIME;
                return true;
            }
            return super.receiveClientEvent(id, data);
        }

        public void setExitPosition(int[] exit, boolean exact) {
            this.exactTeleport = exact;
            this.exitPortal = exit.clone();
            markDirty();
        }

        /** Where an entity entering goes, or null; in the End finds or builds an exit with a gateway back. */
        double[] portalPosition(WorldServer world) {
            if (this.exitPortal == null && world.provider.dimensionId == 1) {
                int[] exit = findOrCreateValidTeleportPos(world, this.xCoord, this.yCoord, this.zCoord);
                exit[1] += 10;
                placeGateway(world, exit[0], exit[1], exit[2], new int[] { this.xCoord, this.yCoord, this.zCoord },
                    false);
                setExitPosition(exit, this.exactTeleport);
            }
            if (this.exitPortal == null) {
                return null;
            }
            int[] pos = this.exactTeleport ? this.exitPortal : findExitPosition(world, this.exitPortal);
            return new double[] { pos[0] + 0.5D, pos[1], pos[2] + 0.5D };
        }

        private static int[] findExitPosition(World world, int[] exit) {
            int[] pos = findTallestBlock(world, exit[0], exit[1] + 2, exit[2], 5, false);
            pos[1]++;
            return pos;
        }

        private static int[] findOrCreateValidTeleportPos(WorldServer world, int gx, int gy, int gz) {
            double[] tentative = findExitPortalXZPosTentative(world, gx, gz);
            Chunk chunk = chunkAt(world, tentative);
            int[] exit = findValidSpawnInChunk(chunk);
            if (exit == null) {
                int x = MathHelper.floor_double(tentative[0] + 0.5D), z = MathHelper.floor_double(tentative[1] + 0.5D);
                exit = new int[] { x, 75, z };
                placeIsland(world, x, 75, z, asLong(x, 75, z));
            }
            return findTallestBlock(world, exit[0], exit[1], exit[2], 16, true);
        }

        /** 1024 out from 0, 0 through the gateway, then back past filled chunks and on past empty ones (16 each). */
        private static double[] findExitPortalXZPosTentative(WorldServer world, int gx, int gz) {
            double length = Math.sqrt((double) gx * gx + (double) gz * gz);
            double dx = length < 1.0E-5D ? 0.0D : gx / length, dz = length < 1.0E-5D ? 0.0D : gz / length;
            double[] pos = { dx * 1024.0D, dz * 1024.0D };
            for (int limit = 16; !isChunkEmpty(world, pos) && limit-- > 0;) {
                pos[0] -= dx * 16.0D;
                pos[1] -= dz * 16.0D;
            }
            for (int limit = 16; isChunkEmpty(world, pos) && limit-- > 0;) {
                pos[0] += dx * 16.0D;
                pos[1] += dz * 16.0D;
            }
            return pos;
        }

        private static Chunk chunkAt(World world, double[] xz) {
            return world.getChunkFromChunkCoords(MathHelper.floor_double(xz[0] / 16.0D),
                MathHelper.floor_double(xz[1] / 16.0D));
        }

        /** getHighestFilledSectionIndex() == -1. */
        private static boolean isChunkEmpty(World world, double[] xz) {
            for (ExtendedBlockStorage s : chunkAt(world, xz).getBlockStorageArray()) {
                if (s != null && !s.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        /** The end stone with two blocks of room over it nearest 0, 0, 0, from y 30 to the top filled section. */
        private static int[] findValidSpawnInChunk(Chunk chunk) {
            int x0 = chunk.xPosition << 4, z0 = chunk.zPosition << 4;
            int maxY = chunk.getTopFilledSegment() + 16 - 1;
            int[] closest = null;
            double closestDist = 0.0D;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int y = 30; y <= maxY; y++) {
                        if (chunk.getBlock(lx, y, lz) == Blocks.end_stone && !chunk.getBlock(lx, y + 1, lz)
                            .isNormalCube() && !chunk.getBlock(lx, y + 2, lz)
                                .isNormalCube()) {
                            double cx = x0 + lx + 0.5D, cy = y + 0.5D, cz = z0 + lz + 0.5D;
                            double dist = cx * cx + cy * cy + cz * cz;
                            if (closest == null || dist < closestDist) {
                                closest = new int[] { x0 + lx, y, z0 + lz };
                                closestDist = dist;
                            }
                        }
                    }
                }
            }
            return closest;
        }

        /** The highest full block within dist around (the middle only with bedrock allowed), or around. */
        private static int[] findTallestBlock(World world, int ax, int ay, int az, int dist, boolean allowBedrock) {
            int[] tallest = null;
            int top = Height.isCubic(world) ? Height.scanCeiling(world, ay) : Height.maxY(world);
            int bottom = Height.scanFloor(world, ay);
            for (int xd = -dist; xd <= dist; xd++) {
                for (int zd = -dist; zd <= dist; zd++) {
                    if (xd != 0 || zd != 0 || allowBedrock) {
                        for (int y = top; y > (tallest == null ? bottom : tallest[1]); y--) {
                            Block b = world.getBlock(ax + xd, y, az + zd);
                            if (b.isNormalCube() && (allowBedrock || b != Blocks.bedrock)) {
                                tallest = new int[] { ax + xd, y, az + zd };
                                break;
                            }
                        }
                    }
                }
            }
            return tallest == null ? new int[] { ax, ay, az } : tallest;
        }

        /** shouldRenderFace: the neighbour on that side does not hide it. */
        public boolean shouldRenderFace(int side) {
            int x = this.xCoord + net.minecraft.util.Facing.offsetsXForSide[side];
            int y = this.yCoord + net.minecraft.util.Facing.offsetsYForSide[side];
            int z = this.zCoord + net.minecraft.util.Facing.offsetsZForSide[side];
            return !this.worldObj.getBlock(x, y, z)
                .isOpaqueCube();
        }

        int particleAmount() {
            int count = 0;
            for (int side = 0; side < 6; side++) {
                if (shouldRenderFace(side)) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.age = tag.getLong("Age");
            int[] exit = tag.getIntArray("exit_portal");
            this.exitPortal = exit.length == 3 ? exit : null;
            this.exactTeleport = tag.getBoolean("ExactTeleport");
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setLong("Age", this.age);
            if (this.exitPortal != null) {
                tag.setIntArray("exit_portal", this.exitPortal);
            }
            if (this.exactTeleport) {
                tag.setBoolean("ExactTeleport", true);
            }
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            writeToNBT(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            readFromNBT(packet.func_148857_g());
        }

        /** getViewDistance: 256. */
        @Override
        @SideOnly(Side.CLIENT)
        public double getMaxRenderDistanceSquared() {
            return 256.0D * 256.0D;
        }

        /** The beam reaches the top of the world. */
        @Override
        @SideOnly(Side.CLIENT)
        public AxisAlignedBB getRenderBoundingBox() {
            return INFINITE_EXTENT_AABB;
        }
    }
}
