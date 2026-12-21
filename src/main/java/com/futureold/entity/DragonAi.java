package com.futureold.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.mixins.early.AccessorEntityLivingBase;

/** 26.3 ender dragon AI on 1.7.10's dragon: phases, flight, parts and damage. */
public final class DragonAi {

    /** A dragon's mixin. */
    public interface Holder {

        DragonAi futureold$ai();

        /** EnderDragon.reallyHurt: LivingEntity's hurt (1.7.10's func_82195_e). */
        boolean futureold$reallyHurt(DamageSource source, float damage);
    }

    /** DATA_PHASE. */
    public static final int DATA_PHASE = 16;

    /** #cannot_hurt_perching_ender_dragon by 1.7.10's damage types and the mod's (wind_charge: by its entity). */
    private static final Set<String> CANNOT_HURT_PERCHING = new HashSet<>(Arrays.asList("arrow", "thrown", "trident"));

    public static final int HOLDING_PATTERN = 0, STRAFE_PLAYER = 1, LANDING_APPROACH = 2, LANDING = 3, TAKEOFF = 4,
        SITTING_FLAMING = 5, SITTING_SCANNING = 6, SITTING_ATTACKING = 7, CHARGING_PLAYER = 8, DYING = 9, HOVERING = 10;

    private final EntityDragon dragon;
    private final Phase[] phases = { new HoldingPattern(), new StrafePlayer(), new LandingApproach(), new Landing(),
        new Takeoff(), new SittingFlaming(), new SittingScanning(), new SittingAttacking(), new ChargePlayer(),
        new Death(), new Hover() };
    private Phase current;
    private float sittingDamageReceived;
    /** yRotA. */
    private float yRotA;
    private final Node[] nodes = new Node[24];
    private final int[] nodeAdjacency = new int[24];

    public DragonAi(EntityDragon dragon) {
        this.dragon = dragon;
    }

    public static DragonAi of(EntityDragon dragon) {
        return ((Holder) dragon).futureold$ai();
    }

    // ------------------------------------------------------------------ phases

    public Phase phase() {
        if (this.current == null) {
            setPhase(HOLDING_PATTERN);
        }
        return this.current;
    }

    public boolean isSitting() {
        return phase().isSitting();
    }

    /** EnderDragonPhaseManager.setPhase. */
    public void setPhase(int id) {
        if (this.current != null && this.current.id() == id) {
            return;
        }
        if (this.current != null) {
            this.current.end();
        }
        this.current = this.phases[id];
        if (!this.dragon.worldObj.isRemote) {
            this.dragon.getDataWatcher()
                .updateObject(DATA_PHASE, id);
        }
        this.current.begin();
    }

    /** onSyncedDataUpdated: the client follows the server's phase. */
    private void syncPhase() {
        int id = this.dragon.getDataWatcher()
            .getWatchableObjectInt(DATA_PHASE);
        if (id >= 0 && id < this.phases.length && (this.current == null || this.current.id() != id)) {
            setPhase(id);
        }
    }

    // ------------------------------------------------------------------ the tick

    /** EnderDragon.aiStep after the client's interpolation (the mixin's). */
    public void aiStep() {
        EntityDragon d = this.dragon;
        World world = d.worldObj;
        Random random = d.getRNG();
        if (world.isRemote) {
            syncPhase();
            float flap = MathHelper.cos(d.animTime * (float) Math.PI * 2.0F);
            float oldFlap = MathHelper.cos(d.prevAnimTime * (float) Math.PI * 2.0F);
            if (oldFlap <= -0.3F && flap >= -0.3F) {
                world.playSound(
                    d.posX,
                    d.posY,
                    d.posZ,
                    "mob.enderdragon.wings",
                    5.0F,
                    0.8F + random.nextFloat() * 0.3F,
                    false);
            }
        }
        d.prevAnimTime = d.animTime;
        if (d.getHealth() <= 0.0F) {
            float xo = (random.nextFloat() - 0.5F) * 8.0F;
            float yo = (random.nextFloat() - 0.5F) * 4.0F;
            float zo = (random.nextFloat() - 0.5F) * 8.0F;
            world.spawnParticle("largeexplode", d.posX + xo, d.posY + 2.0D + yo, d.posZ + zo, 0.0D, 0.0D, 0.0D);
            return;
        }
        checkCrystals();
        float flapSpeed = 0.2F / (MathHelper.sqrt_double(d.motionX * d.motionX + d.motionZ * d.motionZ) * 10.0F + 1.0F);
        flapSpeed *= (float) Math.pow(2.0D, d.motionY);
        if (isSitting()) {
            d.animTime += 0.1F;
        } else if (d.slowed) {
            d.animTime += flapSpeed * 0.5F;
        } else {
            d.animTime += flapSpeed;
        }
        d.rotationYaw = MathHelper.wrapAngleTo180_float(d.rotationYaw);
        record();
        if (!world.isRemote) {
            Phase phase = phase();
            phase.doServerTick();
            if (this.current != phase) {
                phase = this.current;
                phase.doServerTick();
            }
            Vec3 target = phase.flyTarget();
            if (target != null) {
                fly(phase, target);
            }
        } else {
            phase().doClientTick();
        }
        d.renderYawOffset = d.rotationYaw;
        tickParts();
    }

    /** DragonFlightHistory.record: 1.7.10's ring buffer of yaw and y. */
    private void record() {
        EntityDragon d = this.dragon;
        if (d.ringBufferIndex < 0) {
            for (double[] sample : d.ringBuffer) {
                sample[0] = d.rotationYaw;
                sample[1] = d.posY;
            }
        }
        if (++d.ringBufferIndex == d.ringBuffer.length) {
            d.ringBufferIndex = 0;
        }
        d.ringBuffer[d.ringBufferIndex][0] = d.rotationYaw;
        d.ringBuffer[d.ringBufferIndex][1] = d.posY;
    }

    /** flightHistory.get(i): yaw [0] and y [1] i ticks back. */
    private double[] history(int i) {
        return this.dragon.getMovementOffsets(i, 1.0F);
    }

