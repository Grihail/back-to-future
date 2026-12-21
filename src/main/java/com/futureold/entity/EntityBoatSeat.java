package com.futureold.entity;

import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.EntityRegistry;

/** An invisible extra seat for a vehicle's second and later passengers; lives only while someone sits on it. */
public class EntityBoatSeat extends Entity {

    private static final int DATA_BOAT = 16;
    private static final int DATA_INDEX = 17;
    /** How long a loaded seat looks for its vehicle. */
    private static final int FIND_TICKS = 40;

    private Entity vehicle;
    private UUID boatId;
    private int looking;

    public EntityBoatSeat(World world) {
        super(world);
        setSize(0.1F, 0.1F);
        this.noClip = true;
        this.isImmuneToFire = true;
    }

    /** A seat of a vehicle (a {@link SeatVehicle}), its passenger's place the index. */
    EntityBoatSeat(Entity vehicle, int index) {
        this(vehicle.worldObj);
        this.vehicle = vehicle;
        this.boatId = vehicle.getUniqueID();
        this.dataWatcher.updateObject(DATA_BOAT, vehicle.getEntityId());
        setIndex(index);
        setPosition(vehicle.posX, vehicle.posY, vehicle.posZ);
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityBoatSeat.class, "boat_seat", 24, mod, 80, 3, true);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_BOAT, -1);
        this.dataWatcher.addObject(DATA_INDEX, 1);
    }

    /** Its passenger's place among the vehicle's passengers (1 and on). */
    public int index() {
        return this.dataWatcher.getWatchableObjectInt(DATA_INDEX);
    }

    void setIndex(int index) {
        if (index != index()) {
            this.dataWatcher.updateObject(DATA_INDEX, index);
        }
    }

    /** Its vehicle (the client knows it by its entity id), or null. */
    public Entity vehicle() {
        if (this.worldObj.isRemote) {
            Entity e = this.worldObj.getEntityByID(this.dataWatcher.getWatchableObjectInt(DATA_BOAT));
            return e instanceof SeatVehicle ? e : null;
        }
        return this.vehicle;
    }

    /** Its boat, if a boat's. */
    public EntityModBoat boat() {
        Entity v = vehicle();
        return v instanceof EntityModBoat ? (EntityModBoat) v : null;
    }

    private SeatVehicle seats() {
        return (SeatVehicle) vehicle();
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.worldObj.isRemote) {
            Entity v = vehicle();
            if (v != null) {
                ((SeatVehicle) v).placeSeat(this);
            }
            return;
        }
        if (this.vehicle == null && this.boatId != null) {
            for (Object o : this.worldObj.loadedEntityList) {
                if (o instanceof SeatVehicle && this.boatId.equals(((Entity) o).getUniqueID())) {
                    this.vehicle = (Entity) o;
                    this.dataWatcher.updateObject(DATA_BOAT, this.vehicle.getEntityId());
                    ((SeatVehicle) o).adoptSeat(this);
                    break;
                }
            }
            if (this.vehicle == null && ++this.looking > FIND_TICKS) {
                leave();
                return;
            }
        }
        if (this.vehicle == null) {
            if (this.boatId == null) {
                leave();
            }
            return;
        }
        if (this.vehicle.isDead || this.riddenByEntity == null || !seats().hasSeat(this)) {
            leave();
            return;
        }
        seats().placeSeat(this);
    }

    /** Its rider gets off (where its vehicle lets it), and it is gone. */
    private void leave() {
        if (this.riddenByEntity != null) {
            Entity rider = this.riddenByEntity;
            if (this.vehicle != null && !this.vehicle.isDead) {
                seats().dismount(rider);
            } else {
                rider.mountEntity(null);
            }
        }
        setDead();
    }

    /** Its rider is placed by its vehicle. */
    @Override
    public void updateRiderPosition() {
        Entity v = vehicle();
        if (v != null && this.riddenByEntity != null) {
            ((SeatVehicle) v).placeSeatRider(this, this.riddenByEntity);
        }
    }

    @Override
    public double getMountedYOffset() {
        Entity v = vehicle();
        return v == null ? 0.0D : ((SeatVehicle) v).seatMountedYOffset(this);
    }

    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (tag.hasKey("BoatMost")) {
            this.boatId = new UUID(tag.getLong("BoatMost"), tag.getLong("BoatLeast"));
        }
        if (tag.hasKey("Index")) {
            setIndex(tag.getInteger("Index"));
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (this.boatId != null) {
            tag.setLong("BoatMost", this.boatId.getMostSignificantBits());
            tag.setLong("BoatLeast", this.boatId.getLeastSignificantBits());
        }
        tag.setInteger("Index", index());
    }
}
