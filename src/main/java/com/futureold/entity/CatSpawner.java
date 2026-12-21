package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.village.Village;
import net.minecraft.village.VillageDoorInfo;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Cat spawner: once a minute a cat near a village with enough beds or in a swamp hut. */
public final class CatSpawner {

    private int nextTick;

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote
            || event.world.provider.dimensionId != 0
            || !event.world.getGameRules()
                .getGameRuleBooleanValue("doMobSpawning")) {
            return;
        }
        tick((WorldServer) event.world);
    }

    private void tick(WorldServer world) {
        if (--this.nextTick > 0) {
            return;
        }
        this.nextTick = 1200;
        if (world.playerEntities.isEmpty()) {
            return;
        }
        net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer) world.playerEntities
            .get(world.rand.nextInt(world.playerEntities.size()));
        int x = (8 + world.rand.nextInt(24)) * (world.rand.nextBoolean() ? -1 : 1);
        int z = (8 + world.rand.nextInt(24)) * (world.rand.nextBoolean() ? -1 : 1);
        x += MathHelper.floor_double(player.posX);
        int y = MathHelper.floor_double(player.posY);
        z += MathHelper.floor_double(player.posZ);
        for (int cx = (x - 10) >> 4; cx <= (x + 10) >> 4; cx++) {
            for (int cz = (z - 10) >> 4; cz <= (z + 10) >> 4; cz++) {
                if (!world.theChunkProviderServer.chunkExists(cx, cz)) {
                    return;
                }
            }
        }
        if (!com.futureold.entity.spawn.MobTypes26.isSpawnPositionOk(com.futureold.entity.spawn.MobTypes26.get("cat"), world, x, y, z)) {
            return;
        }
        if (com.futureold.entity.spawn.CustomSpawners26.isCloseToVillage(world, x, y, z)) {
            spawnInVillage(world, x, y, z);
        } else if (inSwampHut(world, x, y, z)) {
            spawnInHut(world, x, y, z);
        }
    }

    private static void spawnInVillage(World world, int x, int y, int z) {
        int homes = Pois.inRange(world, x, y, z, 48, t -> t == Pois.HOME, Pois.Occupancy.IS_OCCUPIED).size();
        Village village = world.villageCollectionObj == null ? null : world.villageCollectionObj.findNearestVillage(x, y, z, 32);
        if (homes <= 4 && village != null) {
            // 1.7.10's village: its doors are its homes
            homes = 0;
            for (VillageDoorInfo door : village.getVillageDoorInfoList()) {
                if (door.getDistanceSquared(x, y, z) <= 48 * 48) {
                    homes++;
                }
            }
        }
        if (homes > 4 && cats(world, x, y, z, 48).size() < 5) {
            spawnCat(world, x, y, z, false);
        }
    }

    private static void spawnInHut(World world, int x, int y, int z) {
        if (cats(world, x, y, z, 16).isEmpty()) {
            spawnCat(world, x, y, z, true);
        }
    }

    private static List<?> cats(World world, int x, int y, int z, int radius) {
        return world.getEntitiesWithinAABB(
            EntityCat.class,
            AxisAlignedBB.getBoundingBox(x - radius, y - 8, z - radius, x + 1 + radius, y + 9, z + 1 + radius));
    }

    private static void spawnCat(World world, int x, int y, int z, boolean makePersistent) {
        EntityCat cat = new EntityCat(world);
        cat.onSpawnWithEgg(null);
        if (makePersistent) {
            cat.func_110163_bv();
        }
        cat.setLocationAndAngles(x + 0.5D, y, z + 0.5D, 0.0F, 0.0F);
        world.spawnEntityInWorld(cat);
    }

    /** Whether the spot is in a swamp hut. */
    public static boolean inSwampHut(World world, int x, int y, int z) {
        if (world.isRemote) {
            return false;
        }
        com.futureold.worldgen.platform.ChunkProvider26 p = com.futureold.worldgen.platform.ChunkProvider26.of(world);
        if (p != null) {
            return p.inStructure("minecraft:swamp_hut", x, y, z);
        }
        List<?> spawns = world.getChunkProvider()
            .getPossibleCreatures(EnumCreatureType.monster, x, y, z);
        return spawns != null && spawns.size() == 1
            && ((BiomeGenBase.SpawnListEntry) spawns.get(0)).entityClass == EntityWitch.class;
    }
}
