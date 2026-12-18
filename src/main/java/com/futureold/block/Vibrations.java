package com.futureold.block;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumAction;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerUseItemEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 26.3's vibrations (game events and VibrationSystem), from what 1.7.10 lets the mod see: each event has its
 * frequency (1 a step or a swim, 2 a fall, 3 an item used, 6 an entity touched, 7 a hurt, 8 eating and drinking, 9 a
 * container, door, trapdoor or gate closed, 10 one opened or a lever or button used, a note played, 11 a block changed,
 * 12 a block
 * broken or a fluid taken, 13 a block put, 14 an entity put or a lightning, 15 a death or an explosion). Sculk sensors
 * within their range hear the nearest of a tick unless wool lies between; what steps or falls while sneaking, or on
 * wool or carpet, makes none.
 */
public final class Vibrations {

    /** The steps an entity made (1.7.10's step sounds: one per whole distance walked). */
    private final Map<Entity, Integer> steps = new WeakHashMap<>();
    /** Whether a player had a container open. */
    private final Map<EntityPlayer, Boolean> open = new WeakHashMap<>();

    /** An event at a place, made by an entity (or none), heard by the sensors (server). */
    public static void emit(World world, double x, double y, double z, int frequency, Entity source) {
        if (world.isRemote || frequency <= 0 || com.futureold.spectator.Spectators.is(source)) {
            return;
        }
        if (source != null && frequency <= 2 && (source.isSneaking() || onDampener(source))) {
            if (source.isSneaking() && source instanceof EntityPlayer && heardNear(world, x, y, z)) {
                com.futureold.advancement.Triggers.player((EntityPlayer) source, "avoid_vibration");
            }
            return;
        }
        for (Object o : new java.util.ArrayList<Object>(world.loadedTileEntityList)) {
            if (o instanceof BlockSculkSensor.Tile) {
                ((BlockSculkSensor.Tile) o).offer(x, y, z, frequency, source);
            }
        }
        emitToWardens(world, x, y, z, source);
    }

    /** Whether a sensor (within 8) or a warden (within 16) would have heard it (avoid_vibration). */
    private static boolean heardNear(World world, double x, double y, double z) {
        for (Object o : world.loadedTileEntityList) {
            if (o instanceof BlockSculkSensor.Tile) {
                net.minecraft.tileentity.TileEntity t = (net.minecraft.tileentity.TileEntity) o;
                double dx = t.xCoord + 0.5D - x, dy = t.yCoord + 0.5D - y, dz = t.zCoord + 0.5D - z;
                if (dx * dx + dy * dy + dz * dz <= 64.0D) {
                    return true;
                }
            }
        }
        return !world.getEntitiesWithinAABB(
            com.futureold.entity.EntityWarden.class,
            net.minecraft.util.AxisAlignedBB.getBoundingBox(x - 16, y - 16, z - 16, x + 16, y + 16, z + 16))
            .isEmpty();
    }

    /** Wardens hear what sensors do (warden_can_listen), and a shriek besides (emitted for them alone). */
    public static void emitToWardens(World world, double x, double y, double z, Entity source) {
        com.futureold.entity.EntityWarden.hear(world, x, y, z, source);
    }

    /** {@link #occluded} for the mod's other listeners (the warden). */
    public static boolean occludedBetween(World world, double ax, double ay, double az, double bx, double by,
        double bz) {
        return occluded(world, ax, ay, az, bx, by, bz);
    }