    private void fly(Phase phase, Vec3 target) {
        EntityDragon d = this.dragon;
        double xdd = target.xCoord - d.posX;
        double ydd = target.yCoord - d.posY;
        double zdd = target.zCoord - d.posZ;
        double distToTarget = xdd * xdd + ydd * ydd + zdd * zdd;
        float max = phase.flySpeed();
        double horizontalDist = Math.sqrt(xdd * xdd + zdd * zdd);
        if (horizontalDist > 0.0D) {
            ydd = MathHelper.clamp_double(ydd / horizontalDist, -max, max);
        }
        d.motionY += ydd * 0.1D;
        d.rotationYaw = MathHelper.wrapAngleTo180_float(d.rotationYaw);
        Vec3 aim = Vec3.createVectorHelper(xdd, target.yCoord - d.posY, zdd)
            .normalize();
        float yawRad = d.rotationYaw * (float) Math.PI / 180.0F;
        Vec3 dir = Vec3.createVectorHelper(MathHelper.sin(yawRad), d.motionY, -MathHelper.cos(yawRad))
            .normalize();
        float dot = Math.max(((float) dir.dotProduct(aim) + 0.5F) / 1.5F, 0.0F);
        if (Math.abs(xdd) > 1.0E-5F || Math.abs(zdd) > 1.0E-5F) {
            float yRotD = MathHelper.clamp_float(
                MathHelper.wrapAngleTo180_float(
                    180.0F - (float) Math.atan2(xdd, zdd) * (180.0F / (float) Math.PI) - d.rotationYaw),
                -50.0F,
                50.0F);
            yRotA *= 0.8F;
            yRotA += yRotD * phase.turnSpeed();
            d.rotationYaw += yRotA * 0.1F;
        }
        float span = (float) (2.0D / (distToTarget + 1.0D));
        d.moveFlying(0.0F, -1.0F, 0.06F * (dot * span + (1.0F - span)));
        if (d.slowed) {
            d.moveEntity(d.motionX * 0.8D, d.motionY * 0.8D, d.motionZ * 0.8D);
        } else {
            d.moveEntity(d.motionX, d.motionY, d.motionZ);
        }
        Vec3 actual = Vec3.createVectorHelper(d.motionX, d.motionY, d.motionZ)
            .normalize();
        double slide = 0.8D + 0.15D * (actual.dotProduct(dir) + 1.0D) / 2.0D;
        d.motionX *= slide;
        d.motionY *= 0.91F;
        d.motionZ *= slide;
    }

    private void tickParts() {
        EntityDragon d = this.dragon;
        World world = d.worldObj;
        for (EntityDragonPart part : d.dragonPartArray) {
            part.onUpdate();
        }
        float tilt = (float) (history(5)[1] - history(10)[1]) * 10.0F * (float) Math.PI / 180.0F;
        float ccTilt = MathHelper.cos(tilt);
        float ssTilt = MathHelper.sin(tilt);
        float rot1 = d.rotationYaw * (float) Math.PI / 180.0F;
        float ss1 = MathHelper.sin(rot1);
        float cc1 = MathHelper.cos(rot1);
        place(d.dragonPartBody, ss1 * 0.5F, 0.0D, -cc1 * 0.5F);
        place(d.dragonPartWing1, cc1 * 4.5F, 2.0D, ss1 * 4.5F);
        place(d.dragonPartWing2, cc1 * -4.5F, 2.0D, ss1 * -4.5F);
        if (!world.isRemote && d.hurtTime == 0) {
            knockBack(near(d.dragonPartWing1.boundingBox.expand(4.0D, 2.0D, 4.0D)
                .offset(0.0D, -2.0D, 0.0D)));
            knockBack(near(d.dragonPartWing2.boundingBox.expand(4.0D, 2.0D, 4.0D)
                .offset(0.0D, -2.0D, 0.0D)));
            bite(near(d.dragonPartHead.boundingBox.expand(1.0D, 1.0D, 1.0D)));
        }
        float ss2 = MathHelper.sin(d.rotationYaw * (float) Math.PI / 180.0F - yRotA * 0.01F);
        float cc2 = MathHelper.cos(d.rotationYaw * (float) Math.PI / 180.0F - yRotA * 0.01F);
        float yOffset = isSitting() ? -1.0F : (float) (history(5)[1] - history(0)[1]);
        place(d.dragonPartHead, ss2 * 5.5F * ccTilt, yOffset + ssTilt * 5.5F, -cc2 * 5.5F * ccTilt);
        double[] p1 = history(5);
        EntityDragonPart[] tails = { d.dragonPartTail1, d.dragonPartTail2, d.dragonPartTail3 };
        for (int i = 0; i < 3; i++) {
            double[] p0 = history(12 + i * 2);
            float rot = d.rotationYaw * (float) Math.PI / 180.0F
                + MathHelper.wrapAngleTo180_float((float) (p0[0] - p1[0])) * (float) Math.PI / 180.0F;
            float ss = MathHelper.sin(rot);
            float cc = MathHelper.cos(rot);
            float dd = (i + 1) * 2.0F;
            place(
                tails[i],
                -(ss1 * 1.5F + ss * dd) * ccTilt,
                p0[1] - p1[1] - (dd + 1.5F) * ssTilt + 1.5D,
                (cc1 * 1.5F + cc * dd) * ccTilt);
        }
        if (!world.isRemote) {
            d.slowed = checkWalls(d.dragonPartHead.boundingBox) | checkWalls(d.dragonPartBody.boundingBox);
        }
    }

    private void place(EntityDragonPart part, double x, double y, double z) {
        part.setLocationAndAngles(this.dragon.posX + x, this.dragon.posY + y, this.dragon.posZ + z, 0.0F, 0.0F);
    }

    /** level.getEntities(dragon, box, NO_CREATIVE_OR_SPECTATOR). */
    private List<Entity> near(AxisAlignedBB box) {
        List<Entity> found = new ArrayList<>();
        for (Object o : this.dragon.worldObj.getEntitiesWithinAABBExcludingEntity(this.dragon, box)) {
            Entity e = (Entity) o;
            if (!(e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isCreativeMode)) {
                found.add(e);
            }
        }
        return found;
    }

