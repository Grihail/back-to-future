package com.futureold.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEndPortal;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityEndPortal;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.chunk.Chunk;

import com.futureold.ModConfig;
import com.futureold.block.Vibrations;
import com.futureold.compat.Height;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 26.3's EnderDragonFight in 1.7.10's End (saved with the End as "futureold_ender_dragon_fight"): the exit portal at
 * 0, 0 (EndPodiumFeature), the dragon's death (its experience, the portal opened, the egg the first time) and the
 * respawn: four end crystals on the portal's rim start it, the portals in the arena turn to end stone and one shut
 * portal stands where they lay, the crystals beam at the sky, then at each pillar in turn (cleared, blown up, rebuilt
 * with an invulnerable crystal beaming at the sky), then the dragon comes at 0, 128, 0 and the crystals explode.
 * Breaking one of the four stops it and opens the portal again.
 *
 * <p>
 * Not 26.3's: the portal they lie around may be any exit portal of the arena (1.7.10's dragons made one where they
 * died), it becomes the one portal. The pillars are by default those 1.7.10 put in the End (obsidian under a bedrock
 * top, rebuilt in their shape; what is cleared around their top stays above their foot, so the ground under them is
 * kept), or 26.3's ring of ten (ModConfig.respawnRingPillars). The fight runs while a player is within 192 of
 * 0, 128, 0; it does not make a dragon of its own when its dragon is lost (findOrCreateDragon), count crystals or show
 * a boss bar of its own (1.7.10's dragon heals from crystals and shows its bar itself).
 * <p>
 * The end gateways, as 26.3's: 20 places on a circle of 96 about 0, 0 at y 75, shuffled by the world's seed
 * (EnderDragonFight's gateways, saved as "gateways"); each dragon's death puts the next gateway there (spawnNewGateway:
 * END_GATEWAY_DELAYED, its exit found when an entity first enters it; block/BlockEndGateway).
 * <p>
 * The End of a world "Default (26.3)" is 26.3's (worldgen/platform/ChunkProvider26: the pillars of EndSpikeFeature
 * with their crystals, no dragon of 1.7.10's decorator): there the fight makes the first dragon as 26.3's
 * findOrCreateDragon does (once: none known yet), and its pillars are always the ring.
 */
public class DragonFight extends WorldSavedData {

    public static final String NAME = "futureold_ender_dragon_fight";
    public static final int THE_END = 1;
    /** LevelEvent.SOUND_DRAGON_GROWL... 26.3's 3001: the dragon's growl at the respawn. */
    public static final int GROWL = 3001;
    private static final int DRAGON_SPAWN_Y = 128;
    private static final int[] SKY = { 0, DRAGON_SPAWN_Y, 0 };
    /** The arena: 8 chunks about 0, 0. */
    private static final int ARENA_CHUNKS = 8;

    /** DragonRespawnStage, -1 none. */
    private static final int START = 0, PREPARING_TO_SUMMON_PILLARS = 1, SUMMONING_PILLARS = 2, SUMMONING_DRAGON = 3,
        NONE = -1;

    private boolean needsStateScanning = true;
    private boolean dragonKilled;
    private boolean previouslyKilled;
    private int respawnStage = NONE;
    private int respawnTime;
    private UUID dragonUUID;
    private int[] exitPortalLocation;
    private final List<UUID> respawnCrystalIds = new ArrayList<>();
    /** The pillars of the respawn under way (chosen at its start). */
    private final List<Pillar> pillars = new ArrayList<>();
    /** The gateways not yet made (indexes on the circle, the next one last). */
    private final List<Integer> gateways = new ArrayList<>();
    /** The gateways were filled since this was loaded (26.3's constructor fills them when there are none). */
    private boolean gatewaysChecked;

    private World world;
    private List<EntityEnderCrystal> respawnCrystals;

    public DragonFight(String name) {
        super(name);
    }

    /** The End's fight, or null in another world. */
    public static DragonFight get(World world) {
        if (world.isRemote || world.provider.dimensionId != THE_END) {
            return null;
        }
        DragonFight fight = (DragonFight) world.perWorldStorage.loadData(DragonFight.class, NAME);
        if (fight == null) {
            fight = new DragonFight(NAME);
            world.perWorldStorage.setData(NAME, fight);
        }
        fight.world = world;
        if (!fight.gatewaysChecked) {
            fight.gatewaysChecked = true;
            if (fight.gateways.isEmpty()) {
                // Util.shuffle with RandomSource.createThreadLocalInstance(seed): java.util.Random's sequence
                for (int i = 0; i < 20; i++) {
                    fight.gateways.add(i);
                }
                Collections.shuffle(fight.gateways, new Random(world.getSeed()));
                fight.markDirty();
            }
        }
        return fight;
    }

    // ------------------------------------------------------------------ ticking

    /** The fight's tick (EnderDragonFight.tick), at the end of the End's tick. */
    public static final class Ticker {

        @SubscribeEvent
        public void onWorldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !event.world.isRemote
                && event.world.provider.dimensionId == THE_END) {
                DragonFight fight = get(event.world);
                if (fight != null) {
                    fight.tick();
                }
            }
        }
    }

    private void tick() {
        if (!playerInArena()) {
            return;
        }
        if (this.needsStateScanning) {
            scanState();
            this.needsStateScanning = false;
            markDirty();
        }
        if (this.respawnStage != NONE) {
            List<EntityEnderCrystal> crystals = respawnCrystals();
            if (crystals.isEmpty()) {
                abortRespawnSequence();
                return;
            }
            tickStage(crystals, this.respawnTime++);
            markDirty();
        }
        if (!this.dragonKilled && this.dragonUUID == null) {
            // findOrCreateDragon: another dragon to use (none made, but in 26.3's End: its first)
            if (generated26(this.world)) {
                // the arena's middle loaded first: a dragon saved there is the one
                this.world.getChunkFromChunkCoords(0, 0);
            }
            EntityDragon dragon = anyDragon();
            if (dragon != null) {
                this.dragonUUID = dragon.getUniqueID();
                markDirty();
            } else if (generated26(this.world)) {
                createNewDragon();
            }
        }
    }

    /**
     * The End of a world "Default (26.3)": generated by 26.3's code (its spikes, no dragon from 1.7.10's decorator).
     */
    static boolean generated26(World world) {
        return com.futureold.worldgen.platform.WorldTypes26.is26(world);
    }

    /** validPlayer: a live player within 192 of 0, 128, 0. */
    private boolean playerInArena() {
        for (Object o : this.world.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (p.isEntityAlive() && p.getDistanceSq(0.0D, DRAGON_SPAWN_Y, 0.0D) <= 192.0D * 192.0D) {
                return true;
            }
        }
        return false;
    }

    private EntityDragon anyDragon() {
        for (Object o : this.world.loadedEntityList) {
            if (o instanceof EntityDragon && ((EntityDragon) o).isEntityAlive()) {
                return (EntityDragon) o;
            }
        }
        return null;
    }

    /** scanState: what an older End holds (a dragon killed already when an exit portal is open). */
    private void scanState() {
        boolean activePortalExists = hasActiveExitPortal();
        this.previouslyKilled = activePortalExists;
        if (!activePortalExists && findExitPortal() == null) {
            spawnExitPortal(false);
        }
        EntityDragon dragon = anyDragon();
        if (dragon == null) {
            this.dragonKilled = true;
        } else {
            this.dragonUUID = dragon.getUniqueID();
            this.dragonKilled = false;
        }
        if (!this.previouslyKilled && this.dragonKilled) {
            this.dragonKilled = false;
        }
    }

    // ------------------------------------------------------------------ the exit portal

    private boolean hasActiveExitPortal() {
        for (int cx = -ARENA_CHUNKS; cx <= ARENA_CHUNKS; cx++) {
            for (int cz = -ARENA_CHUNKS; cz <= ARENA_CHUNKS; cz++) {
                for (Object te : this.world.getChunkFromChunkCoords(cx, cz).chunkTileEntityMap.values()) {
                    if (te instanceof TileEntityEndPortal) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** All the exit portals of the arena (the ring's middle, at the portal's height), the saved one first. */
    private List<int[]> exitPortals() {
        List<int[]> found = new ArrayList<>();
        if (this.exitPortalLocation != null && isExitPortal(this.exitPortalLocation)) {
            found.add(this.exitPortalLocation);
        }
        for (int cx = -ARENA_CHUNKS; cx <= ARENA_CHUNKS; cx++) {
            for (int cz = -ARENA_CHUNKS; cz <= ARENA_CHUNKS; cz++) {
                Chunk chunk = this.world.getChunkFromChunkCoords(cx, cz);
                for (Object o : new ArrayList<Object>(chunk.chunkTileEntityMap.values())) {
                    if (!(o instanceof TileEntityEndPortal)) {
                        continue;
                    }
                    TileEntity te = (TileEntity) o;
                    int[] match = exitPortalAround(te.xCoord, te.yCoord, te.zCoord);
                    if (match != null && !contains(found, match)) {
                        found.add(match);
                    }
                }
            }
        }
        return found;
    }

    private static boolean contains(List<int[]> list, int[] p) {
        for (int[] q : list) {
            if (q[0] == p[0] && q[1] == p[1] && q[2] == p[2]) {
                return true;
            }
        }
        return false;
    }

    /** The exit portal a portal block at x, y, z is part of (its middle within 2 of it), or null. */
    private int[] exitPortalAround(int x, int y, int z) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int[] c = { x + dx, y, z + dz };
                if (isExitPortal(c)) {
                    return c;
                }
            }
        }
        return null;
    }

    /**
     * exitPortalPattern: bedrock for the pillar (the middle and 3 over it), the rim about it (3 from the middle) and
     * the floor under it (within 2), at c's height and under.
     */
    private boolean isExitPortal(int[] c) {
        for (int dy = 0; dy < 4; dy++) {
            if (this.world.getBlock(c[0], c[1] + dy, c[2]) != Blocks.bedrock) {
                return false;
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int d = dx * dx + dz * dz;
                boolean rim = d >= 8 && d <= 10;
                boolean floor = d <= 5;
                if (rim && this.world.getBlock(c[0] + dx, c[1], c[2] + dz) != Blocks.bedrock
                    || floor && this.world.getBlock(c[0] + dx, c[1] - 1, c[2] + dz) != Blocks.bedrock) {
                    return false;
                }
            }
        }
        return true;
    }

    /** findExitPortal: one of the arena's, else the pattern down the column at 0, 0; its place kept. */
    private int[] findExitPortal() {
        List<int[]> portals = exitPortals();
        if (!portals.isEmpty()) {
            if (this.exitPortalLocation == null) {
                this.exitPortalLocation = portals.get(0);
                markDirty();
            }
            return portals.get(0);
        }
        int maxY = this.world.getHeightValue(0, 0);
        for (int y = maxY; y >= Height.minY(this.world); y--) {
            int[] c = { 0, y, 0 };
            if (isExitPortal(c)) {
                if (this.exitPortalLocation == null) {
                    this.exitPortalLocation = c;
                    markDirty();
                }
                return c;
            }
        }
        return null;
    }

    /** spawnExitPortal: the podium at its place (first: under the top at 0, 0, through bedrock to 63). */
    private void spawnExitPortal(boolean activated) {
        if (this.exitPortalLocation == null) {
            int y = this.world.getHeightValue(0, 0) - 1;
            while (this.world.getBlock(0, y, 0) == Blocks.bedrock && y > 63) {
                y--;
            }
            this.exitPortalLocation = new int[] { 0, Math.max(Height.minY(this.world) + 1, y), 0 };
            markDirty();
        }
        placePodium(this.world, this.exitPortalLocation, activated);
    }

    /** EndPodiumFeature.place: the bedrock bowl and pillar, its torches, and the portal (or air) in it. */
    static void placePodium(World world, int[] o, boolean active) {
        boolean wasAllowed = BlockEndPortal.field_149948_a;
        BlockEndPortal.field_149948_a = true;
        try {
            for (int x = o[0] - 4; x <= o[0] + 4; x++) {
                for (int y = o[1] - 1; y <= o[1] + 32; y++) {
                    for (int z = o[2] - 4; z <= o[2] + 4; z++) {
                        int dx = x - o[0], dy = y - o[1], dz = z - o[2];
                        int d = dx * dx + dy * dy + dz * dz;
                        boolean insideRim = d < 6.25D;
                        if (!insideRim && d >= 12.25D) {
                            continue;
                        }
                        if (y < o[1]) {
                            if (insideRim) {
                                world.setBlock(x, y, z, Blocks.bedrock, 0, 2);
                            } else {
                                set(world, x, y, z, Blocks.end_stone, active);
                            }
                        } else if (y > o[1]) {
                            set(world, x, y, z, Blocks.air, active);
                        } else if (!insideRim) {
                            world.setBlock(x, y, z, Blocks.bedrock, 0, 2);
                        } else {
                            set(world, x, y, z, active ? Blocks.end_portal : Blocks.air, active);
                        }
                    }
                }
            }
            for (int dy = 0; dy < 4; dy++) {
                world.setBlock(o[0], o[1] + dy, o[2], Blocks.bedrock, 0, 2);
            }
            // wall torches on the pillar's sides, 2 up (1.7.10's torch metas: east 1, west 2, south 3, north 4)
            int y = o[1] + 2;
            world.setBlock(o[0] + 1, y, o[2], Blocks.torch, 1, 2);
            world.setBlock(o[0] - 1, y, o[2], Blocks.torch, 2, 2);
            world.setBlock(o[0], y, o[2] + 1, Blocks.torch, 3, 2);
            world.setBlock(o[0], y, o[2] - 1, Blocks.torch, 4, 2);
        } finally {
            BlockEndPortal.field_149948_a = wasAllowed;
        }
    }

    /**
     * setBlock, or for the open podium dropPreviousAndSetBlock (what was there drops). An unbreakable block (the
     * pillar's bedrock) breaks without a drop: 26.4's have no loot table, while 1.7.10's drops itself.
     */
    private static void set(World world, int x, int y, int z, Block block, boolean dropPrevious) {
        if (dropPrevious) {
            Block old = world.getBlock(x, y, z);
            if (old != block) {
                world.func_147480_a(x, y, z, old.getBlockHardness(world, x, y, z) >= 0.0F);
                world.setBlock(x, y, z, block, 0, 2);
            }
        } else {
            world.setBlock(x, y, z, block, 0, 2);
        }
    }

    // ------------------------------------------------------------------ the dragon

    /**
     * EnderDragon.tickDeath for 1.7.10's dragon (its onDeathUpdate): it rises 0.1 a tick, explodes from tick 180 to
     * 200, drops 8% of its experience every 5 ticks after 150 and 20% at 200 (12000 the fight's first, else 500),
     * and at 200 is gone, the fight told. It no longer spins nor makes a portal where it is.
     */
    public static void tickDeath(EntityDragon dragon) {
        World world = dragon.worldObj;
        DragonFight fight = get(world);
        dragon.deathTicks++;
        Random random = dragon.getRNG();
        if (dragon.deathTicks >= 180 && dragon.deathTicks <= 200) {
            float xo = (random.nextFloat() - 0.5F) * 8.0F;
            float yo = (random.nextFloat() - 0.5F) * 4.0F;
            float zo = (random.nextFloat() - 0.5F) * 8.0F;
            world.spawnParticle(
                "hugeexplosion",
                dragon.posX + xo,
                dragon.posY + 2.0D + yo,
                dragon.posZ + zo,
                0.0D,
                0.0D,
                0.0D);
        }
        int xpCount = fight != null && !fight.previouslyKilled ? 12000 : 500;
        boolean drops = world.getGameRules()
            .getGameRuleBooleanValue("doMobLoot");
        if (!world.isRemote) {
            if (dragon.deathTicks > 150 && dragon.deathTicks % 5 == 0 && drops) {
                award(dragon, (int) Math.floor(xpCount * 0.08F));
            }
            if (dragon.deathTicks == 1) {
                world.playBroadcastSound(1018, (int) dragon.posX, (int) dragon.posY, (int) dragon.posZ, 0);
            }
        }
        dragon.moveEntity(0.0D, 0.1F, 0.0D);
        if (dragon.deathTicks >= 200 && !world.isRemote) {
            if (drops) {
                award(dragon, (int) Math.floor(xpCount * 0.2F));
            }
            if (fight != null) {
                fight.setDragonKilled(dragon);
            }
            dragon.setDead();
            Vibrations.emit(world, dragon.posX, dragon.posY, dragon.posZ, 15, dragon);
        }
    }

    private static void award(Entity at, int amount) {
        while (amount > 0) {
            int split = EntityXPOrb.getXPSplit(amount);
            amount -= split;
            at.worldObj.spawnEntityInWorld(new EntityXPOrb(at.worldObj, at.posX, at.posY, at.posZ, split));
        }
    }

    /** setDragonKilled: for the fight's dragon (an older End's first, when none is known), the portal opens. */
    private void setDragonKilled(EntityDragon dragon) {
        boolean ours = this.dragonUUID == null ? !this.dragonKilled
            : this.dragonUUID.equals(dragon.getUniqueID());
        if (!ours) {
            return;
        }
        spawnExitPortal(true);
        spawnNewGateway();
        if (!this.previouslyKilled) {
            // on the podium's top (26.3's is at 0, 0, as its portal is)
            int[] o = this.exitPortalLocation;
            this.world.setBlock(o[0], this.world.getHeightValue(o[0], o[2]), o[2], Blocks.dragon_egg);
        }
        this.previouslyKilled = true;
        this.dragonKilled = true;
        this.dragonUUID = null;
        markDirty();
    }

    /** spawnNewGateway: the next place on the circle, its sound and explosion, a gateway with no exit yet. */
    private void spawnNewGateway() {
        if (this.gateways.isEmpty()) {
            return;
        }
        int gateway = this.gateways.remove(this.gateways.size() - 1);
        int x = (int) Math.floor(96.0D * Math.cos(2.0D * (-Math.PI + Math.PI / 20.0D * gateway)));
        int z = (int) Math.floor(96.0D * Math.sin(2.0D * (-Math.PI + Math.PI / 20.0D * gateway)));
        this.world.playAuxSFX(com.futureold.block.BlockEndGateway.SPAWN_EVENT, x, 75, z, 0);
        com.futureold.block.BlockEndGateway.placeGateway(this.world, x, 75, z, null, false);
        markDirty();
    }

    private EntityDragon createNewDragon() {
        EntityDragon dragon = new EntityDragon(this.world);
        dragon.setLocationAndAngles(0.0D, DRAGON_SPAWN_Y, 0.0D, this.world.rand.nextFloat() * 360.0F, 0.0F);
        this.world.spawnEntityInWorld(dragon);
        this.dragonUUID = dragon.getUniqueID();
        markDirty();
        return dragon;
    }

    // ------------------------------------------------------------------ the respawn

    /**
     * tryRespawn (an end crystal put in the End): with the dragon dead and no respawn under way, an exit portal with a
     * crystal on each side of its rim (3 from its middle, over the rim) starts it.
     */
    public static void tryRespawn(World world) {
        DragonFight fight = get(world);
        if (fight == null || !fight.dragonKilled || fight.respawnStage != NONE) {
            return;
        }
        List<int[]> portals = fight.exitPortals();
        if (portals.isEmpty()) {
            int[] found = fight.findExitPortal();
            if (found == null) {
                fight.spawnExitPortal(true);
            }
            portals = Collections.singletonList(fight.exitPortalLocation);
        }
        for (int[] location : portals) {
            List<EntityEnderCrystal> crystals = fight.crystalsAround(location);
            if (crystals != null) {
                fight.exitPortalLocation = location;
                fight.respawnDragon(crystals);
                return;
            }
        }
    }

    /** The crystals on the four sides of a portal's rim, or null if a side has none. */
    private List<EntityEnderCrystal> crystalsAround(int[] location) {
        List<EntityEnderCrystal> crystals = new ArrayList<>();
        int y = location[1] + 1;
        int[][] sides = { { 0, -3 }, { 0, 3 }, { -3, 0 }, { 3, 0 } };
        for (int[] s : sides) {
            int x = location[0] + s[0], z = location[2] + s[1];
            List<?> found = this.world.getEntitiesWithinAABB(
                EntityEnderCrystal.class,
                net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1));
            if (found.isEmpty()) {
                return null;
            }
            for (Object o : found) {
                crystals.add((EntityEnderCrystal) o);
            }
        }
        return crystals;
    }

    /** respawnDragon: every exit portal of the arena becomes end stone; one shut podium is put where they lie. */
    private void respawnDragon(List<EntityEnderCrystal> crystals) {
        for (int[] portal : exitPortals()) {
            for (int x = portal[0] - 3; x <= portal[0] + 3; x++) {
                for (int y = portal[1] - 1; y <= portal[1] + 3; y++) {
                    for (int z = portal[2] - 3; z <= portal[2] + 3; z++) {
                        Block b = this.world.getBlock(x, y, z);
                        if (b == Blocks.bedrock || b == Blocks.end_portal) {
                            this.world.setBlock(x, y, z, Blocks.end_stone);
                        }
                    }
                }
            }
        }
        this.respawnStage = START;
        this.respawnTime = 0;
        spawnExitPortal(false);
        this.respawnCrystals = new ArrayList<>(crystals);
        this.respawnCrystalIds.clear();
        for (EntityEnderCrystal c : crystals) {
            this.respawnCrystalIds.add(c.getUniqueID());
        }
        this.pillars.clear();
        this.pillars.addAll(
            ModConfig.respawnRingPillars || generated26(this.world) ? ringPillars(this.world)
                : oldPillars(this.world, this.exitPortalLocation));
        markDirty();
    }

    private List<EntityEnderCrystal> respawnCrystals() {
        if (this.respawnCrystals == null) {
            this.respawnCrystals = new ArrayList<>();
            for (Object o : this.world.loadedEntityList) {
                if (o instanceof EntityEnderCrystal
                    && this.respawnCrystalIds.contains(((EntityEnderCrystal) o).getUniqueID())) {
                    this.respawnCrystals.add((EntityEnderCrystal) o);
                }
            }
        }
        this.respawnCrystals.removeIf(c -> c.isDead);
        return this.respawnCrystals;
    }

    private void setRespawnStage(int stage) {
        this.respawnTime = 0;
        this.respawnStage = stage;
        markDirty();
    }

    /** DragonRespawnStage.tick. */
    private void tickStage(List<EntityEnderCrystal> crystals, int time) {
        switch (this.respawnStage) {
            case START:
                beam(crystals, SKY);
                setRespawnStage(PREPARING_TO_SUMMON_PILLARS);
                break;
            case PREPARING_TO_SUMMON_PILLARS:
                if (time < 100) {
                    if (time == 0 || time == 50 || time == 51 || time == 52 || time >= 95) {
                        growl();
                    }
                } else {
                    setRespawnStage(SUMMONING_PILLARS);
                }
                break;
            case SUMMONING_PILLARS: {
                boolean startOfBeam = time % 40 == 0;
                boolean endOfBeam = time % 40 == 39;
                if (startOfBeam || endOfBeam) {
                    int index = time / 40;
                    if (index < this.pillars.size()) {
                        Pillar pillar = this.pillars.get(index);
                        if (startOfBeam) {
                            beam(crystals, new int[] { pillar.x, pillar.height + 1, pillar.z });
                        } else {
                            pillar.rebuild(this.world);
                        }
                    } else if (startOfBeam) {
                        setRespawnStage(SUMMONING_DRAGON);
                    }
                }
                break;
            }
            case SUMMONING_DRAGON:
                if (time >= 100) {
                    // setRespawnStage(END)
                    this.respawnStage = NONE;
                    this.respawnTime = 0;
                    this.dragonKilled = false;
                    EntityDragon summoned = createNewDragon();
                    // the boss bar's players: those in the End
                    for (Object o : new ArrayList<>(this.world.playerEntities)) {
                        com.futureold.advancement.Triggers
                            .summoned((net.minecraft.entity.player.EntityPlayer) o, summoned);
                    }
                    resetSpikeCrystals();
                    for (EntityEnderCrystal crystal : new ArrayList<>(crystals)) {
                        EndCrystal.of(crystal)
                            .futureold$setBeamTarget(null);
                        this.world.createExplosion(
                            crystal,
                            crystal.posX,
                            crystal.posY,
                            crystal.posZ,
                            6.0F,
                            false);
                        crystal.setDead();
                    }
                    this.respawnCrystalIds.clear();
                    this.respawnCrystals = null;
                    this.pillars.clear();
                    markDirty();
                } else if (time >= 80) {
                    growl();
                } else if (time == 0) {
                    beam(crystals, SKY);
                } else if (time < 5) {
                    growl();
                }
                break;
            default:
        }
    }

    private static void beam(List<EntityEnderCrystal> crystals, int[] target) {
        for (EntityEnderCrystal c : crystals) {
            EndCrystal.of(c)
                .futureold$setBeamTarget(target);
        }
    }

    private void growl() {
        this.world.playAuxSFX(GROWL, 0, DRAGON_SPAWN_Y, 0, 0);
    }

    /** onCrystalDestroyed: one of the respawn's four stops it. */
    public static void onCrystalDestroyed(EntityEnderCrystal crystal) {
        for (Object o : crystal.worldObj.loadedEntityList) {
            if (o instanceof EntityDragon && !((EntityDragon) o).isDead) {
                DragonAi.of((EntityDragon) o).onCrystalDestroyed(crystal);
            }
        }
        DragonFight fight = get(crystal.worldObj);
        if (fight != null && fight.respawnStage != NONE && fight.respawnCrystalIds.contains(crystal.getUniqueID())) {
            fight.abortRespawnSequence();
        }
    }

    private void abortRespawnSequence() {
        this.respawnStage = NONE;
        this.respawnTime = 0;
        resetSpikeCrystals();
        spawnExitPortal(true);
        this.respawnCrystalIds.clear();
        this.respawnCrystals = null;
        this.pillars.clear();
        markDirty();
    }

    /** resetSpikeCrystals: the crystals on the pillars may be broken again and beam at nothing. */
    private void resetSpikeCrystals() {
        for (Pillar pillar : this.pillars) {
            for (Object o : this.world.getEntitiesWithinAABB(
                EntityEnderCrystal.class,
                net.minecraft.util.AxisAlignedBB.getBoundingBox(
                    pillar.x - pillar.radius,
                    Height.minY(this.world),
                    pillar.z - pillar.radius,
                    pillar.x + pillar.radius,
                    Height.maxY(this.world) + 1,
                    pillar.z + pillar.radius))) {
                EndCrystal.of((EntityEnderCrystal) o)
                    .futureold$setPermanentlyInvulnerable(false);
                EndCrystal.of((EntityEnderCrystal) o)
                    .futureold$setBeamTarget(null);
            }
        }
    }

    // ------------------------------------------------------------------ the pillars

    /**
     * A pillar the respawn rebuilds: its middle, radius and height (its bedrock top, the crystal over it); 26.3's
     * (EndSpike: from the bottom of the world, maybe caged) or one of 1.7.10's (WorldGenSpikes: from its foot).
     */
    static final class Pillar {

        final int x, z, radius, height, foot;
        final boolean guarded, ring;

        Pillar(int x, int z, int radius, int height, int foot, boolean guarded, boolean ring) {
            this.x = x;
            this.z = z;
            this.radius = radius;
            this.height = height;
            this.foot = foot;
            this.guarded = guarded;
            this.ring = ring;
        }

        /**
         * The end of its beam (DragonRespawnStage.SUMMONING_PILLARS): what is within 10 of its top goes (for 1.7.10's,
         * only over its foot), an explosion of 5 there, then the pillar again with a crystal that cannot be broken,
         * beaming at the sky.
         */
        void rebuild(World world) {
            int fromY = this.ring ? this.height - 10 : Math.max(this.foot, this.height - 10);
            for (int bx = this.x - 10; bx <= this.x + 10; bx++) {
                for (int by = fromY; by <= this.height + 10; by++) {
                    for (int bz = this.z - 10; bz <= this.z + 10; bz++) {
                        if (!world.isAirBlock(bx, by, bz)) {
                            world.setBlockToAir(bx, by, bz);
                        }
                    }
                }
            }
            world.createExplosion(null, this.x + 0.5F, this.height, this.z + 0.5F, 5.0F, true);
            if (this.ring) {
                placeSpike(world);
            } else {
                placeOld(world);
            }
            EntityEnderCrystal crystal = EndCrystal.at(world, this.x, this.height, this.z, world.rand.nextFloat() * 360.0F);
            EndCrystal.of(crystal)
                .futureold$setBeamTarget(SKY);
            EndCrystal.of(crystal)
                .futureold$setPermanentlyInvulnerable(true);
            world.spawnEntityInWorld(crystal);
            world.setBlock(this.x, this.height, this.z, Blocks.bedrock, 0, 3);
            world.setBlock(this.x, this.height + 1, this.z, Blocks.fire, 0, 3);
        }

        /** EndSpikeFeature.placeSpike: obsidian from the bottom of the world, air over 65 about it, maybe a cage. */
        private void placeSpike(World world) {
            int r = this.radius;
            for (int bx = this.x - r; bx <= this.x + r; bx++) {
                for (int bz = this.z - r; bz <= this.z + r; bz++) {
                    int d = (bx - this.x) * (bx - this.x) + (bz - this.z) * (bz - this.z);
                    for (int by = Height.minY(world); by <= this.height + 10; by++) {
                        if (d <= r * r + 1 && by < this.height) {
                            world.setBlock(bx, by, bz, Blocks.obsidian, 0, 2);
                        } else if (by > 65) {
                            world.setBlock(bx, by, bz, Blocks.air, 0, 2);
                        }
                    }
                }
            }
            if (this.guarded) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        for (int dy = 0; dy <= 3; dy++) {
                            if (Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy == 3) {
                                world.setBlock(this.x + dx, this.height + dy, this.z + dz, Blocks.iron_bars, 0, 2);
                            }
                        }
                    }
                }
            }
        }

        /** WorldGenSpikes' pillar: obsidian from its foot to under its top. */
        private void placeOld(World world) {
            int r = this.radius;
            for (int by = this.foot; by < this.height; by++) {
                for (int bx = this.x - r; bx <= this.x + r; bx++) {
                    for (int bz = this.z - r; bz <= this.z + r; bz++) {
                        int dx = bx - this.x, dz = bz - this.z;
                        if (dx * dx + dz * dz <= r * r + 1) {
                            world.setBlock(bx, by, bz, Blocks.obsidian, 0, 2);
                        }
                    }
                }
            }
        }

        NBTTagCompound save() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("centerX", this.x);
            tag.setInteger("centerZ", this.z);
            tag.setInteger("radius", this.radius);
            tag.setInteger("height", this.height);
            tag.setInteger("foot", this.foot);
            tag.setBoolean("guarded", this.guarded);
            tag.setBoolean("ring", this.ring);
            return tag;
        }

        static Pillar load(NBTTagCompound tag) {
            return new Pillar(
                tag.getInteger("centerX"),
                tag.getInteger("centerZ"),
                tag.getInteger("radius"),
                tag.getInteger("height"),
                tag.getInteger("foot"),
                tag.getBoolean("guarded"),
                tag.getBoolean("ring"));
        }
    }

    /**
     * EndSpikeFeature.getSpikesForLevel: ten pillars 42 from 0, 0, their sizes shuffled by the world's seed (26.3's
     * random there is java.util.Random's).
     */
    static List<Pillar> ringPillars(World world) {
        long key = new Random(world.getSeed()).nextLong() & 65535L;
        int[] sizes = new int[10];
        for (int i = 0; i < 10; i++) {
            sizes[i] = i;
        }
        Random random = new Random(key);
        for (int i = sizes.length; i > 1; i--) {
            int swapTo = random.nextInt(i);
            int t = sizes[i - 1];
            sizes[i - 1] = sizes[swapTo];
            sizes[swapTo] = t;
        }
        List<Pillar> result = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            int x = (int) Math.floor(42.0D * Math.cos(2.0D * (-Math.PI + (Math.PI / 10) * i)));
            int z = (int) Math.floor(42.0D * Math.sin(2.0D * (-Math.PI + (Math.PI / 10) * i)));
            int size = sizes[i];
            result.add(new Pillar(x, z, 2 + size / 3, 76 + size * 3, 0, size == 1 || size == 2, true));
        }
        return result;
    }

    /**
     * The pillars 1.7.10 put in the arena (WorldGenSpikes): a bedrock top over obsidian; their radius as far as the
     * obsidian goes under the top, their foot as far down; in turn about 0, 0. Those within 16 of the portal are left
     * (what their rebuilding clears and blows up would take the podium and the four crystals).
     */
    static List<Pillar> oldPillars(World world, int[] portal) {
        List<Pillar> result = new ArrayList<>();
        int min = -ARENA_CHUNKS * 16, max = ARENA_CHUNKS * 16 + 15;
        int bottom = Height.minY(world);
        for (int x = min; x <= max; x++) {
            for (int z = min; z <= max; z++) {
                int top = world.getHeightValue(x, z) - 1;
                if (top <= bottom || world.getBlock(x, top, z) != Blocks.bedrock
                    || world.getBlock(x, top - 1, z) != Blocks.obsidian) {
                    continue;
                }
                if (Math.abs(x - portal[0]) <= 16 && Math.abs(z - portal[2]) <= 16) {
                    continue;
                }
                int radius = 0;
                while (radius < 8 && world.getBlock(x + radius + 1, top - 1, z) == Blocks.obsidian) {
                    radius++;
                }
                int foot = top - 1;
                while (foot - 1 > bottom && world.getBlock(x, foot - 1, z) == Blocks.obsidian) {
                    foot--;
                }
                result.add(new Pillar(x, z, radius, top, foot, false, false));
            }
        }
        result.sort((a, b) -> Double.compare(Math.atan2(a.z, a.x), Math.atan2(b.z, b.x)));
        return result;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        this.needsStateScanning = !tag.hasKey("needs_state_scanning") || tag.getBoolean("needs_state_scanning");
        this.dragonKilled = tag.getBoolean("dragon_killed");
        this.previouslyKilled = tag.getBoolean("previously_killed");
        this.respawnStage = tag.hasKey("respawn_stage") ? tag.getInteger("respawn_stage") : NONE;
        this.respawnTime = tag.getInteger("respawn_time");
        this.dragonUUID = tag.hasKey("dragon_uuid_most")
            ? new UUID(tag.getLong("dragon_uuid_most"), tag.getLong("dragon_uuid_least"))
            : null;
        int[] portal = tag.getIntArray("exit_portal_location");
        this.exitPortalLocation = portal.length == 3 ? portal : null;
        this.respawnCrystalIds.clear();
        NBTTagList ids = tag.getTagList("respawn_crystals", 10);
        for (int i = 0; i < ids.tagCount(); i++) {
            NBTTagCompound id = ids.getCompoundTagAt(i);
            this.respawnCrystalIds.add(new UUID(id.getLong("most"), id.getLong("least")));
        }
        this.pillars.clear();
        NBTTagList pillarTags = tag.getTagList("pillars", 10);
        for (int i = 0; i < pillarTags.tagCount(); i++) {
            this.pillars.add(Pillar.load(pillarTags.getCompoundTagAt(i)));
        }
        this.respawnCrystals = null;
        this.gateways.clear();
        for (int g : tag.getIntArray("gateways")) {
            this.gateways.add(g);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setBoolean("needs_state_scanning", this.needsStateScanning);
        tag.setBoolean("dragon_killed", this.dragonKilled);
        tag.setBoolean("previously_killed", this.previouslyKilled);
        if (this.respawnStage != NONE) {
            tag.setInteger("respawn_stage", this.respawnStage);
        }
        tag.setInteger("respawn_time", this.respawnTime);
        if (this.dragonUUID != null) {
            tag.setLong("dragon_uuid_most", this.dragonUUID.getMostSignificantBits());
            tag.setLong("dragon_uuid_least", this.dragonUUID.getLeastSignificantBits());
        }
        if (this.exitPortalLocation != null) {
            tag.setIntArray("exit_portal_location", this.exitPortalLocation);
        }
        NBTTagList ids = new NBTTagList();
        for (UUID id : this.respawnCrystalIds) {
            NBTTagCompound t = new NBTTagCompound();
            t.setLong("most", id.getMostSignificantBits());
            t.setLong("least", id.getLeastSignificantBits());
            ids.appendTag(t);
        }
        tag.setTag("respawn_crystals", ids);
        NBTTagList pillarTags = new NBTTagList();
        for (Pillar p : this.pillars) {
            pillarTags.appendTag(p.save());
        }
        tag.setTag("pillars", pillarTags);
        int[] gateways = new int[this.gateways.size()];
        for (int i = 0; i < gateways.length; i++) {
            gateways[i] = this.gateways.get(i);
        }
        tag.setIntArray("gateways", gateways);
    }
}
