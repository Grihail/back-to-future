package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

/** Boats and rafts, with chest kinds and leads, as 26.3's AbstractBoat. */
public class EntityModBoat extends Entity
    implements IEntityAdditionalSpawnData, IInventory, SeatVehicle, Leashes.Elastic {

    public static final String[] TYPES = { "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
        "cherry", "pale_oak", "poplar", "bamboo" };

    private enum Status {
        IN_WATER,
        UNDER_WATER,
        UNDER_FLOWING_WATER,
        ON_LAND,
        IN_AIR
    }

    private static final int HURT_TIME = 17;
    private static final int HURT_DIR = 18;
    private static final int DAMAGE = 19;
    private static final int PADDLE_LEFT = 20;
    private static final int PADDLE_RIGHT = 21;
    private static final int BUBBLE_TIME = 22;
    /** The entity id of what holds its lead (0: none). */
    private static final int LEASH_HOLDER = 23;

    public int type;
    public boolean chest;
    /** The back place's seat (server; null while no one sits there). */
    private EntityBoatSeat seat;
    private final ItemStack[] items = new ItemStack[27];

    private Status status;
    private Status previousStatus;
    private double waterLevel;
    private float landFriction;
    private float deltaRotation;
    private int outOfControlTicks;
    public final float[] paddlePositions = new float[2];

    /** 26.3's bubble column under it: over one this tick, and which way it goes (server). */
    private boolean aboveColumn;
    private boolean columnDown;
    /** How much it rocks, and the rocking angle (client). */
    private float bubbleMultiplier;
    private float bubbleAngle;
    private float bubbleAngleO;

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;

    public EntityModBoat(World world) {
        super(world);
        this.preventEntitySpawning = true;
        setSize(1.375F, 0.5625F);
        this.yOffset = 0.0F;
    }

    public EntityModBoat(World world, double x, double y, double z, float yaw, int type, boolean chest) {
        this(world);
        this.type = type;
        this.chest = chest;
        setPosition(x, y, z);
        this.rotationYaw = this.prevRotationYaw = yaw;
        this.prevPosX = x;
        this.prevPosY = y;
        this.prevPosZ = z;
    }

    public boolean isRaft() {
        return TYPES[this.type].equals("bamboo");
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(HURT_TIME, 0);
        this.dataWatcher.addObject(HURT_DIR, 1);
        this.dataWatcher.addObject(DAMAGE, 0.0F);
        this.dataWatcher.addObject(PADDLE_LEFT, (byte) 0);
        this.dataWatcher.addObject(PADDLE_RIGHT, (byte) 0);
        this.dataWatcher.addObject(BUBBLE_TIME, 0);
        this.dataWatcher.addObject(LEASH_HOLDER, 0);
    }

    public int hurtTime() {
        return this.dataWatcher.getWatchableObjectInt(HURT_TIME);
    }

    public int hurtDir() {
        return this.dataWatcher.getWatchableObjectInt(HURT_DIR);
    }

    public float damage() {
        return this.dataWatcher.getWatchableObjectFloat(DAMAGE);
    }

    public boolean paddle(int side) {
        return this.dataWatcher.getWatchableObjectByte(side == 0 ? PADDLE_LEFT : PADDLE_RIGHT) != 0;
    }

    private void setPaddles(boolean left, boolean right) {
        this.dataWatcher.updateObject(PADDLE_LEFT, (byte) (left ? 1 : 0));
        this.dataWatcher.updateObject(PADDLE_RIGHT, (byte) (right ? 1 : 0));
    }

    /** 26.3's getBubbleAngle: the rocking over a bubble column, in degrees. */
    public float bubbleAngle(float partial) {
        return this.bubbleAngleO + (this.bubbleAngle - this.bubbleAngleO) * partial;
    }

    /** The middle click: its item (creative), or the one in the inventory (Forge's pick). */
    @Override
    public ItemStack getPickedResult(net.minecraft.util.MovingObjectPosition target) {
        return itemOf(this.type, this.chest);
    }

    /** Paddle position in its stroke; a stopped paddle stays where it was. */
    public float rowingTime(int side, float partial) {
        return paddle(side) ? this.paddlePositions[side] - (float) (Math.PI / 8) * (1.0F - partial)
            : this.paddlePositions[side];
    }

    // ------------------------------------------------------------------ collisions

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public AxisAlignedBB getCollisionBox(Entity e) {
        // another boat's shape comes from addCollision
        return e instanceof EntityModBoat || e instanceof EntityBoatSeat ? null : e.boundingBox;
    }

    @Override
    public AxisAlignedBB getBoundingBox() {
        // what stands on it or bumps into it meets its shape (addCollision), not this square
        return null;
    }

    /** Player whose move the server is checking, so boats are left out and it is not sent back. */
    public static final ThreadLocal<Entity> CHECKED_PLAYER = new ThreadLocal<>();

    /** Sends who sits in a boat or seat to a player who starts seeing it. */
    public static final class RiderSync {

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onStartTracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
            Entity vehicle = event.target;
            if (!(vehicle instanceof EntityModBoat || vehicle instanceof EntityBoatSeat
                || vehicle instanceof EntityHappyGhast)
                || !(event.entityPlayer instanceof net.minecraft.entity.player.EntityPlayerMP)
                || vehicle.riddenByEntity == null) {
                return;
            }
            ((net.minecraft.entity.player.EntityPlayerMP) event.entityPlayer).playerNetServerHandler.sendPacket(
                new net.minecraft.network.play.server.S1BPacketEntityAttach(0, vehicle.riddenByEntity, vehicle));
        }
    }

    /** isUnderWater: under the water (still or flowing). */
    public boolean isUnderWater() {
        return this.status == Status.UNDER_WATER || this.status == Status.UNDER_FLOWING_WATER;
    }

    /** A boat passenger's eyes are not in water unless the boat is under water. */
    public static boolean eyesInDryBoat(Entity e) {
        Entity vehicle = e.ridingEntity;
        if (vehicle instanceof EntityBoatSeat) {
            vehicle = ((EntityBoatSeat) vehicle).boat();
        }
        if (!(vehicle instanceof EntityModBoat) || ((EntityModBoat) vehicle).isUnderWater()) {
            return false;
        }
        // where isInsideOfMaterial looks: posY and the eye height (1.7.10's own player has posY at its eyes)
        double eyeY = e.posY + e.getEyeHeight();
        return eyeY >= vehicle.boundingBox.minY && eyeY <= vehicle.boundingBox.maxY;
    }

    /** Whether an entity sits in a boat (its front place or its back seat). */
    public static boolean inBoat(Entity e) {
        Entity v = e.ridingEntity;
        return v instanceof EntityModBoat || v instanceof EntityBoatSeat && ((EntityBoatSeat) v).boat() != null;
    }

    /** A click on a mob in a boat with an empty hand: into the boat (the mob sits where one clicks the boat). */
    public static final class PassengerClick {

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onInteract(net.minecraftforge.event.entity.player.EntityInteractEvent event) {
            Entity target = event.target;
            if (target instanceof EntityPlayer || event.entityPlayer.getCurrentEquippedItem() != null
                || event.entityPlayer.isSneaking()) {
                return;
            }
            Entity vehicle = target.ridingEntity;
            if (vehicle instanceof EntityBoatSeat) {
                vehicle = ((EntityBoatSeat) vehicle).boat();
            }
            if (vehicle instanceof EntityModBoat) {
                event.setCanceled(true);
                vehicle.interactFirst(event.entityPlayer);
            }
        }
    }

    /** The side of its collision square (the model's width, 20 pixels). */
    private static final double COLLISION_SIDE = 1.25D;
    private AxisAlignedBB[] shape;
    private double shapeX = Double.NaN, shapeY, shapeZ;

    /** Collision square of the boat, 1.25 wide like its model. */
    public AxisAlignedBB[] shape() {
        if (this.shape != null && this.shapeX == this.posX && this.shapeY == this.boundingBox.minY
            && this.shapeZ == this.posZ) {
            return this.shape;
        }
        this.shapeX = this.posX;
        this.shapeY = this.boundingBox.minY;
        this.shapeZ = this.posZ;
        double h = COLLISION_SIDE / 2.0D;
        this.shape = new AxisAlignedBB[] { AxisAlignedBB.getBoundingBox(
            this.posX - h,
            this.boundingBox.minY,
            this.posZ - h,
            this.posX + h,
            this.boundingBox.maxY,
            this.posZ + h) };
        return this.shape;
    }

    /** Adds boat collision boxes that meet a box, skipping the mover and its own boat. */
    public static void addCollision(net.minecraft.world.World world, Entity mover, AxisAlignedBB box,
        List<AxisAlignedBB> list) {
        if (mover instanceof EntityBoatSeat || mover != null && mover == CHECKED_PLAYER.get()) {
            return;
        }
        for (Object o : world.getEntitiesWithinAABB(EntityModBoat.class, box.expand(1.5D, 1.0D, 1.5D))) {
            EntityModBoat b = (EntityModBoat) o;
            // its own passengers (as the boat has them too: not one just got off) pass through it
            if (b == mover || b.isDead || mover != null && (mover.ridingEntity == b && b.riddenByEntity == mover
                || mover.ridingEntity instanceof EntityBoatSeat && ((EntityBoatSeat) mover.ridingEntity).boat() == b
                    && mover.ridingEntity.riddenByEntity == mover)) {
                continue;
            }
            for (AxisAlignedBB s : b.shape()) {
                // (a boat too: a boat lying on another sank into it as the one under it moved up, and fell through)
                if (mover != null && mover.boundingBox.maxX > s.minX && mover.boundingBox.minX < s.maxX
                    && mover.boundingBox.maxZ > s.minZ && mover.boundingBox.minZ < s.maxZ
                    && mover.boundingBox.minY < s.maxY && mover.boundingBox.minY >= s.maxY - SINK) {
                    // what already sits a little into the boat rests on it instead of falling through
                    AxisAlignedBB rest = AxisAlignedBB
                        .getBoundingBox(s.minX, s.minY, s.minZ, s.maxX, mover.boundingBox.minY, s.maxZ);
                    if (rest.intersectsWith(box) || box.minY < rest.maxY) {
                        list.add(rest);
                    }
                } else if (s.intersectsWith(box)) {
                    list.add(s);
                }
            }
        }
    }

    /** Whether a box meets a boat (placing one: noCollision, whole boats, none resting on another). */
    public static boolean boatIn(net.minecraft.world.World world, AxisAlignedBB box) {
        for (Object o : world.getEntitiesWithinAABB(EntityModBoat.class, box.expand(1.5D, 1.0D, 1.5D))) {
            EntityModBoat b = (EntityModBoat) o;
            if (!b.isDead && b.shape()[0].intersectsWith(box)) {
                return true;
            }
        }
        return false;
    }

    /** How far into the boat's top what stands on it may be and still stand on it. */
    private static final double SINK = 0.4D;

    /** Lifts what stands slightly into the boat's top as it rises. */
    private void liftStanders() {
        AxisAlignedBB s = shape()[0];
        AxisAlignedBB above = AxisAlignedBB.getBoundingBox(s.minX, s.maxY - SINK, s.minZ, s.maxX, s.maxY + 0.01D, s.maxZ);
        for (Object o : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, above)) {
            Entity e = (Entity) o;
            if (e instanceof EntityBoatSeat || e.ridingEntity != null || e.noClip || e.boundingBox.minY >= s.maxY
                || e.boundingBox.minY < s.maxY - SINK) {
                continue;
            }
            // a boat on it is moved where it is moved: by the client of a player in it, else by the server
            boolean ours = e instanceof EntityModBoat
                ? (this.worldObj.isRemote ? e.riddenByEntity != null && FutureOld.proxy.isOwnPlayer(e.riddenByEntity)
                    : !(e.riddenByEntity instanceof EntityPlayer))
                : this.worldObj.isRemote ? FutureOld.proxy.isOwnPlayer(e) : !(e instanceof EntityPlayer);
            if (ours) {
                e.moveEntity(0.0D, s.maxY - e.boundingBox.minY, 0.0D);
                if (e.motionY < 0.0D) {
                    e.motionY = 0.0D;
                }
                e.onGround = true;
            }
        }
    }

    @Override
    public boolean canBePushed() {
        return true;
    }

    /** EntitySelector.pushableBy: what may be pushed (isPushable: a live mob not on a ladder, a boat, a minecart). */
    private static boolean pushable(Entity e) {
        if (e instanceof EntityModBoat || e instanceof net.minecraft.entity.item.EntityMinecart) {
            return true;
        }
        if (!(e instanceof EntityLivingBase) || !e.isEntityAlive() || ((EntityLivingBase) e).isOnLadder()) {
            return false;
        }
        // Bat, ArmorStand: not pushable; AbstractHorse: not while ridden; Warden: not while digging or emerging
        if (e instanceof net.minecraft.entity.passive.EntityBat || e instanceof EntityArmorStand
            || e instanceof net.minecraft.entity.passive.EntityHorse && e.riddenByEntity != null) {
            return false;
        }
        if (e instanceof EntityWarden) {
            int pose = ((EntityWarden) e).getPose();
            return pose != EntityWarden.DIGGING && pose != EntityWarden.EMERGING;
        }
        return true;
    }

    /** hasEnoughSpaceFor: narrower than the boat. */
    private boolean hasEnoughSpaceFor(Entity e) {
        return e.width < this.width;
    }

    /** Whether a mob may be picked up by the boat. */
    private boolean canPickUp(Entity e) {
        return e instanceof EntityLivingBase && !(e instanceof EntityPlayer) && hasEnoughSpaceFor(e) && !e.isSneaking()
            && !(e instanceof net.minecraft.entity.boss.EntityDragon)
            && !(e instanceof net.minecraft.entity.boss.EntityWither) && !(e instanceof EntityWarden)
            && !EntityTags.is(e, "cannot_be_pushed_onto_boats");
    }

    /** Whether the boat's eyes (0.5625 up) are under the water's surface. */
    private boolean eyeInWater() {
        double eyeY = this.boundingBox.minY + 0.5625D;
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(eyeY);
        int z = MathHelper.floor_double(this.posZ);
        return water(x, y, z) && eyeY < liquidHeight(x, y, z);
    }

    /** Pushes a nearby boat or a lower entity 0.05 away, unless it carries a rider. */
    private void boatPush(Entity e) {
        // anything with feet no higher than the boat's bottom pushes it; low or flying boxes by the middle
        double feetLimit = e.height < 1.0F
            || e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isFlying
                ? (this.boundingBox.minY + this.boundingBox.maxY) * 0.5D : this.boundingBox.minY + 1.0E-7D;
        // a player's feet where its client had them, not after the server's own fall
        double feet = e instanceof EntityPlayer && !e.worldObj.isRemote ? Math.max(e.boundingBox.minY, e.prevPosY)
            : e.boundingBox.minY;
        // another boat pushes only when more than 0.2 below its top, so stacked boats stay put
        if (e instanceof EntityModBoat
            ? !(e.boundingBox.minY < this.boundingBox.maxY - 0.2D && e.boundingBox.maxY > this.boundingBox.minY + 0.2D)
            : !(feet < feetLimit)) {
            return;
        }
        if (e.ridingEntity == this || this.ridingEntity == e || e.noClip || this.noClip) {
            return;
        }
        // a passenger pushes the boats above it, not the one under its own boat
        if (!(e instanceof EntityModBoat) && inBoat(e)) {
            Entity own = e.ridingEntity instanceof EntityBoatSeat ? ((EntityBoatSeat) e.ridingEntity).boat()
                : e.ridingEntity;
            if (own != null && this.boundingBox.minY <= own.boundingBox.minY + 0.2D) {
                return;
            }
        }
        double xa = e.posX - this.posX;
        double za = e.posZ - this.posZ;
        double dd = Math.max(Math.abs(xa), Math.abs(za));
        if (dd < 0.01F) {
            return;
        }
        dd = Math.sqrt(dd);
        xa /= dd;
        za /= dd;
        double pow = Math.min(1.0D, 1.0D / dd);
        xa *= pow * 0.05F;
        za *= pow * 0.05F;
        // push only while slower than the push, else it gains speed without end
        double len = Math.sqrt(xa * xa + za * za);
        double along = len > 0.0D ? -(this.motionX * xa + this.motionZ * za) / len : 0.0D;
        if (this.riddenByEntity == null && along < len * 2.5D) {
            addVelocity(-xa, 0.0D, -za);
        }
        if (e.riddenByEntity == null && pushable(e)) {
            e.addVelocity(xa, 0.0D, za);
        }
    }

    /** A mob or player beside the boat pushes it by boatPush's rule. */
    @Override
    public void applyEntityCollision(Entity e) {
        boatPush(e);
    }

    @Override
    public boolean canBeCollidedWith() {
        return !this.isDead;
    }

    @Override
    public double getMountedYOffset() {
        // The rider's feet 0.45 below the bottom (26.3's seat); a raft sits higher
        return isRaft() ? 0.25D : 0.05D;
    }

    // ------------------------------------------------------------------ hits

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable()) {
            return false;
        }
        if (this.worldObj.isRemote || this.isDead) {
            return true;
        }
        if (source instanceof EntityDamageSourceIndirect && source.getEntity() != null
            && (source.getEntity() == this.riddenByEntity || source.getEntity() == backRider())) {
            return false;
        }
        this.dataWatcher.updateObject(HURT_DIR, -hurtDir());
        this.dataWatcher.updateObject(HURT_TIME, 10);
        this.dataWatcher.updateObject(DAMAGE, damage() + amount * 10.0F);
        setBeenAttacked();
        boolean creative = source.getEntity() instanceof EntityPlayer
            && ((EntityPlayer) source.getEntity()).capabilities.isCreativeMode;
        if (creative || damage() > 40.0F) {
            if (!creative) {
                drop();
            }
            // AbstractBoat.remove: a destroyed boat drops its lead
            dropLeash(true);
            setDead();
        }
        return true;
    }

    private void drop() {
        ItemStack item = itemOf(this.type, this.chest);
        if (item != null) {
            entityDropItem(item, 0.0F);
        }
        for (int i = 0; i < this.items.length; i++) {
            if (this.items[i] != null) {
                entityDropItem(this.items[i], 0.0F);
                this.items[i] = null;
            }
        }
    }

    /** The item of a boat: vanilla's for the oak one. */
    public static ItemStack itemOf(int type, boolean chest) {
        if (type == 0 && !chest) {
            return new ItemStack(Items.boat);
        }
        String w = TYPES[type];
        return ModItems.stack(w + (chest ? "_chest_" : "_") + (w.equals("bamboo") ? "raft" : "boat"), 1);
    }

    @Override
    protected void updateFallState(double dy, boolean onGround) {
        // A boat does not break when it falls
        this.fallDistance = 0.0F;
    }

    // ------------------------------------------------------------------ riding

    @Override
    public boolean interactFirst(EntityPlayer player) {
        // Entity.interact: the holder takes its lead off; a lead ties it to the player (not when a player holds it)
        Entity holder = leashHolder();
        if (holder == player) {
            if (!this.worldObj.isRemote) {
                dropLeash(!player.capabilities.isCreativeMode);
                com.futureold.block.Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 6, player);
                playSound(FutureOld.MOD_ID + ":item.lead.untied", 1.0F, 1.0F);
            }
            return true;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() == Items.lead && !(holder instanceof EntityPlayer)) {
            // canHaveALeashAttachedTo: within its snap distance
            if (!this.worldObj.isRemote && Leashes.leashDistanceTo(this, player) <= leashSnapDistanceTo(player)) {
                if (holder != null) {
                    dropLeash(true);
                }
                setLeashHolder(player);
                playSound(FutureOld.MOD_ID + ":item.lead.tied", 1.0F, 1.0F);
                held.stackSize--;
            }
            return true;
        }
        if (this.chest && player.isSneaking()) {
            if (!this.worldObj.isRemote) {
                player.displayGUIChest(this);
                PiglinAi.angerNearbyPiglins(player, true);
            }
            return true;
        }
        // AbstractBoat.interact: not sneaking; a place free (canAddPassenger), the boat not 3 s under water
        if (player.isSneaking() || player.ridingEntity != null || eyeInWater()
            || passengerCount() >= maxPassengers() && !(this.riddenByEntity != null
                && !(this.riddenByEntity instanceof EntityPlayer) && maxPassengers() > 1 && backRider() == null)) {
            return false;
        }
        if (!this.worldObj.isRemote && this.outOfControlTicks < 60) {
            addPassenger(player);
        }
        return true;
    }

    // ------------------------------------------------------------------ passengers

    /** getMaxPassengers: two, a chest boat one. */
    public int maxPassengers() {
        return this.chest ? 1 : 2;
    }

    public EntityBoatSeat seat() {
        return this.seat;
    }

    /** A loaded seat that found its boat again. */
    @Override
    public void adoptSeat(EntityBoatSeat seat) {
        if (this.seat == null || this.seat.isDead) {
            this.seat = seat;
        }
    }

    /** Who sits in the back place, or null. */
    public Entity backRider() {
        return this.seat != null && !this.seat.isDead ? this.seat.riddenByEntity : null;
    }

    public int passengerCount() {
        return (this.riddenByEntity != null ? 1 : 0) + (backRider() != null ? 1 : 0);
    }

    /** The passengers: the front one, then the back one. */
    @Override
    public java.util.List<Entity> passengers() {
        java.util.List<Entity> out = new java.util.ArrayList<>(2);
        if (this.riddenByEntity != null) {
            out.add(this.riddenByEntity);
        }
        if (backRider() != null) {
            out.add(backRider());
        }
        return out;
    }

    /** startRiding: the front place first (its rider controls the boat if a player), then the back one. */
    @Override
    public void addPassenger(Entity e) {
        if (e instanceof EntityPlayer && this.riddenByEntity != null && !(this.riddenByEntity instanceof EntityPlayer)
            && maxPassengers() > 1 && backRider() == null) {
            // Not 26.3's: a player getting in takes the front place (to steer), a mob there moves to the back
            Entity mob = this.riddenByEntity;
            EntityBoatSeat s = new EntityBoatSeat(this, 1);
            placeSeat(s);
            this.worldObj.spawnEntityInWorld(s);
            this.seat = s;
            mob.mountEntity(s);
            // tell clients the mob moved before the player's riding, so both are not dismounted
            if (this.worldObj instanceof net.minecraft.world.WorldServer) {
                ((net.minecraft.world.WorldServer) this.worldObj).getEntityTracker()
                    .func_151247_a(mob, new net.minecraft.network.play.server.S1BPacketEntityAttach(0, mob, s));
            }
            e.mountEntity(this);
        } else if (this.riddenByEntity == null) {
            e.mountEntity(this);
        } else if (maxPassengers() > 1 && backRider() == null) {
            EntityBoatSeat s = new EntityBoatSeat(this, 1);
            placeSeat(s);
            this.worldObj.spawnEntityInWorld(s);
            this.seat = s;
            e.mountEntity(s);
        }
    }

    @Override
    public boolean hasSeat(EntityBoatSeat seat) {
        return this.seat == seat;
    }

    @Override
    public void placeSeatRider(EntityBoatSeat seat, Entity rider) {
        placeRider(rider, 1);
    }

    @Override
    public double seatMountedYOffset(EntityBoatSeat seat) {
        return getMountedYOffset();
    }

    /** A passenger gets off: beside the boat (getDismountLocationForPassenger), not on top of it. */
    @Override
    public void dismount(Entity rider) {
        if (rider instanceof EntityPlayer) {
            // EntityPlayer.mountEntity(null) asks dismountEntity (MixinEntityLivingBase: dismountLocation)
            rider.mountEntity(null);
            return;
        }
        rider.mountEntity(null);
        if (rider instanceof EntityLivingBase) {
            double[] at = dismountLocation((EntityLivingBase) rider);
            rider.setLocationAndAngles(at[0], at[1], at[2], rider.rotationYaw, rider.rotationPitch);
        }
    }

    /** ejectPassengers. */
    public void ejectPassengers() {
        Entity back = backRider();
        if (this.riddenByEntity != null) {
            dismount(this.riddenByEntity);
        }
        if (back != null) {
            dismount(back);
        }
    }

    /** Passenger offset along the boat: middle when alone, front and back for two. */
    private double placeOffset(Entity rider, int index) {
        double offset = this.chest ? 0.15D : 0.0D;
        if (passengerCount() > 1) {
            offset = index == 0 ? 0.2D : -0.6D;
            if (rider instanceof net.minecraft.entity.passive.EntityAnimal) {
                offset += 0.2D;
            }
        }
        return offset;
    }

    /** Puts the back seat in its place. */
    @Override
    public void placeSeat(EntityBoatSeat s) {
        if (this.seat == null || this.seat.isDead) {
            // the client learns of its seat here
            this.seat = s;
        }
        double yaw = Math.toRadians(this.rotationYaw);
        Entity rider = s.riddenByEntity;
        double offset = rider != null ? placeOffset(rider, 1) : -0.6D;
        s.setPosition(this.posX - Math.sin(yaw) * offset, this.posY, this.posZ + Math.cos(yaw) * offset);
    }

    /** Riding offset of 1.7.10 mobs (zombies, skeletons, phantoms), halved for babies. */
    public static double ridingOffset(Entity e) {
        double r = 0.0D;
        if (e instanceof net.minecraft.entity.monster.EntityZombie) {
            r = -0.7D;
        } else if (e instanceof net.minecraft.entity.monster.EntitySkeleton) {
            r = ((net.minecraft.entity.monster.EntitySkeleton) e).getSkeletonType() == 1 ? -0.875D : -0.7D;
        } else if (e instanceof EntityPhantom) {
            r = -0.125D;
        } else if (e instanceof EntityHusk && ((EntityHusk) e).isChild()) {
            // Husk.BABY_DIMENSIONS: its own vehicle attachment, 0.1875
            return -0.1875D;
        } else if (e instanceof EntityModZombie || e instanceof EntityModSkeleton) {
            // 26.3's husk and parched
            r = -0.7D;
        }
        if (e instanceof EntityLivingBase && ((EntityLivingBase) e).isChild()) {
            r *= 0.5D;
        }
        return r;
    }

    /** Who sat in each place when last placed, and the boat's turn then (the riders turn with the boat). */
    private final Entity[] turnRiders = new Entity[2];
    private final float[] turnYaws = new float[2];

    void placeRider(Entity rider, int index) {
        double offset = placeOffset(rider, index);
        double yaw = Math.toRadians(this.rotationYaw);
        // a player as before; a mob's feet at the boat's ride height plus its riding offset
        double y = rider instanceof EntityPlayer ? this.posY + getMountedYOffset() + rider.getYOffset()
            : this.posY + this.height * (isRaft() ? 0.8888889D : 1.0D / 3.0D) + ridingOffset(rider) + rider.yOffset;
        rider.setPosition(this.posX - Math.sin(yaw) * offset, y, this.posZ + Math.cos(yaw) * offset);
        if (rider instanceof EntityLivingBase) {
            // calculateEntityAnimation: a passenger's walk stops (1.7.10 swung its legs with the boat's moving)
            EntityLivingBase living = (EntityLivingBase) rider;
            living.limbSwingAmount = 0.0F;
            living.prevLimbSwingAmount = 0.0F;
        }
        if (EntityTags.is(rider, "can_turn_in_boats")) {
            // AbstractBoat.positionRider: a breeze is neither turned with the boat nor held to its way
            return;
        }
        boolean local = this.worldObj.isRemote ? rider instanceof EntityLivingBase
            && ((EntityLivingBase) rider).isClientWorld() : !(rider instanceof EntityPlayer);
        // turn the rider by the whole boat turn since last placed, so the view clamp does not jerk
        float turn = 0.0F;
        if (this.turnRiders[index] == rider) {
            turn = MathHelper.wrapAngleTo180_float(this.rotationYaw - this.turnYaws[index]);
        }
        this.turnRiders[index] = rider;
        this.turnYaws[index] = this.rotationYaw;
        if (local) {
            rider.rotationYaw += turn;
            if (rider instanceof EntityLivingBase) {
                ((EntityLivingBase) rider).rotationYawHead += turn;
            }
        }
        if (rider instanceof net.minecraft.entity.EntityLiving) {
            net.minecraft.entity.EntityLiving mob = (net.minecraft.entity.EntityLiving) rider;
            float body = this.rotationYaw;
            if (rider instanceof net.minecraft.entity.passive.EntityAnimal && passengerCount() == maxPassengers()
                && maxPassengers() > 1) {
                body += rider.getEntityId() % 2 == 0 ? 90.0F : 270.0F;
            }
            // the previous turns stay the last tick's, so the turn is drawn smoothly between ticks
            mob.renderYawOffset = body;
            mob.rotationYaw = body;
            // clampHeadRotationToBody
            float limit = rider instanceof com.futureold.entity.ai.AiMob
                ? ((com.futureold.entity.ai.AiMob) rider).getMaxHeadYRot() : 75.0F;
            float delta = MathHelper.wrapAngleTo180_float(body - mob.rotationYawHead);
            float target = MathHelper.clamp_float(delta, -limit, limit);
            mob.rotationYawHead += delta - target;
        } else {
            if (rider instanceof EntityLivingBase) {
                ((EntityLivingBase) rider).renderYawOffset = this.rotationYaw;
            }
            clampRider(rider);
        }
    }

    /** Where a passenger gets off: beside the boat where it looks, else on top of it. */
    public double[] dismountLocation(EntityLivingBase passenger) {
        double distance = (this.width * MathHelper.sqrt_float(2.0F) + passenger.width + 1.0E-5F) / 2.0D;
        float rad = passenger.rotationYaw * (float) (Math.PI / 180.0D);
        float dirX = -MathHelper.sin(rad);
        float dirZ = MathHelper.cos(rad);
        float scale = Math.max(Math.abs(dirX), Math.abs(dirZ));
        double targetX = this.posX + dirX * distance / scale;
        double targetZ = this.posZ + dirZ * distance / scale;
        int bx = MathHelper.floor_double(targetX);
        int by = MathHelper.floor_double(this.boundingBox.maxY);
        int bz = MathHelper.floor_double(targetZ);
        if (this.worldObj.getBlock(bx, by - 1, bz)
            .getMaterial() != net.minecraft.block.material.Material.water) {
            List<double[]> targets = new ArrayList<>();
            double floor = floorHeight(bx, by, bz);
            if (floorValid(floor)) {
                targets.add(new double[] { targetX, by + floor, targetZ });
            }
            double belowFloor = floorHeight(bx, by - 1, bz);
            if (floorValid(belowFloor)) {
                targets.add(new double[] { targetX, by - 1 + belowFloor, targetZ });
            }
            // getDismountPoses: standing; a player also crouching (1.5) and swimming (0.6)
            float[] heights = passenger instanceof EntityPlayer ? new float[] { 1.8F, 1.5F, 0.6F }
                : new float[] { passenger.height };
            for (float h : heights) {
                for (double[] t : targets) {
                    double w = passenger.width / 2.0D;
                    AxisAlignedBB box = AxisAlignedBB.getBoundingBox(t[0] - w, t[1], t[2] - w, t[0] + w, t[1] + h, t[2] + w);
                    if (this.worldObj.func_147461_a(box)
                        .isEmpty()) {
                        return t;
                    }
                }
            }
        }
        return new double[] { this.posX, this.boundingBox.maxY, this.posZ };
    }

    private static boolean floorValid(double floor) {
        return !Double.isInfinite(floor) && floor < 1.0D;
    }

    /** BlockGetter.getBlockFloorHeight: the top of the block's collision there, or of the one under less 1. */
    private double floorHeight(int x, int y, int z) {
        double top = collisionTop(x, y, z);
        if (!Double.isNaN(top)) {
            return top - y;
        }
        double below = collisionTop(x, y - 1, z);
        return !Double.isNaN(below) && below - (y - 1) >= 1.0D ? below - (y - 1) - 1.0D : Double.NEGATIVE_INFINITY;
    }

    /** The highest collision box of the block (NaN: none). */
    private double collisionTop(int x, int y, int z) {
        List<AxisAlignedBB> boxes = new ArrayList<>();
        this.worldObj.getBlock(x, y, z)
            .addCollisionBoxesToList(
                this.worldObj,
                x,
                y,
                z,
                AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1),
                boxes,
                null);
        double top = Double.NaN;
        for (AxisAlignedBB b : boxes) {
            if (Double.isNaN(top) || b.maxY > top) {
                top = b.maxY;
            }
        }
        return top;
    }

    /** The rider sits, turns with the boat and looks at most 105 degrees aside (26.3's clampRotation). */
    @Override
    public void updateRiderPosition() {
        if (this.riddenByEntity != null) {
            placeRider(this.riddenByEntity, 0);
        }
    }

    /** 26.3's clampRotation: the rider looks at most 105 degrees aside from the boat. */
    public void clampRider(Entity rider) {
        float f = MathHelper.wrapAngleTo180_float(rider.rotationYaw - this.rotationYaw);
        float clamped = MathHelper.clamp_float(f, -105.0F, 105.0F);
        rider.prevRotationYaw += clamped - f;
        rider.rotationYaw += clamped - f;
        if (rider instanceof EntityLivingBase) {
            ((EntityLivingBase) rider).rotationYawHead = rider.rotationYaw;
        }
    }

    /** Whether this side moves the boat: the front rider's client, else the server. */
    private boolean simulated() {
        if (!this.worldObj.isRemote) {
            return !(this.riddenByEntity instanceof EntityPlayer);
        }
        return this.riddenByEntity instanceof EntityPlayer
            && ((EntityLivingBase) this.riddenByEntity).isClientWorld();
    }

    /** Applies the boat position sent by the rider's client; moves over 10 blocks are refused. */
    public void moveFromRider(EntityPlayer sender, double x, double y, double z, float yaw, boolean left,
        boolean right) {
        if (this.riddenByEntity != sender || this.isDead) {
            return;
        }
        double dx = x - this.posX, dy = y - this.posY, dz = z - this.posZ;
        if (dx * dx + dy * dy + dz * dz > 100.0D) {
            return;
        }
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        setPosition(x, y, z);
        this.rotationYaw = yaw;
        setPaddles(left, right);
    }

    private long lastBumpLog;

    /** Temporary: what stopped a ridden boat sideways (to find what a low ceiling hits). */
    private void logBump(AxisAlignedBB before, double dx, double dz) {
        if (this.worldObj.getTotalWorldTime() - this.lastBumpLog < 20L) {
            return;
        }
        this.lastBumpLog = this.worldObj.getTotalWorldTime();
        AxisAlignedBB swept = before.addCoord(dx, 0.0D, dz);
        StringBuilder sb = new StringBuilder();
        sb.append("[boat bump] boat y ").append(String.format("%.3f..%.3f", before.minY, before.maxY))
            .append(" water ").append(String.format("%.3f", this.waterLevel)).append(" status ").append(this.status);
        int x0 = MathHelper.floor_double(swept.minX), x1 = MathHelper.floor_double(swept.maxX);
        int y0 = MathHelper.floor_double(swept.minY) - 1, y1 = MathHelper.floor_double(swept.maxY);
        int z0 = MathHelper.floor_double(swept.minZ), z1 = MathHelper.floor_double(swept.maxZ);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    List<AxisAlignedBB> boxes = new ArrayList<>();
                    Block b = this.worldObj.getBlock(x, y, z);
                    b.addCollisionBoxesToList(this.worldObj, x, y, z, swept, boxes, this);
                    for (AxisAlignedBB bb : boxes) {
                        sb.append(" | block ").append(Block.blockRegistry.getNameForObject(b)).append(':')
                            .append(this.worldObj.getBlockMetadata(x, y, z)).append(" at ").append(x).append(',')
                            .append(y).append(',').append(z)
                            .append(String.format(" y %.3f..%.3f", bb.minY, bb.maxY));
                    }
                }
            }
        }
        for (Object o : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, swept.expand(0.25D, 0.25D, 0.25D))) {
            Entity e = (Entity) o;
            AxisAlignedBB c = getCollisionBox(e);
            if (c != null && c.intersectsWith(swept)) {
                sb.append(" | entity ").append(e.getClass().getSimpleName())
                    .append(String.format(" y %.3f..%.3f", c.minY, c.maxY));
            }
        }
        FutureOld.LOGGER.info(sb.toString());
    }

    /** The own player who rode this boat last tick (client): getting off puts it where the server will. */
    private Entity lastLocalRider;

    /** The local player stands at the dismount spot at once instead of falling through the boat. */
    private void placeLocalDismount() {
        if (!this.worldObj.isRemote) {
            return;
        }
        Entity front = this.riddenByEntity, back = backRider();
        Entity local = front != null && FutureOld.proxy.isOwnPlayer(front) ? front
            : back != null && FutureOld.proxy.isOwnPlayer(back) ? back : null;
        Entity left = this.lastLocalRider;
        if (left != null && local == null && left.ridingEntity == null && !left.isDead) {
            double[] at = dismountLocation((EntityLivingBase) left);
            left.setPosition(at[0], at[1] + left.yOffset, at[2]);
            left.motionY = 0.0D;
        }
        this.lastLocalRider = local;
    }

    // ------------------------------------------------------------------ the tick

    @Override
    public void onUpdate() {
        this.previousStatus = this.status;
        this.status = status();
        if (this.status == Status.UNDER_WATER || this.status == Status.UNDER_FLOWING_WATER) {
            this.outOfControlTicks++;
        } else {
            this.outOfControlTicks = 0;
        }
        if (!this.worldObj.isRemote && this.outOfControlTicks >= 60) {
            ejectPassengers();
        }
        if (!this.worldObj.isRemote && this.riddenByEntity == null) {
            // the back passenger takes the front place when it is left (26.3's list of passengers)
            Entity back = backRider();
            if (back != null) {
                back.mountEntity(this);
            }
        }
        if (!this.worldObj.isRemote) {
            if (hurtTime() > 0) {
                this.dataWatcher.updateObject(HURT_TIME, hurtTime() - 1);
            }
            if (damage() > 0.0F) {
                this.dataWatcher.updateObject(DAMAGE, damage() - 1.0F);
            }
        }
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        super.onUpdate();
        tickLeash();
        if (simulated()) {
            this.lerpSteps = 0;
            if (!(this.riddenByEntity instanceof EntityPlayer)) {
                setPaddles(false, false);
            }
            floatBoat();
            control();
            double wantX = this.motionX, wantZ = this.motionZ;
            AxisAlignedBB before = this.boundingBox.copy();
            moveEntity(this.motionX, this.motionY, this.motionZ);
            if (this.worldObj.isRemote) {
                com.futureold.network.SignNet.moveVehicle(this, paddle(0), paddle(1));
                if (this.isCollidedHorizontally) {
                    logBump(before, wantX, wantZ);
                }
            }
        } else if (this.worldObj.isRemote) {
            lerp();
        }
        for (int i = 0; i < 2; i++) {
            if (paddle(i)) {
                float p = this.paddlePositions[i];
                if (!this.worldObj.isRemote && p % (float) (Math.PI * 2) <= (float) (Math.PI / 4)
                    && (p + (float) (Math.PI / 8)) % (float) (Math.PI * 2) >= (float) (Math.PI / 4)) {
                    paddleSound(i);
                }
                this.paddlePositions[i] = p + (float) (Math.PI / 8);
            }
        }
        findColumn();
        tickBubbleColumn();
        placeLocalDismount();
        liftStanders();
        if (!this.worldObj.isRemote) {
            @SuppressWarnings("unchecked")
            List<Entity> near = new ArrayList<>(
                this.worldObj.getEntitiesWithinAABBExcludingEntity(this, this.boundingBox.expand(0.2D, -0.01D, 0.2D)));
            boolean addNewPassengers = !(this.riddenByEntity instanceof EntityPlayer);
            for (Entity e : near) {
                if (e == this.riddenByEntity || e == backRider() || e instanceof EntityBoatSeat || !pushable(e)) {
                    continue;
                }
                if (addNewPassengers && passengerCount() < maxPassengers() && e.ridingEntity == null
                    && canPickUp(e) && !eyeInWater()) {
                    addPassenger(e);
                } else {
                    boatPush(e);
                }
            }
            // AgeableMob: one grown too big for it gets off
            for (Entity rider : new Entity[] { this.riddenByEntity, backRider() }) {
                if (rider instanceof net.minecraft.entity.EntityAgeable
                    && !((net.minecraft.entity.EntityAgeable) rider).isChild() && !hasEnoughSpaceFor(rider)) {
                    dismount(rider);
                }
            }
        }
    }

    /** Starts rocking over the top of a bubble column for 60 ticks. */
    private void findColumn() {
        if (this.worldObj.isRemote) {
            return;
        }
        AxisAlignedBB bb = this.boundingBox;
        for (int x = MathHelper.floor_double(bb.minX); x <= MathHelper.floor_double(bb.maxX - 1.0E-6D); x++) {
            for (int y = MathHelper.floor_double(bb.minY); y <= MathHelper.floor_double(bb.maxY - 1.0E-6D); y++) {
                for (int z = MathHelper.floor_double(bb.minZ); z <= MathHelper.floor_double(bb.maxZ - 1.0E-6D); z++) {
                    if (!com.futureold.block.Water.isSource(this.worldObj, x, y, z)
                        || water(x, y + 1, z)) {
                        continue;
                    }
                    int c = com.futureold.block.WaterEvents.column(this.worldObj, x, y, z);
                    if (c == 0) {
                        continue;
                    }
                    this.aboveColumn = true;
                    this.columnDown = c < 0;
                    if (this.dataWatcher.getWatchableObjectInt(BUBBLE_TIME) == 0) {
                        this.dataWatcher.updateObject(BUBBLE_TIME, 60);
                    }
                    if (this.status != Status.UNDER_WATER && this.rand.nextInt(100) == 0) {
                        this.worldObj.playSoundAtEntity(
                            this,
                            FutureOld.MOD_ID + ":entity.generic.splash",
                            1.0F,
                            1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.4F);
                    }
                    return;
                }
            }
        }
    }

    /** After 60 ticks a bubble column drags the boat down over magma or throws it up over soul sand. */
    private void tickBubbleColumn() {
        int time = this.dataWatcher.getWatchableObjectInt(BUBBLE_TIME);
        if (this.worldObj.isRemote) {
            this.bubbleMultiplier = MathHelper
                .clamp_float(this.bubbleMultiplier + (time > 0 ? 0.05F : -0.1F), 0.0F, 1.0F);
            this.bubbleAngleO = this.bubbleAngle;
            this.bubbleAngle = 10.0F * (float) Math.sin(0.5D * this.worldObj.getTotalWorldTime())
                * this.bubbleMultiplier;
            return;
        }
        if (!this.aboveColumn) {
            this.dataWatcher.updateObject(BUBBLE_TIME, 0);
            return;
        }
        if (time > 0) {
            time--;
            this.dataWatcher.updateObject(BUBBLE_TIME, time);
            if (60 - time - 1 > 0 && time == 0) {
                if (this.columnDown) {
                    ejectPassengers();
                }
                this.worldObj.setEntityState(this, this.columnDown ? (byte) 71 : (byte) 72);
                handleBubbleColumnEffect(this.columnDown);
            }
        }
        this.aboveColumn = false;
    }

    /** handleEntityEvent 71 and 72: where the boat is moved (simulated), the column's drag or throw. */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 71 || id == 72) {
            handleBubbleColumnEffect(id == 71);
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** handleBubbleColumnEffect: down by 0.7, or up at 0.6 a tick (with a rider or not). */
    private void handleBubbleColumnEffect(boolean dragDown) {
        boolean simulates = this.worldObj.isRemote ? simulated() : !(this.riddenByEntity instanceof EntityPlayer);
        if (!simulates) {
            return;
        }
        if (dragDown) {
            this.motionY -= 0.7D;
        } else {
            this.motionY = 0.6D;
        }
    }

    private void paddleSound(int side) {
        String sound = this.status == Status.ON_LAND ? "entity.boat.paddle_land"
            : this.status == Status.IN_AIR || this.status == null ? null : "entity.boat.paddle_water";
        if (sound == null) {
            return;
        }
        double yaw = Math.toRadians(this.rotationYaw);
        double vx = -Math.sin(yaw);
        double vz = Math.cos(yaw);
        double dx = side == 1 ? -vz : vz;
        double dz = side == 1 ? vx : -vx;
        this.worldObj.playSoundEffect(
            this.posX + dx,
            this.posY,
            this.posZ + dz,
            FutureOld.MOD_ID + ":" + sound,
            1.0F,
            0.8F + 0.4F * this.rand.nextFloat());
    }

    /** 26.3's controlBoat, from the rider's keys (strafe: left +, forward: forward +). */
    private void control() {
        // getControllingPassenger: only a player in the front place steers (a mob's own walking does not)
        if (!(this.riddenByEntity instanceof EntityPlayer)) {
            return;
        }
        EntityLivingBase rider = (EntityLivingBase) this.riddenByEntity;
        boolean left = rider.moveStrafing > 0.0F;
        boolean right = rider.moveStrafing < 0.0F;
        boolean up = rider.moveForward > 0.0F;
        boolean down = rider.moveForward < 0.0F;
        float f = 0.0F;
        if (left) {
            this.deltaRotation -= 1.0F;
        }
        if (right) {
            this.deltaRotation += 1.0F;
        }
        if (right != left && !up && !down) {
            f += 0.005F;
        }
        this.rotationYaw += this.deltaRotation;
        if (up) {
            f += 0.04F;
        }
        if (down) {
            f -= 0.005F;
        }
        double yaw = Math.toRadians(this.rotationYaw);
        this.motionX += Math.sin(-yaw) * f;
        this.motionZ += Math.cos(yaw) * f;
        if (rider instanceof EntityPlayer) {
            setPaddles(right && !left || up, left && !right || up);
        }
    }

    /** 26.3's floatBoat: gravity, buoyancy and the friction of where it is. */
    private void floatBoat() {
        double gravity = -0.04D;
        double buoyancy = 0.0D;
        float momentum = 0.05F;
        if (this.previousStatus == Status.IN_AIR && this.status != Status.IN_AIR && this.status != Status.ON_LAND) {
            this.waterLevel = this.boundingBox.minY + this.height;
            setPosition(this.posX, waterLevelAbove() - this.height + 0.101D, this.posZ);
            this.motionY = 0.0D;
            this.status = Status.IN_WATER;
            return;
        }
        if (this.status == Status.IN_WATER) {
            buoyancy = (this.waterLevel - this.boundingBox.minY) / this.height;
            momentum = 0.9F;
        } else if (this.status == Status.UNDER_FLOWING_WATER) {
            gravity = -7.0E-4D;
            momentum = 0.9F;
        } else if (this.status == Status.UNDER_WATER) {
            buoyancy = 0.01D;
            momentum = 0.45F;
        } else if (this.status == Status.IN_AIR) {
            momentum = 0.9F;
        } else if (this.status == Status.ON_LAND) {
            momentum = this.landFriction;
            if (this.riddenByEntity instanceof EntityPlayer) {
                this.landFriction /= 2.0F;
            }
        }
        this.motionX *= momentum;
        this.motionZ *= momentum;
        this.deltaRotation *= momentum;
        this.motionY += gravity;
        if (buoyancy > 0.0D) {
            this.motionY += buoyancy * 0.06153846D;
            this.motionY *= 0.75D;
        }
    }

    private static boolean isWater(Block b) {
        return b.getMaterial() == Material.water;
    }

    /** Water in the cell as 26.3's fluid state: a water block, or a block holding water (coral, seagrass, kelp). */
    private boolean water(int x, int y, int z) {
        return com.futureold.block.Water.has(this.worldObj, x, y, z);
    }

    /** The water's level: a waterlogged block holds a source (8/9 of the cell). */
    private int waterMeta(int x, int y, int z) {
        return isWater(this.worldObj.getBlock(x, y, z)) ? this.worldObj.getBlockMetadata(x, y, z) : 0;
    }

    private float liquidHeight(int x, int y, int z) {
        return y + 1 - BlockLiquid.getLiquidHeightPercent(waterMeta(x, y, z));
    }

    private Status status() {
        Status under = underwater();
        if (under != null) {
            this.waterLevel = this.boundingBox.maxY;
            return under;
        }
        if (inWater()) {
            return Status.IN_WATER;
        }
        float glide = landGlide();
        if (glide > 0.0F) {
            this.landFriction = glide;
            return Status.ON_LAND;
        }
        return Status.IN_AIR;
    }

    private boolean inWater() {
        AxisAlignedBB bb = this.boundingBox;
        int x0 = MathHelper.floor_double(bb.minX);
        int x1 = MathHelper.ceiling_double_int(bb.maxX);
        int y0 = MathHelper.floor_double(bb.minY);
        int y1 = MathHelper.ceiling_double_int(bb.minY + 0.001D);
        int z0 = MathHelper.floor_double(bb.minZ);
        int z1 = MathHelper.ceiling_double_int(bb.maxZ);
        boolean in = false;
        this.waterLevel = -Double.MAX_VALUE;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (water(x, y, z)) {
                        float h = liquidHeight(x, y, z);
                        this.waterLevel = Math.max(h, this.waterLevel);
                        in |= bb.minY < h;
                    }
                }
            }
        }
        return in;
    }

    private Status underwater() {
        AxisAlignedBB bb = this.boundingBox;
        double top = bb.maxY + 0.001D;
        int x0 = MathHelper.floor_double(bb.minX);
        int x1 = MathHelper.ceiling_double_int(bb.maxX);
        int y0 = MathHelper.floor_double(bb.maxY);
        int y1 = MathHelper.ceiling_double_int(top);
        int z0 = MathHelper.floor_double(bb.minZ);
        int z1 = MathHelper.ceiling_double_int(bb.maxZ);
        boolean under = false;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    if (water(x, y, z) && top < liquidHeight(x, y, z)) {
                        if (waterMeta(x, y, z) != 0) {
                            return Status.UNDER_FLOWING_WATER;
                        }
                        under = true;
                    }
                }
            }
        }
        return under ? Status.UNDER_WATER : null;
    }

    /** 26.3's getGroundFriction: the mean slipperiness of the blocks it touches from above. */
    private float landGlide() {
        AxisAlignedBB bb = this.boundingBox;
        AxisAlignedBB below = AxisAlignedBB
            .getBoundingBox(bb.minX, bb.minY - 0.001D, bb.minZ, bb.maxX, bb.minY, bb.maxZ);
        int x0 = MathHelper.floor_double(below.minX) - 1;
        int x1 = MathHelper.ceiling_double_int(below.maxX) + 1;
        int y0 = MathHelper.floor_double(below.minY) - 1;
        int y1 = MathHelper.ceiling_double_int(below.maxY) + 1;
        int z0 = MathHelper.floor_double(below.minZ) - 1;
        int z1 = MathHelper.ceiling_double_int(below.maxZ) + 1;
        float sum = 0.0F;
        int n = 0;
        List<AxisAlignedBB> boxes = new ArrayList<>();
        for (int x = x0; x < x1; x++) {
            for (int z = z0; z < z1; z++) {
                int edges = (x != x0 && x != x1 - 1 ? 0 : 1) + (z != z0 && z != z1 - 1 ? 0 : 1);
                if (edges == 2) {
                    continue;
                }
                for (int y = y0; y < y1; y++) {
                    if (edges > 0 && (y == y0 || y == y1 - 1)) {
                        continue;
                    }
                    Block b = this.worldObj.getBlock(x, y, z);
                    b.addCollisionBoxesToList(this.worldObj, x, y, z, below, boxes, this);
                    if (!boxes.isEmpty()) {
                        sum += b.slipperiness;
                        n++;
                    }
                    boxes.clear();
                }
            }
        }
        return n == 0 ? 0.0F : sum / n;
    }

    private double waterLevelAbove() {
        AxisAlignedBB bb = this.boundingBox;
        int x0 = MathHelper.floor_double(bb.minX);
        int x1 = MathHelper.ceiling_double_int(bb.maxX);
        int y = MathHelper.floor_double(bb.maxY);
        int z0 = MathHelper.floor_double(bb.minZ);
        int z1 = MathHelper.ceiling_double_int(bb.maxZ);
        while (true) {
            float level = 0.0F;
            boolean any = false;
            for (int x = x0; x < x1; x++) {
                for (int z = z0; z < z1; z++) {
                    if (isWater(this.worldObj.getBlock(x, y, z))) {
                        level = Math.max(
                            level,
                            1 - BlockLiquid.getLiquidHeightPercent(this.worldObj.getBlockMetadata(x, y, z)));
                        any = true;
                    }
                    if (level >= 1.0F) {
                        break;
                    }
                }
            }
            if (!any || level < 1.0F) {
                return y + level;
            }
            y++;
        }
    }

    // ------------------------------------------------------------------ the server's position on other clients

    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int steps) {
        if (simulated()) {
            double dx = x - this.posX;
            double dy = y - this.posY;
            double dz = z - this.posZ;
            // The rider's client moves the boat (the server takes its moves); it follows the server only when sent back
            if (dx * dx + dy * dy + dz * dz <= 100.0D) {
                return;
            }
        }
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpYaw = yaw;
        this.lerpSteps = 10;
    }

    @Override
    public void setVelocity(double x, double y, double z) {
        if (!simulated()) {
            this.motionX = x;
            this.motionY = y;
            this.motionZ = z;
        }
    }

    private void lerp() {
        if (this.lerpSteps <= 0) {
            return;
        }
        double x = this.posX + (this.lerpX - this.posX) / this.lerpSteps;
        double y = this.posY + (this.lerpY - this.posY) / this.lerpSteps;
        double z = this.posZ + (this.lerpZ - this.posZ) / this.lerpSteps;
        double dyaw = MathHelper.wrapAngleTo180_double(this.lerpYaw - this.rotationYaw);
        this.rotationYaw = (float) (this.rotationYaw + dyaw / this.lerpSteps);
        this.lerpSteps--;
        setPosition(x, y, z);
        setRotation(this.rotationYaw, this.rotationPitch);
    }

    // ------------------------------------------------------------------ the lead

    /** What holds its lead (server); a saved holder not found yet is none. */
    private Entity leashHolder;
    /** A saved holder to find again: its UUID, or the fence of its knot (server). */
    private long[] leashUuid;
    private int[] leashKnot;
    private double angularMomentum;

    /** What holds its lead, or null (the server's, or the client's by its entity id). */
    public Entity leashHolder() {
        if (!this.worldObj.isRemote) {
            return this.leashHolder;
        }
        int id = this.dataWatcher.getWatchableObjectInt(LEASH_HOLDER);
        return id == 0 ? null : this.worldObj.getEntityByID(id);
    }

    /** setLeashedTo (server). */
    public void setLeashHolder(Entity holder) {
        if (this.worldObj.isRemote || holder == this) {
            return;
        }
        this.leashHolder = holder;
        this.leashUuid = null;
        this.leashKnot = null;
        this.dataWatcher.updateObject(LEASH_HOLDER, holder.getEntityId());
    }

    /** dropLeash (with the lead) or removeLeash (server). */
    public void dropLeash(boolean dropLead) {
        if (this.worldObj.isRemote || this.leashHolder == null) {
            return;
        }
        this.leashHolder = null;
        this.dataWatcher.updateObject(LEASH_HOLDER, 0);
        if (dropLead) {
            entityDropItem(new ItemStack(Items.lead), 0.0F);
        }
    }

    @Override
    public double leashElasticDistance() {
        return 6.0D;
    }

    @Override
    public double leashSnapDistance() {
        return leashSnapDistanceTo(leashHolder());
    }

    /** Lead snaps at 12, or at 16 when held by a happy ghast. */
    public double leashSnapDistanceTo(Entity holder) {
        return holder instanceof EntityHappyGhast ? ((EntityHappyGhast) holder).leashSnapDistance() : 12.0D;
    }

    /** onElasticLeashPull: checkFallDistanceAccumulation (a boat keeps no fall). */
    @Override
    public void onElasticLeashPull() {}

    /** whenLeashedTo: notifyLeashHolder. */
    @Override
    public void whenLeashedTo(Entity holder) {
        if (holder instanceof EntityHappyGhast) {
            ((EntityHappyGhast) holder).notifyLeashHolder(this);
        }
    }

    @Override
    public double angularMomentum() {
        return this.angularMomentum;
    }

    @Override
    public void setAngularMomentum(double m) {
        this.angularMomentum = m;
    }

    /** Lead tick: finds a saved holder, drops when the holder is gone, snaps past its distance, pulls the boat. */
    private void tickLeash() {
        if (!this.worldObj.isRemote) {
            restoreLeash();
            if (this.leashHolder != null && (this.leashHolder.isDead || this.leashHolder.worldObj != this.worldObj)) {
                dropLeash(
                    this.worldObj.getGameRules()
                        .getGameRuleBooleanValue("doEntityDrops"));
            }
        }
        Entity holder = leashHolder();
        if (holder == null || holder.worldObj != this.worldObj) {
            return;
        }
        double distanceTo = Leashes.leashDistanceTo(this, holder);
        if (!this.worldObj.isRemote) {
            whenLeashedTo(holder);
            if (distanceTo > leashSnapDistance() && !(this.riddenByEntity instanceof EntityPlayer)) {
                this.worldObj.playSoundEffect(
                    holder.posX,
                    holder.posY,
                    holder.posZ,
                    FutureOld.MOD_ID + ":item.lead.break",
                    1.0F,
                    1.0F);
                dropLeash(true);
                return;
            }
        }
        if (!simulated()) {
            return;
        }
        if (distanceTo > leashElasticDistance() - holder.width - this.width
            && Leashes.checkElasticInteractions(this, this, holder)) {
            onElasticLeashPull();
        }
        this.rotationYaw = (float) (this.rotationYaw - this.angularMomentum);
        this.angularMomentum *= Leashes.angularFriction(this);
    }

    /** restoreLeashFromSave: the holder by its UUID, or the fence's knot (made if none). */
    private void restoreLeash() {
        if (this.leashKnot != null) {
            int[] p = this.leashKnot;
            net.minecraft.entity.EntityLeashKnot knot = net.minecraft.entity.EntityLeashKnot
                .getKnotForBlock(this.worldObj, p[0], p[1], p[2]);
            setLeashHolder(
                knot != null ? knot
                    : net.minecraft.entity.EntityLeashKnot.func_110129_a(this.worldObj, p[0], p[1], p[2]));
            return;
        }
        if (this.leashUuid == null) {
            return;
        }
        for (Object o : this.worldObj.loadedEntityList) {
            Entity e = (Entity) o;
            if (e.getUniqueID()
                .getMostSignificantBits() == this.leashUuid[0]
                && e.getUniqueID()
                    .getLeastSignificantBits() == this.leashUuid[1]) {
                setLeashHolder(e);
                return;
            }
        }
        if (this.ticksExisted > 100) {
            entityDropItem(new ItemStack(Items.lead), 0.0F);
            this.leashUuid = null;
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setString("Type", TYPES[this.type]);
        tag.setBoolean("Chest", this.chest);
        if (this.chest) {
            NBTTagList list = new NBTTagList();
            for (int i = 0; i < this.items.length; i++) {
                if (this.items[i] != null) {
                    NBTTagCompound c = new NBTTagCompound();
                    c.setByte("Slot", (byte) i);
                    this.items[i].writeToNBT(c);
                    list.appendTag(c);
                }
            }
            tag.setTag("Items", list);
        }
        // Leashable's leash: its holder's UUID, or the fence of its knot
        Entity holder = this.leashHolder;
        NBTTagCompound leash = null;
        if (holder instanceof net.minecraft.entity.EntityLeashKnot) {
            net.minecraft.entity.EntityLeashKnot k = (net.minecraft.entity.EntityLeashKnot) holder;
            leash = knotTag(new int[] { k.field_146063_b, k.field_146064_c, k.field_146062_d });
        } else if (holder != null) {
            leash = uuidTag(
                holder.getUniqueID()
                    .getMostSignificantBits(),
                holder.getUniqueID()
                    .getLeastSignificantBits());
        } else if (this.leashUuid != null) {
            leash = uuidTag(this.leashUuid[0], this.leashUuid[1]);
        } else if (this.leashKnot != null) {
            leash = knotTag(this.leashKnot);
        }
        if (leash != null) {
            tag.setTag("Leash", leash);
        }
    }

    private static NBTTagCompound uuidTag(long most, long least) {
        NBTTagCompound t = new NBTTagCompound();
        t.setLong("UUIDMost", most);
        t.setLong("UUIDLeast", least);
        return t;
    }

    private static NBTTagCompound knotTag(int[] p) {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("X", p[0]);
        t.setInteger("Y", p[1]);
        t.setInteger("Z", p[2]);
        return t;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        String t = tag.getString("Type");
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i].equals(t)) {
                this.type = i;
            }
        }
        this.chest = tag.getBoolean("Chest");
        if (tag.hasKey("Leash", 10)) {
            NBTTagCompound leash = tag.getCompoundTag("Leash");
            if (leash.hasKey("UUIDMost", 4)) {
                this.leashUuid = new long[] { leash.getLong("UUIDMost"), leash.getLong("UUIDLeast") };
            } else {
                this.leashKnot = new int[] { leash.getInteger("X"), leash.getInteger("Y"), leash.getInteger("Z") };
            }
        }
        NBTTagList list = tag.getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound c = list.getCompoundTagAt(i);
            int slot = c.getByte("Slot") & 255;
            if (slot < this.items.length) {
                this.items[slot] = ItemStack.loadItemStackFromNBT(c);
            }
        }
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeByte(this.type);
        buf.writeBoolean(this.chest);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.type = buf.readByte();
        this.chest = buf.readBoolean();
    }

    /** Lit at the top of the hull, not inside the darker water block. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        int x = MathHelper.floor_double(this.posX);
        int z = MathHelper.floor_double(this.posZ);
        if (!this.worldObj.blockExists(x, MathHelper.floor_double(this.boundingBox.maxY), z)) {
            return 0;
        }
        return this.worldObj.getLightBrightnessForSkyBlocks(x, MathHelper.floor_double(this.boundingBox.maxY), z, 0);
    }

    @Override
    public float getBrightness(float partial) {
        int x = MathHelper.floor_double(this.posX);
        int z = MathHelper.floor_double(this.posZ);
        if (!this.worldObj.blockExists(x, MathHelper.floor_double(this.boundingBox.maxY), z)) {
            return 0.0F;
        }
        return this.worldObj.getLightBrightness(x, MathHelper.floor_double(this.boundingBox.maxY), z);
    }

    @Override
    public float getShadowSize() {
        return 0.0F;
    }

    // ------------------------------------------------------------------ the chest

    @Override
    public int getSizeInventory() {
        return this.chest ? this.items.length : 0;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return this.items[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack s = this.items[slot];
        if (s == null) {
            return null;
        }
        if (s.stackSize <= count) {
            this.items[slot] = null;
            return s;
        }
        return s.splitStack(count);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack s = this.items[slot];
        this.items[slot] = null;
        return s;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        this.items[slot] = stack;
    }

    @Override
    public String getInventoryName() {
        ItemStack item = itemOf(this.type, this.chest);
        return item == null ? "container.chest" : item.getDisplayName();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return true;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {}

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return !this.isDead && player.getDistanceSqToEntity(this) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

}