    /** Standing on wool or carpet (26.3's dampens_vibrations). */
    private static boolean onDampener(Entity e) {
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.boundingBox.minY - 0.05D);
        int z = MathHelper.floor_double(e.posZ);
        Block below = e.worldObj.getBlock(x, y, z);
        Block at = e.worldObj.getBlock(x, y + 1, z);
        return below == Blocks.wool || at == Blocks.carpet || below == Blocks.carpet;
    }

    /** Wool between two places (26.3's occludes_vibration_signals), the places themselves not counted. */
    static boolean occluded(World world, double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax;
        double dy = by - ay;
        double dz = bz - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int n = (int) Math.ceil(len * 4);
        int fx = MathHelper.floor_double(ax);
        int fy = MathHelper.floor_double(ay);
        int fz = MathHelper.floor_double(az);
        int tx = MathHelper.floor_double(bx);
        int ty = MathHelper.floor_double(by);
        int tz = MathHelper.floor_double(bz);
        for (int i = 1; i < n; i++) {
            double t = (double) i / n;
            int x = MathHelper.floor_double(ax + dx * t);
            int y = MathHelper.floor_double(ay + dy * t);
            int z = MathHelper.floor_double(az + dz * t);
            if (x == fx && y == fy && z == fz || x == tx && y == ty && z == tz) {
                continue;
            }
            if (world.getBlock(x, y, z) == Blocks.wool) {
                return true;
            }
        }
        return false;
    }

    private static void at(Entity e, int frequency) {
        emit(e.worldObj, e.posX, e.posY, e.posZ, frequency, e);
    }

    private static void atBlock(World world, int x, int y, int z, int frequency, Entity source) {
        emit(world, x + 0.5D, y + 0.5D, z + 0.5D, frequency, source);
    }

    // ------------------------------------------------------------------ what makes vibrations

    /** Steps and swimming: one a step, as 1.7.10 plays step sounds. */
    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.entityLiving;
        if (e.worldObj.isRemote) {
            return;
        }
        int walked = (int) e.distanceWalkedModified;
        Integer last = this.steps.put(e, walked);
        if (last != null && walked > last && (e.onGround || e.isInWater())) {
            at(e, 1);
        }
        if (e instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) e;
            boolean now = p.openContainer != null && p.openContainer != p.inventoryContainer;
            Boolean was = this.open.put(p, now);
            if (was != null && was != now) {
                at(p, now ? 10 : 9);
            }
        }
    }

    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (event.distance > 1.0F) {
            at(event.entityLiving, 2);
        }
    }

    @SubscribeEvent
    public void onPlace(BlockEvent.PlaceEvent event) {
        atBlock(event.world, event.x, event.y, event.z, 13, event.player);
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent event) {
        atBlock(event.world, event.x, event.y, event.z, 12, event.getPlayer());
    }

    /** Levers, buttons, chests used: 10 (doors, trapdoors and gates: {@link #toggled}). */
    @SubscribeEvent
    public void onUse(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.entityPlayer.isSneaking()) {
            return;
        }
        Block b = event.world.getBlock(event.x, event.y, event.z);
        if (b instanceof BlockLever || b instanceof BlockButton
            || b instanceof BlockModButton
            || b instanceof BlockChest) {
            atBlock(event.world, event.x, event.y, event.z, 10, event.entityPlayer);
        }
    }

    /**
     * 26.3's BLOCK_OPEN (10) and BLOCK_CLOSE (9) of a door, trapdoor or gate, by hand or by redstone (a sensor's
     * power too, which lets sensors with trapdoors beside them pass vibrations on).
     */
    public static void toggled(World world, int x, int y, int z, Entity source) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        boolean open;
        if (b instanceof BlockDoor) {
            open = ((BlockDoor) b).func_150015_f(world, x, y, z);
        } else if (b instanceof BlockTrapDoor) {
            open = BlockTrapDoor.func_150118_d(meta);
        } else if (b instanceof BlockFenceGate) {
            open = BlockFenceGate.isFenceGateOpen(meta);
        } else {
            return;
        }
        atBlock(world, x, y, z, open ? 10 : 9, source);
    }

    /** 1.7.10's doors, trapdoors and gates play their sound (1003) whatever toggles them: heard there. */
    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (!event.world.isRemote) {
            event.world.addWorldAccess(new Toggles(event.world));
        }
    }

    private static final class Toggles implements IWorldAccess {

        private final World world;

        Toggles(World world) {
            this.world = world;
        }

        @Override
        public void playAuxSFX(EntityPlayer player, int type, int x, int y, int z, int data) {
            if (type == 1003) {
                toggled(this.world, x, y, z, player);
            }
        }

        /** A block changed that the clients are told of: the observers facing it see it. */
        @Override
        public void markBlockForUpdate(int x, int y, int z) {
            if (!this.world.getChunkProvider()
                .chunkExists(x >> 4, z >> 4)) {
                // a chunk being assembled (a spawner's tile loaded into it): reading a block would generate it again
                return;
            }
            BlockObserver.changed(this.world, x, y, z);
            com.futureold.entity.ai.PathTypes.invalidate(this.world, x, y, z);
            com.futureold.entity.ai.PathNavigation.blockChanged(this.world, x, y, z);
            com.futureold.entity.Pois.blockChanged(this.world, x, y, z);
        }

        @Override
        public void markBlockForRenderUpdate(int x, int y, int z) {}

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

        @Override
        public void playSound(String sound, double x, double y, double z, float volume, float pitch) {}

        @Override
        public void playSoundToNearExcept(EntityPlayer player, String sound, double x, double y, double z, float volume,
            float pitch) {}

        @Override
        public void spawnParticle(String particle, double x, double y, double z, double vx, double vy, double vz) {}

        @Override
        public void onEntityCreate(Entity entity) {}

        @Override
        public void onEntityDestroy(Entity entity) {}

        @Override
        public void playRecord(String record, int x, int y, int z) {}

        @Override
        public void broadcastSound(int type, int x, int y, int z, int data) {}

        @Override
        public void destroyBlockPartially(int breaker, int x, int y, int z, int progress) {}

        @Override
        public void onStaticEntitiesChanged() {}
    }

    @SubscribeEvent
    public void onInteract(EntityInteractEvent event) {
        at(event.target, 6);
    }

    @SubscribeEvent
    public void onHurt(LivingHurtEvent event) {
        at(event.entityLiving, 7);
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        at(event.entityLiving, 15);
        BlockSculkCatalyst.onDeath(event.entityLiving);
    }

    /** Eating and drinking 8, other items used to the end 3. */
    @SubscribeEvent
    public void onUseItem(PlayerUseItemEvent.Finish event) {
        EnumAction a = event.item.getItemUseAction();
        at(event.entityPlayer, a == EnumAction.eat || a == EnumAction.drink ? 8 : 3);
    }

    /** A projectile shot: 3 at its shooter's place (where it starts). */
    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (event.world.isRemote) {
            return;
        }
        if (event.entity instanceof IProjectile && event.entity.ticksExisted == 0) {
            emit(event.world, event.entity.posX, event.entity.posY, event.entity.posZ, 3, null);
        } else if (event.entity instanceof EntityLightningBolt) {
            emit(event.world, event.entity.posX, event.entity.posY, event.entity.posZ, 14, null);
        }
    }

    @SubscribeEvent
    public void onBucket(FillBucketEvent event) {
        if (event.target != null) {
            atBlock(event.world, event.target.blockX, event.target.blockY, event.target.blockZ, 12, event.entityPlayer);
        }
    }

    /** Lightning (1.7.10 adds it as a weather effect, which no event tells): 14, once a bolt. */
    private final Map<Entity, Boolean> bolts = new WeakHashMap<>();

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        for (Object o : event.world.weatherEffects) {
            if (o instanceof EntityLightningBolt && this.bolts.put((Entity) o, true) == null) {
                Entity b = (Entity) o;
                emit(event.world, b.posX, b.posY, b.posZ, 14, null);
            }
        }
    }

}