    private void knockBack(List<Entity> entities) {
        EntityDragon d = this.dragon;
        AxisAlignedBB body = d.dragonPartBody.boundingBox;
        double xm = (body.minX + body.maxX) / 2.0D;
        double zm = (body.minZ + body.maxZ) / 2.0D;
        for (Entity e : entities) {
            if (e instanceof EntityLivingBase) {
                double xd = e.posX - xm;
                double zd = e.posZ - zm;
                double dd = Math.max(xd * xd + zd * zd, 0.1D);
                e.addVelocity(xd / dd * 4.0D, 0.2F, zd / dd * 4.0D);
                e.velocityChanged = true;
                if (!isSitting() && ((AccessorEntityLivingBase) e).futureold$revengeTimer() < e.ticksExisted - 2) {
                    e.attackEntityFrom(DamageSource.causeMobDamage(d), 5.0F);
                }
            }
        }
    }

    private void bite(List<Entity> entities) {
        for (Entity e : entities) {
            if (e instanceof EntityLivingBase) {
                e.attackEntityFrom(DamageSource.causeMobDamage(this.dragon), 10.0F);
            }
        }
    }

    /** checkWalls: 1.7.10's blocks the dragon may break (Block.canEntityDestroy, mobGriefing), dragon_transparent. */
    private boolean checkWalls(AxisAlignedBB bb) {
        EntityDragon d = this.dragon;
        World world = d.worldObj;
        int x0 = MathHelper.floor_double(bb.minX), y0 = MathHelper.floor_double(bb.minY);
        int z0 = MathHelper.floor_double(bb.minZ), x1 = MathHelper.floor_double(bb.maxX);
        int y1 = MathHelper.floor_double(bb.maxY), z1 = MathHelper.floor_double(bb.maxZ);
        boolean griefing = world.getGameRules()
            .getGameRuleBooleanValue("mobGriefing");
        boolean hitWall = false;
        boolean destroyed = false;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    Block block = world.getBlock(x, y, z);
                    if (block.isAir(world, x, y, z) || block == Blocks.fire
                        || block instanceof com.futureold.block.BlockSoulFire) {
                        continue;
                    }
                    if (griefing && block.canEntityDestroy(world, x, y, z, d) && block != Blocks.iron_bars
                        && block != Blocks.end_portal_frame
                        && block != Blocks.end_portal
                        && block != Blocks.command_block) {
                        destroyed = world.setBlockToAir(x, y, z) || destroyed;
                    } else {
                        hitWall = true;
                    }
                }
            }
        }
        return hitWall;
    }

    /** checkCrystals: the nearest end crystal within 32 heals it 1 every 10 ticks (1.7.10's beam field). */
    private void checkCrystals() {
        EntityDragon d = this.dragon;
        if (d.healingEnderCrystal != null) {
            if (d.healingEnderCrystal.isDead) {
                d.healingEnderCrystal = null;
            } else if (d.ticksExisted % 10 == 0 && d.getHealth() < d.getMaxHealth()) {
                d.setHealth(d.getHealth() + 1.0F);
            }
        }
        if (d.getRNG()
            .nextInt(10) == 0) {
            EntityEnderCrystal nearest = null;
            double distance = Double.MAX_VALUE;
            for (Object o : d.worldObj
                .getEntitiesWithinAABB(EntityEnderCrystal.class, d.boundingBox.expand(32.0D, 32.0D, 32.0D))) {
                EntityEnderCrystal crystal = (EntityEnderCrystal) o;
                double dist = crystal.getDistanceSqToEntity(d);
                if (dist < distance) {
                    distance = dist;
                    nearest = crystal;
                }
            }
            d.healingEnderCrystal = nearest;
        }
    }

    /** onCrystalDestroyed (DragonFight's): its own crystal hurts its head, a phase may turn on the player. */
    public void onCrystalDestroyed(EntityEnderCrystal crystal) {
        EntityPlayer player = nearestPlayer(crystal.posX, crystal.posY, crystal.posZ, 64.0D);
        if (crystal == this.dragon.healingEnderCrystal) {
            hurt(this.dragon.dragonPartHead, DamageSource.setExplosionSource(null), 10.0F);
        }
        phase().onCrystalDestroyed(player);
    }

    // ------------------------------------------------------------------ damage

    /** EnderDragon.hurt(part): the head full, the rest a quarter and up to 1; sitting arrows bounce off burning. */
    public boolean hurt(EntityDragonPart part, DamageSource source, float damage) {
        if (phase().id() == DYING) {
            return false;
        }
        damage = phase().onHurt(source, damage);
        if (part != this.dragon.dragonPartHead) {
            damage = damage / 4.0F + Math.min(damage, 1.0F);
        }
        if (damage < 0.01F) {
            return false;
        }
        if (source.getEntity() instanceof EntityPlayer || source.isExplosion()) {
            float before = this.dragon.getHealth();
            ((Holder) this.dragon).futureold$reallyHurt(source, damage);
            if (isSitting()) {
                this.sittingDamageReceived += before - this.dragon.getHealth();
                if (this.sittingDamageReceived > 0.25F * this.dragon.getMaxHealth()) {
                    this.sittingDamageReceived = 0.0F;
                    setPhase(TAKEOFF);
                }
            }
        }
        return true;
    }

    /** handleKillingBlow: flying, it does not die where it is but flies to the portal (DYING). */
    public boolean handleKillingBlow() {
        if (isSitting() || phase().id() == DYING) {
            return false;
        }
        this.dragon.setHealth(1.0F);
        setPhase(DYING);
        return true;
    }

    // ------------------------------------------------------------------ the fight

    /** dragonFight != null: in the End. */
    private boolean inFight() {
        return this.dragon.worldObj.provider.dimensionId == DragonFight.THE_END;
    }

    /** dragonFight.aliveCrystals(). */
    private int aliveCrystals() {
        if (!inFight()) {
            return 0;
        }
        int count = 0;
        for (Object o : this.dragon.worldObj.loadedEntityList) {
            if (o instanceof EntityEnderCrystal && !((Entity) o).isDead) {
                Entity e = (Entity) o;
                if (e.posX * e.posX + e.posZ * e.posZ < 100.0D * 100.0D) {
                    count++;
                }
            }
        }
        return count;
    }

    /** MOTION_BLOCKING_NO_LEAVES's y over x, z (the chunk loaded). */
    private int height(int x, int z) {
        World world = this.dragon.worldObj;
        return world.getChunkFromBlockCoords(x, z)
            .getHeightValue(x & 15, z & 15);
    }

    /** The podium (EnderDragonFight.getPodiumLocation about 0, 0) under the heightmap. */
    private Vec3 egg() {
        return Vec3.createVectorHelper(0.0D, height(0, 0), 0.0D);
    }

    /** TargetingConditions.forCombat: alive, not creative. */
    private static boolean attackable(EntityPlayer p) {
        return p.isEntityAlive() && !p.capabilities.disableDamage;
    }

    /** level.getNearestPlayer(conditions, x, y, z) within range (no range: any). */
    private EntityPlayer nearestPlayer(double x, double y, double z, double range) {
        EntityPlayer nearest = null;
        double best = range < 0.0D ? Double.MAX_VALUE : range * range;
        for (Object o : this.dragon.worldObj.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (!attackable(p)) {
                continue;
            }
            double dist = p.getDistanceSq(x, y, z);
            if (dist < best) {
                best = dist;
                nearest = p;
            }
        }
        return nearest;
    }

    /** getHeadLookVector. */
    private Vec3 headLook() {
        EntityDragon d = this.dragon;
        int id = phase().id();
        float old = d.rotationPitch;
        if (id == LANDING || id == TAKEOFF) {
            Vec3 egg = egg();
            double dx = egg.xCoord + 0.5D - d.posX, dy = egg.yCoord + 0.5D - d.posY, dz = egg.zCoord + 0.5D - d.posZ;
            float dist = Math.max((float) Math.sqrt(dx * dx + dy * dy + dz * dz) / 4.0F, 1.0F);
            d.rotationPitch = -(6.0F / dist) * 1.5F * 5.0F;
        } else if (isSitting()) {
            d.rotationPitch = -45.0F;
        }
        Vec3 look = d.getLook(1.0F);
        d.rotationPitch = old;
        return look;
    }

    // ------------------------------------------------------------------ nodes and paths

    /** findClosestNode(): the 24 nodes made the first time. */
    private int findClosestNode() {
        if (this.nodes[0] == null) {
            for (int i = 0; i < 24; i++) {
                int yAdjustment = 5;
                int multiplier = i;
                int nodeX, nodeZ;
                if (i < 12) {
                    nodeX = MathHelper
                        .floor_float(60.0F * MathHelper.cos(2.0F * (-(float) Math.PI + (float) (Math.PI / 12) * multiplier)));
                    nodeZ = MathHelper
                        .floor_float(60.0F * MathHelper.sin(2.0F * (-(float) Math.PI + (float) (Math.PI / 12) * multiplier)));
                } else if (i < 20) {
                    multiplier -= 12;
                    nodeX = MathHelper
                        .floor_float(40.0F * MathHelper.cos(2.0F * (-(float) Math.PI + (float) (Math.PI / 8) * multiplier)));
                    nodeZ = MathHelper
                        .floor_float(40.0F * MathHelper.sin(2.0F * (-(float) Math.PI + (float) (Math.PI / 8) * multiplier)));
                    yAdjustment += 10;
                } else {
                    multiplier -= 20;
                    nodeX = MathHelper
                        .floor_float(20.0F * MathHelper.cos(2.0F * (-(float) Math.PI + (float) (Math.PI / 4) * multiplier)));
                    nodeZ = MathHelper
                        .floor_float(20.0F * MathHelper.sin(2.0F * (-(float) Math.PI + (float) (Math.PI / 4) * multiplier)));
                }
                int nodeY = Math.max(73, height(nodeX, nodeZ) + yAdjustment);
                this.nodes[i] = new Node(nodeX, nodeY, nodeZ);
            }
            int[] adjacency = { 6146, 8197, 8202, 16404, 32808, 32848, 65696, 131392, 131712, 263424, 526848, 525313,
                1581057, 3166214, 2138120, 6373424, 4358208, 12910976, 9044480, 9706496, 15216640, 13688832, 11763712,
                8257536 };
            System.arraycopy(adjacency, 0, this.nodeAdjacency, 0, 24);
        }
        return findClosestNode(this.dragon.posX, this.dragon.posY, this.dragon.posZ);
    }

    private int findClosestNode(double tX, double tY, double tZ) {
        if (this.nodes[0] == null) {
            findClosestNode();
        }
        float closestDist = 10000.0F;
        int closestIndex = 0;
        Node at = new Node(MathHelper.floor_double(tX), MathHelper.floor_double(tY), MathHelper.floor_double(tZ));
        int start = !inFight() || aliveCrystals() == 0 ? 12 : 0;
        for (int i = start; i < 24; i++) {
            float dist = this.nodes[i].distanceToSqr(at);
            if (dist < closestDist) {
                closestDist = dist;
                closestIndex = i;
            }
        }
        return closestIndex;
    }

    /** findPath: A* over the nodes' adjacency (the outer ring only while crystals live), then finalNode. */
    private Path findPath(int startIndex, int endIndex, Node finalNode) {
        for (Node node : this.nodes) {
            node.closed = false;
            node.open = false;
            node.f = node.g = node.h = 0.0F;
            node.cameFrom = null;
        }
        Node from = this.nodes[startIndex];
        Node to = this.nodes[endIndex];
        from.h = from.distanceTo(to);
        from.f = from.h;
        List<Node> open = new ArrayList<>();
        open.add(from);
        from.open = true;
        Node closest = from;
        int minimum = !inFight() || aliveCrystals() == 0 ? 12 : 0;
        while (!open.isEmpty()) {
            Node node = open.get(0);
            for (Node n : open) {
                if (n.f < node.f) {
                    node = n;
                }
            }
            open.remove(node);
            node.open = false;
            if (node == to) {
                if (finalNode != null) {
                    finalNode.cameFrom = to;
                    to = finalNode;
                }
                return reconstruct(to);
            }
            if (node.distanceTo(to) < closest.distanceTo(to)) {
                closest = node;
            }
            node.closed = true;
            int index = 0;
            for (int i = 0; i < 24; i++) {
                if (this.nodes[i] == node) {
                    index = i;
                    break;
                }
            }
            for (int i = minimum; i < 24; i++) {
                if ((this.nodeAdjacency[index] & 1 << i) > 0) {
                    Node next = this.nodes[i];
                    if (!next.closed) {
                        float g = node.g + node.distanceTo(next);
                        if (!next.open || g < next.g) {
                            next.cameFrom = node;
                            next.g = g;
                            next.h = next.distanceTo(to);
                            next.f = next.g + next.h;
                            if (!next.open) {
                                next.open = true;
                                open.add(next);
                            }
                        }
                    }
                }
            }
        }
        if (closest == from) {
            return null;
        }
        if (finalNode != null) {
            finalNode.cameFrom = closest;
            closest = finalNode;
        }
        return reconstruct(closest);
    }

    private static Path reconstruct(Node to) {
        List<Node> list = new ArrayList<>();
        for (Node node = to; node != null; node = node.cameFrom) {
            list.add(0, node);
        }
        return new Path(list);
    }

    /** The node index the holding pattern goes on to (outer ring with crystals, inner without). */
    private int nextRingNode(int current, boolean clockwise, boolean outerWhenAny) {
        int target = current;
        if (clockwise) {
            target++;
        } else {
            target--;
        }
        boolean outer = inFight() && (outerWhenAny || aliveCrystals() > 0);
        if (outer) {
            target %= 12;
            if (target < 0) {
                target += 12;
            }
        } else {
            target -= 12;
            target &= 7;
            target += 12;
        }
        return target;
    }

    /** navigateToNextPathNode: the next node, 0 to 20 over it. */
    private Vec3 nextTarget(Path path, Vec3 otherwise) {
        if (path != null && !path.isDone()) {
            Node current = path.next();
            path.advance();
            double y;
            do {
                y = current.y + this.dragon.getRNG()
                    .nextFloat() * 20.0F;
            } while (y < current.y);
            return Vec3.createVectorHelper(current.x, y, current.z);
        }
        return otherwise;
    }

    private double distSq(Vec3 v) {
        return v == null ? 0.0D : v.squareDistanceTo(this.dragon.posX, this.dragon.posY, this.dragon.posZ);
    }

    private boolean collided() {
        return this.dragon.isCollidedHorizontally || this.dragon.isCollidedVertically;
    }

    static final class Node {

        final int x, y, z;
        float f, g, h;
        boolean closed, open;
        Node cameFrom;

        Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        float distanceTo(Node o) {
            return (float) Math.sqrt(distanceToSqr(o));
        }

        float distanceToSqr(Node o) {
            float dx = o.x - this.x, dy = o.y - this.y, dz = o.z - this.z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    static final class Path {

        private final List<Node> nodes;
        private int index;

        Path(List<Node> nodes) {
            this.nodes = nodes;
        }

        boolean isDone() {
            return this.index >= this.nodes.size();
        }

        void advance() {
            this.index++;
        }

        Node next() {
            return this.nodes.get(this.index);
        }
    }

    // ------------------------------------------------------------------ the phases

    public abstract class Phase {

        public abstract int id();

        boolean isSitting() {
            return false;
        }

        void doClientTick() {}

        void doServerTick() {}

        void onCrystalDestroyed(EntityPlayer player) {}

        void begin() {}

        void end() {}

        float flySpeed() {
            return 0.6F;
        }

        Vec3 flyTarget() {
            return null;
        }

        float onHurt(DamageSource source, float damage) {
            return damage;
        }

        float turnSpeed() {
            float rotSpeed = MathHelper.sqrt_double(dragon.motionX * dragon.motionX + dragon.motionZ * dragon.motionZ)
                + 1.0F;
            float dist = Math.min(rotSpeed, 40.0F);
            return 0.7F / dist / rotSpeed;
        }
    }

    private abstract class Sitting extends Phase {

        @Override
        boolean isSitting() {
            return true;
        }

        /** Projectiles bounce off a perching dragon and catch fire. */
        @Override
        float onHurt(DamageSource source, float damage) {
            Entity direct = source.getSourceOfDamage();
            if (CANNOT_HURT_PERCHING.contains(source.getDamageType()) || direct instanceof EntityAbstractWindCharge) {
                if (direct != null) {
                    direct.setFire(1);
                }
                return 0.0F;
            }
            return damage;
        }
    }

    private final class HoldingPattern extends Phase {

        private Path path;
        private Vec3 target;
        private boolean clockwise;

        @Override
        public int id() {
            return HOLDING_PATTERN;
        }

        @Override
        void doServerTick() {
            double dist = distSq(this.target);
            if (dist < 100.0D || dist > 22500.0D || collided()) {
                findNewTarget();
            }
        }

        @Override
        void begin() {
            this.path = null;
            this.target = null;
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }

        private void findNewTarget() {
            Random random = dragon.getRNG();
            if (this.path != null && this.path.isDone()) {
                Vec3 egg = egg();
                int crystals = inFight() ? aliveCrystals() : 0;
                if (random.nextInt(crystals + 3) == 0) {
                    setPhase(LANDING_APPROACH);
                    return;
                }
                EntityPlayer player = nearestPlayer(egg.xCoord, egg.yCoord, egg.zCoord, -1.0D);
                double distSqr = player != null
                    ? player.getDistanceSq(egg.xCoord + 0.5D, egg.yCoord + 0.5D, egg.zCoord + 0.5D) / 512.0D
                    : 64.0D;
                if (player != null
                    && (random.nextInt((int) (distSqr + 2.0D)) == 0 || random.nextInt(crystals + 2) == 0)) {
                    strafe(player);
                    return;
                }
            }
            if (this.path == null || this.path.isDone()) {
                int current = findClosestNode();
                int target = current;
                if (random.nextInt(8) == 0) {
                    this.clockwise = !this.clockwise;
                    target += 6;
                }
                target = nextRingNode(target, this.clockwise, true);
                this.path = findPath(current, target, null);
                if (this.path != null) {
                    this.path.advance();
                }
            }
            this.target = nextTarget(this.path, this.target);
        }

        @Override
        void onCrystalDestroyed(EntityPlayer player) {
            if (player != null && attackable(player)) {
                strafe(player);
            }
        }
    }

    private void strafe(EntityPlayer player) {
        setPhase(STRAFE_PLAYER);
        ((StrafePlayer) this.phases[STRAFE_PLAYER]).setTarget(player);
    }

    private final class StrafePlayer extends Phase {

        private int fireballCharge;
        private Path path;
        private Vec3 target;
        private EntityLivingBase attackTarget;
        private boolean clockwise;

        @Override
        public int id() {
            return STRAFE_PLAYER;
        }

        @Override
        void doServerTick() {
            EntityDragon d = dragon;
            if (this.attackTarget == null) {
                setPhase(HOLDING_PATTERN);
                return;
            }
            EntityLivingBase t = this.attackTarget;
            if (this.path != null && this.path.isDone()) {
                double xd = t.posX - d.posX, zd = t.posZ - d.posZ;
                double heightOffset = Math.min(0.4F + Math.sqrt(xd * xd + zd * zd) / 80.0D - 1.0D, 10.0D);
                this.target = Vec3.createVectorHelper(t.posX, t.boundingBox.minY + heightOffset, t.posZ);
            }
            double dist = distSq(this.target);
            if (dist < 100.0D || dist > 22500.0D) {
                findNewTarget();
            }
            if (t.getDistanceSqToEntity(d) < 4096.0D && d.canEntityBeSeen(t)) {
                this.fireballCharge++;
                Vec3 aim = Vec3.createVectorHelper(t.posX - d.posX, 0.0D, t.posZ - d.posZ)
                    .normalize();
                float yaw = d.rotationYaw * (float) Math.PI / 180.0F;
                Vec3 dir = Vec3.createVectorHelper(MathHelper.sin(yaw), 0.0D, -MathHelper.cos(yaw))
                    .normalize();
                float angle = (float) (Math.acos(dir.dotProduct(aim)) * 180.0D / Math.PI) + 0.5F;
                if (this.fireballCharge >= 5 && angle >= 0.0F && angle < 10.0F) {
                    shoot(t);
                    this.fireballCharge = 0;
                    if (this.path != null) {
                        while (!this.path.isDone()) {
                            this.path.advance();
                        }
                    }
                    setPhase(HOLDING_PATTERN);
                }
            } else if (this.fireballCharge > 0) {
                this.fireballCharge--;
            }
        }

        private void shoot(EntityLivingBase t) {
            EntityDragon d = dragon;
            Vec3 view = d.getLook(1.0F);
            EntityDragonPart head = d.dragonPartHead;
            double sx = head.posX - view.xCoord;
            double sy = head.boundingBox.minY + head.height * 0.5D + 0.5D;
            double sz = head.posZ - view.zCoord;
            double dx = t.posX - sx;
            double dy = t.boundingBox.minY + t.height * 0.5D - sy;
            double dz = t.posZ - sz;
            {
                d.worldObj.playSoundEffect(
                    d.posX,
                    d.posY,
                    d.posZ,
                    FutureOld.MOD_ID + ":entity.ender_dragon.shoot",
                    10.0F,
                    (d.getRNG()
                        .nextFloat()
                        - d.getRNG()
                            .nextFloat())
                        * 0.2F + 1.0F);
            }
            d.worldObj.spawnEntityInWorld(new EntityDragonFireball(d.worldObj, d, sx, sy, sz, dx, dy, dz));
        }

        private void findNewTarget() {
            if (this.path == null || this.path.isDone()) {
                int current = findClosestNode();
                int target = current;
                if (dragon.getRNG()
                    .nextInt(8) == 0) {
                    this.clockwise = !this.clockwise;
                    target += 6;
                }
                target = nextRingNode(target, this.clockwise, false);
                this.path = findPath(current, target, null);
                if (this.path != null) {
                    this.path.advance();
                }
            }
            this.target = nextTarget(this.path, this.target);
        }

        @Override
        void begin() {
            this.fireballCharge = 0;
            this.target = null;
            this.path = null;
            this.attackTarget = null;
        }

        void setTarget(EntityLivingBase t) {
            this.attackTarget = t;
            int current = findClosestNode();
            int target = findClosestNode(t.posX, t.posY, t.posZ);
            int fx = MathHelper.floor_double(t.posX);
            int fz = MathHelper.floor_double(t.posZ);
            double xd = fx - dragon.posX, zd = fz - dragon.posZ;
            double ho = Math.min(0.4F + Math.sqrt(xd * xd + zd * zd) / 80.0D - 1.0D, 10.0D);
            Node finalNode = new Node(fx, MathHelper.floor_double(t.posY + ho), fz);
            this.path = findPath(current, target, finalNode);
            if (this.path != null) {
                this.path.advance();
                this.target = nextTarget(this.path, this.target);
            }
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }
    }

    private final class LandingApproach extends Phase {

        private Path path;
        private Vec3 target;

        @Override
        public int id() {
            return LANDING_APPROACH;
        }

        @Override
        void begin() {
            this.path = null;
            this.target = null;
        }

        @Override
        void doServerTick() {
            double dist = distSq(this.target);
            if (dist < 100.0D || dist > 22500.0D || collided()) {
                findNewTarget();
            }
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }

        private void findNewTarget() {
            if (this.path == null || this.path.isDone()) {
                int current = findClosestNode();
                Vec3 egg = egg();
                EntityPlayer player = nearestPlayer(egg.xCoord, egg.yCoord, egg.zCoord, -1.0D);
                int target;
                if (player != null) {
                    Vec3 aim = Vec3.createVectorHelper(player.posX, 0.0D, player.posZ)
                        .normalize();
                    target = findClosestNode(-aim.xCoord * 40.0D, 105.0D, -aim.zCoord * 40.0D);
                } else {
                    target = findClosestNode(40.0D, egg.yCoord, 0.0D);
                }
                Node finalNode = new Node((int) egg.xCoord, (int) egg.yCoord, (int) egg.zCoord);
                this.path = findPath(current, target, finalNode);
                if (this.path != null) {
                    this.path.advance();
                }
            }
            this.target = nextTarget(this.path, this.target);
            if (this.path != null && this.path.isDone()) {
                setPhase(LANDING);
            }
        }
    }

    /** The breath at its head (8 puffs, 26.3's look.yRot results unused: one way). */
    private void breath(Vec3 look, double vy, int puffs, int perPuff, boolean withMotion) {
        EntityDragon d = this.dragon;
        Random random = d.getRNG();
        EntityDragonPart head = d.dragonPartHead;
        double x = head.posX, y = head.boundingBox.minY + head.height * 0.5D, z = head.posZ;
        for (int i = 0; i < puffs; i++) {
            double px = x + random.nextGaussian() / 2.0D;
            double py = y + random.nextGaussian() / 2.0D;
            double pz = z + random.nextGaussian() / 2.0D;
            for (int j = 0; j < perPuff; j++) {
                double k = withMotion ? 1.0D : j;
                FutureOld.proxy.dragonBreath(
                    d.worldObj,
                    px,
                    py,
                    pz,
                    -look.xCoord * 0.08F * k + (withMotion ? d.motionX : 0.0D),
                    -look.yCoord * vy + (withMotion ? d.motionY : 0.0D),
                    -look.zCoord * 0.08F * k + (withMotion ? d.motionZ : 0.0D),
                    1.0F);
            }
        }
    }

    private final class Landing extends Phase {

        private Vec3 target;

        @Override
        public int id() {
            return LANDING;
        }

        @Override
        void doClientTick() {
            breath(headLook().normalize(), 0.3F, 8, 1, true);
        }

        @Override
        void doServerTick() {
            if (this.target == null) {
                Vec3 egg = egg();
                this.target = Vec3.createVectorHelper(egg.xCoord + 0.5D, egg.yCoord, egg.zCoord + 0.5D);
            }
            if (distSq(this.target) < 1.0D) {
                ((SittingFlaming) phases[SITTING_FLAMING]).flameCount = 0;
                setPhase(SITTING_SCANNING);
            }
        }

        @Override
        float flySpeed() {
            return 1.5F;
        }

        @Override
        float turnSpeed() {
            float rotSpeed = MathHelper.sqrt_double(dragon.motionX * dragon.motionX + dragon.motionZ * dragon.motionZ)
                + 1.0F;
            return Math.min(rotSpeed, 40.0F) / rotSpeed;
        }

        @Override
        void begin() {
            this.target = null;
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }
    }

    private final class SittingScanning extends Sitting {

        private int scanningTime;

        @Override
        public int id() {
            return SITTING_SCANNING;
        }

        @Override
        void doServerTick() {
            EntityDragon d = dragon;
            this.scanningTime++;
            EntityPlayer target = null;
            double best = 20.0D * 20.0D;
            for (Object o : d.worldObj.playerEntities) {
                EntityPlayer p = (EntityPlayer) o;
                double dist = p.getDistanceSqToEntity(d);
                if (attackable(p) && Math.abs(p.posY - d.posY) <= 10.0D && dist < best) {
                    best = dist;
                    target = p;
                }
            }
            if (target != null) {
                if (this.scanningTime > 25) {
                    setPhase(SITTING_ATTACKING);
                } else {
                    Vec3 aim = Vec3.createVectorHelper(target.posX - d.posX, 0.0D, target.posZ - d.posZ)
                        .normalize();
                    float yaw = d.rotationYaw * (float) Math.PI / 180.0F;
                    Vec3 dir = Vec3.createVectorHelper(MathHelper.sin(yaw), 0.0D, -MathHelper.cos(yaw))
                        .normalize();
                    float angle = (float) (Math.acos(dir.dotProduct(aim)) * 180.0D / Math.PI) + 0.5F;
                    if (angle < 0.0F || angle > 10.0F) {
                        double xd = target.posX - d.dragonPartHead.posX;
                        double zd = target.posZ - d.dragonPartHead.posZ;
                        double yRotDelta = MathHelper.clamp_double(
                            MathHelper.wrapAngleTo180_double(180.0D - Math.atan2(xd, zd) * 180.0D / Math.PI - d.rotationYaw),
                            -100.0D,
                            100.0D);
                        yRotA *= 0.8F;
                        float dist = (float) Math.sqrt(xd * xd + zd * zd) + 1.0F;
                        float rotSpeed = dist;
                        if (dist > 40.0F) {
                            dist = 40.0F;
                        }
                        yRotA += (float) yRotDelta * (0.7F / dist / rotSpeed);
                        d.rotationYaw += yRotA;
                    }
                }
            } else if (this.scanningTime >= 100) {
                EntityPlayer charge = nearestPlayer(d.posX, d.posY, d.posZ, 150.0D);
                setPhase(TAKEOFF);
                if (charge != null) {
                    setPhase(CHARGING_PLAYER);
                    ((ChargePlayer) phases[CHARGING_PLAYER]).target = Vec3
                        .createVectorHelper(charge.posX, charge.posY, charge.posZ);
                }
            }
        }

        @Override
        void begin() {
            this.scanningTime = 0;
        }
    }

    private final class SittingFlaming extends Sitting {

        private int flameTicks;
        private int flameCount;
        private EntityAreaEffectCloud flame;

        @Override
        public int id() {
            return SITTING_FLAMING;
        }

        @Override
        void doClientTick() {
            this.flameTicks++;
            if (this.flameTicks % 2 == 0 && this.flameTicks < 10) {
                breath(headLook().normalize(), 0.6F, 8, 6, false);
            }
        }

        @Override
        void doServerTick() {
            EntityDragon d = dragon;
            this.flameTicks++;
            if (this.flameTicks >= 200) {
                setPhase(this.flameCount >= 4 ? TAKEOFF : SITTING_SCANNING);
            } else if (this.flameTicks == 10) {
                EntityDragonPart head = d.dragonPartHead;
                Vec3 look = Vec3.createVectorHelper(head.posX - d.posX, 0.0D, head.posZ - d.posZ)
                    .normalize();
                double x = head.posX + look.xCoord * 5.0D / 2.0D;
                double z = head.posZ + look.zCoord * 5.0D / 2.0D;
                double initialY = head.boundingBox.minY + head.height * 0.5D;
                double y = initialY;
                int floor = com.futureold.compat.Height.minY(d.worldObj);
                while (d.worldObj.isAirBlock(
                    MathHelper.floor_double(x),
                    MathHelper.floor_double(y),
                    MathHelper.floor_double(z))) {
                    if (--y < floor) {
                        y = initialY;
                        break;
                    }
                }
                y = MathHelper.floor_double(y) + 1;
                this.flame = new EntityAreaEffectCloud(d.worldObj, x, y, z);
                this.flame.setOwner(d);
                this.flame.setRadius(5.0F);
                this.flame.setDuration(200);
                this.flame.setDragonBreath();
                this.flame.setPotionDurationScale(0.25F);
                this.flame.addEffect(new PotionEffect(Potion.harm.id, 1, 0));
                d.worldObj.spawnEntityInWorld(this.flame);
            }
        }

        @Override
        void begin() {
            this.flameTicks = 0;
            this.flameCount++;
        }

        @Override
        void end() {
            if (this.flame != null) {
                this.flame.setDead();
                this.flame = null;
            }
        }
    }

    private final class SittingAttacking extends Sitting {

        private int attackingTicks;

        @Override
        public int id() {
            return SITTING_ATTACKING;
        }

        @Override
        void doClientTick() {
            dragon.worldObj.playSound(
                dragon.posX,
                dragon.posY,
                dragon.posZ,
                "mob.enderdragon.growl",
                2.5F,
                0.8F + dragon.getRNG()
                    .nextFloat() * 0.3F,
                false);
        }

        @Override
        void doServerTick() {
            if (this.attackingTicks++ >= 40) {
                setPhase(SITTING_FLAMING);
            }
        }

        @Override
        void begin() {
            this.attackingTicks = 0;
        }
    }

    private final class Takeoff extends Phase {

        private boolean firstTick;
        private Path path;
        private Vec3 target;

        @Override
        public int id() {
            return TAKEOFF;
        }

        @Override
        void doServerTick() {
            if (!this.firstTick && this.path != null) {
                Vec3 egg = egg();
                double dx = egg.xCoord + 0.5D - dragon.posX, dy = egg.yCoord + 0.5D - dragon.posY;
                double dz = egg.zCoord + 0.5D - dragon.posZ;
                if (dx * dx + dy * dy + dz * dz >= 100.0D) {
                    setPhase(HOLDING_PATTERN);
                }
            } else {
                this.firstTick = false;
                int current = findClosestNode();
                Vec3 look = headLook();
                int target = findClosestNode(-look.xCoord * 40.0D, 105.0D, -look.zCoord * 40.0D);
                target = nextRingNode(target - 1, true, false);
                this.path = findPath(current, target, null);
                if (this.path != null) {
                    this.path.advance();
                    this.target = nextTarget(this.path, this.target);
                }
            }
        }

        @Override
        void begin() {
            this.firstTick = true;
            this.path = null;
            this.target = null;
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }
    }

    private final class ChargePlayer extends Phase {

        private Vec3 target;
        private int timeSinceCharge;

        @Override
        public int id() {
            return CHARGING_PLAYER;
        }

        @Override
        void doServerTick() {
            if (this.target == null) {
                setPhase(HOLDING_PATTERN);
            } else if (this.timeSinceCharge > 0 && this.timeSinceCharge++ >= 10) {
                setPhase(HOLDING_PATTERN);
            } else {
                double dist = distSq(this.target);
                if (dist < 100.0D || dist > 22500.0D || collided()) {
                    this.timeSinceCharge++;
                }
            }
        }

        @Override
        void begin() {
            this.target = null;
            this.timeSinceCharge = 0;
        }

        @Override
        float flySpeed() {
            return 3.0F;
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }
    }

    private final class Death extends Phase {

        private Vec3 target;
        private int time;

        @Override
        public int id() {
            return DYING;
        }

        @Override
        void doClientTick() {
            if (this.time++ % 10 == 0) {
                Random random = dragon.getRNG();
                float xo = (random.nextFloat() - 0.5F) * 8.0F;
                float yo = (random.nextFloat() - 0.5F) * 4.0F;
                float zo = (random.nextFloat() - 0.5F) * 8.0F;
                dragon.worldObj.spawnParticle(
                    "hugeexplosion",
                    dragon.posX + xo,
                    dragon.posY + 2.0D + yo,
                    dragon.posZ + zo,
                    0.0D,
                    0.0D,
                    0.0D);
            }
        }

        @Override
        void doServerTick() {
            this.time++;
            if (this.target == null) {
                Vec3 egg = egg();
                this.target = Vec3.createVectorHelper(egg.xCoord + 0.5D, egg.yCoord, egg.zCoord + 0.5D);
            }
            double dist = distSq(this.target);
            dragon.setHealth(dist < 100.0D || dist > 22500.0D || collided() ? 0.0F : 1.0F);
        }

        @Override
        void begin() {
            this.target = null;
            this.time = 0;
        }

        @Override
        float flySpeed() {
            return 3.0F;
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }
    }

    private final class Hover extends Phase {

        private Vec3 target;

        @Override
        public int id() {
            return HOVERING;
        }

        @Override
        void doServerTick() {
            if (this.target == null) {
                this.target = Vec3.createVectorHelper(dragon.posX, dragon.posY, dragon.posZ);
            }
        }

        @Override
        boolean isSitting() {
            return true;
        }

        @Override
        void begin() {
            this.target = null;
        }

        @Override
        float flySpeed() {
            return 1.0F;
        }

        @Override
        Vec3 flyTarget() {
            return this.target;
        }
    }
}
