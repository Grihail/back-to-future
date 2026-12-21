package com.futureold.entity;

import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Reference to a living entity by UUID, looked up again at most once a second. */
public final class EntityReference {

    private static final int RETRY_TICKS = 20;

    private final UUID id;
    private EntityLivingBase entity;
    private long nextLookup;

    private EntityReference(UUID id, EntityLivingBase entity) {
        this.id = id;
        this.entity = entity;
    }

    /** EntityReference.of: none for none. */
    public static EntityReference of(EntityLivingBase entity) {
        return entity == null ? null : new EntityReference(entity.getUniqueID(), entity);
    }

    /** EntityReference.of(UUID): one by its UUID alone (found when asked for). */
    public static EntityReference of(UUID id) {
        return id == null ? null : new EntityReference(id, null);
    }

    public UUID id() {
        return this.id;
    }

    /** EntityReference.getLivingEntity: the entity while it is in the world, else none. */
    public static EntityLivingBase get(EntityReference ref, World world) {
        return ref == null ? null : ref.resolve(world);
    }

    private EntityLivingBase resolve(World world) {
        if (this.entity != null && !this.entity.isDead && this.entity.worldObj == world) {
            return this.entity;
        }
        this.entity = null;
        if (world.isRemote || world.getTotalWorldTime() < this.nextLookup) {
            return null;
        }
        for (Object o : world.loadedEntityList) {
            if (o instanceof EntityLivingBase && !((Entity) o).isDead && this.id.equals(((Entity) o).getUniqueID())) {
                this.entity = (EntityLivingBase) o;
                return this.entity;
            }
        }
        this.nextLookup = world.getTotalWorldTime() + RETRY_TICKS;
        return null;
    }

    /** EntityReference.store: the UUID as four ints. */
    public static void store(EntityReference ref, NBTTagCompound tag, String key) {
        if (ref != null) {
            tag.setIntArray(key, EntityLlama.uuidToInts(ref.id));
        }
    }

    /** EntityReference.read. */
    public static EntityReference read(NBTTagCompound tag, String key) {
        int[] a = tag.getIntArray(key);
        return a.length == 4 ? new EntityReference(EntityLlama.uuidFromInts(a), null) : null;
    }
}
