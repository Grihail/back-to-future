package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Lead mechanics beyond 1.7.10's: tying leashed mobs to a mob, cutting with shears, elastic leads. */
public final class Leashes {

    /** Leashable's elastic lead, the mob's own distances. */
    public interface Elastic {

        /** leashElasticDistance (6). */
        double leashElasticDistance();

        /** leashSnapDistance (12). */
        double leashSnapDistance();

        /** onElasticLeashPull. */
        void onElasticLeashPull();

        /** whenLeashedTo (each tick). */
        void whenLeashedTo(Entity holder);

        /** LeashData.angularMomentum. */
        double angularMomentum();

        void setAngularMomentum(double m);
    }

    /** supportQuadLeash: the horses and camels (AbstractHorse; not the llamas), the sniffer, the boats. */
    public static boolean supportQuadLeash(Entity e) {
        return e instanceof EntityHorse || e instanceof EntityCamel || e instanceof EntitySniffer
            || e instanceof EntityModBoat;
    }

    /** supportQuadLeashAsHolder: the happy ghast. */
    public static boolean supportQuadLeashAsHolder(Entity e) {
        return e instanceof EntityHappyGhast;
    }

    /** Whether it can be leashed, allowing an already leashed non-monster. */
    static boolean canBeLeashed(EntityLiving e) {
        return e.getLeashed() ? !(e instanceof net.minecraft.entity.monster.IMob) : e.allowLeashing();
    }

    /** leashSnapDistance of a mob (12, or its own). */
    static double snapDistance(EntityLiving e) {
        return e instanceof Elastic ? ((Elastic) e).leashSnapDistance() : 12.0D;
    }

    /** leashDistanceTo: between the boxes' centers. */
    static double leashDistanceTo(Entity a, Entity b) {
        double dx = (a.boundingBox.minX + a.boundingBox.maxX - b.boundingBox.minX - b.boundingBox.maxX) / 2.0D;
        double dy = (a.boundingBox.minY + a.boundingBox.maxY - b.boundingBox.minY - b.boundingBox.maxY) / 2.0D;
        double dz = (a.boundingBox.minZ + a.boundingBox.maxZ - b.boundingBox.minZ - b.boundingBox.maxZ) / 2.0D;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Leashable.leashableInArea: the mobs in the 32 about the entity's center that the test takes. */
    static List<EntityLiving> leashableInArea(Entity e, java.util.function.Predicate<EntityLiving> test) {
        double cx = (e.boundingBox.minX + e.boundingBox.maxX) / 2.0D;
        double cy = (e.boundingBox.minY + e.boundingBox.maxY) / 2.0D;
        double cz = (e.boundingBox.minZ + e.boundingBox.maxZ) / 2.0D;
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(cx - 16.0D, cy - 16.0D, cz - 16.0D, cx + 16.0D, cy + 16.0D,
            cz + 16.0D);
        List<EntityLiving> out = new ArrayList<>();
        for (Object o : e.worldObj.getEntitiesWithinAABB(EntityLiving.class, area)) {
            if (test.test((EntityLiving) o)) {
                out.add((EntityLiving) o);
            }
        }
        return out;
    }

    @SubscribeEvent
    public void onInteract(EntityInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        Entity target = event.target;
        // Entity.interact: the player's leashed mobs tied to the mob
        if (!target.worldObj.isRemote && player.isSneaking() && target instanceof EntityLiving
            && canBeLeashed((EntityLiving) target)
            && target.isEntityAlive()
            && !((EntityLivingBase) target).isChild()) {
            boolean anyLeashed = false;
            for (EntityLiving mob : leashableInArea(target, l -> l.getLeashedToEntity() == player)) {
                // canHaveALeashAttachedTo
                if (mob != target && leashDistanceTo(mob, target) <= snapDistance(mob) && canBeLeashed(mob)) {
                    mob.setLeashedToEntity(target, true);
                    anyLeashed = true;
                }
            }
            // AbstractBoat is Leashable: the player's boats as well
            for (EntityModBoat boat : leashedBoats(target, player)) {
                if (leashDistanceTo(boat, target) <= boat.leashSnapDistanceTo(target)) {
                    boat.setLeashHolder(target);
                    anyLeashed = true;
                }
            }
            if (anyLeashed) {
                Vibrations.emit(target.worldObj, target.posX, target.posY, target.posZ, 4, player);
                target.playSound(FutureOld.MOD_ID + ":item.lead.tied", 1.0F, 1.0F);
                event.setCanceled(true);
                return;
            }
        }
        // Not 26.3: sneak-clicking a boat ties the happy ghast the player leads to it
        if (!target.worldObj.isRemote && player.isSneaking() && target instanceof EntityModBoat
            && !(((EntityModBoat) target).leashHolder() instanceof EntityPlayer)) {
            EntityModBoat boat = (EntityModBoat) target;
            EntityLiving ghast = null;
            double best = Double.MAX_VALUE;
            for (EntityLiving mob : leashableInArea(boat,
                l -> l.getLeashedToEntity() == player && supportQuadLeashAsHolder(l) && l.isEntityAlive()
                    && !l.isChild())) {
                double d = leashDistanceTo(boat, mob);
                if (d <= boat.leashSnapDistanceTo(mob) && d < best && boat.leashHolder() != mob) {
                    best = d;
                    ghast = mob;
                }
            }
            if (ghast != null) {
                if (boat.leashHolder() != null) {
                    boat.dropLeash(true);
                }
                ghast.clearLeashed(true, false);
                boat.setLeashHolder(ghast);
                Vibrations.emit(boat.worldObj, boat.posX, boat.posY, boat.posZ, 4, player);
                boat.playSound(FutureOld.MOD_ID + ":item.lead.tied", 1.0F, 1.0F);
                event.setCanceled(true);
                return;
            }
        }
        // shearOffAllLeashConnections
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() == Items.shears && dropAllLeashConnections(target, player)) {
            if (!target.worldObj.isRemote) {
                held.damageItem(1, player);
                target.worldObj.playSoundEffect(
                    MathHelper.floor_double(target.posX) + 0.5D,
                    MathHelper.floor_double(target.posY) + 0.5D,
                    MathHelper.floor_double(target.posZ) + 0.5D,
                    FutureOld.MOD_ID + ":item.shears.snip",
                    1.0F,
                    1.0F);
            }
            event.setCanceled(true);
        }
    }

    /** The boats in the 32 about the entity's center (leashableInArea) leashed to a holder. */
    static List<EntityModBoat> leashedBoats(Entity e, Entity holder) {
        double cx = (e.boundingBox.minX + e.boundingBox.maxX) / 2.0D;
        double cy = (e.boundingBox.minY + e.boundingBox.maxY) / 2.0D;
        double cz = (e.boundingBox.minZ + e.boundingBox.maxZ) / 2.0D;
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(cx - 16.0D, cy - 16.0D, cz - 16.0D, cx + 16.0D, cy + 16.0D,
            cz + 16.0D);
        List<EntityModBoat> out = new ArrayList<>();
        for (Object o : e.worldObj.getEntitiesWithinAABB(EntityModBoat.class, area)) {
            EntityModBoat boat = (EntityModBoat) o;
            if (boat != e && boat.leashHolder() == holder) {
                out.add(boat);
            }
        }
        return out;
    }

    /** dropAllLeashConnections: the leads of what it holds and its own dropped (the server); whether there were. */
    static boolean dropAllLeashConnections(Entity e, EntityPlayer player) {
        List<EntityLiving> leashables = leashableInArea(e, l -> l.getLeashed() && l.getLeashedToEntity() == e);
        List<EntityModBoat> boats = leashedBoats(e, e);
        boolean dropped = !leashables.isEmpty() || !boats.isEmpty();
        boolean own = e instanceof EntityLiving && ((EntityLiving) e).getLeashed()
            || e instanceof EntityModBoat && ((EntityModBoat) e).leashHolder() != null;
        if (!dropped && !own) {
            return false;
        }
        if (!e.worldObj.isRemote) {
            if (own && e instanceof EntityModBoat) {
                ((EntityModBoat) e).dropLeash(true);
            } else if (own) {
                ((EntityLiving) e).clearLeashed(true, true);
            }
            for (EntityLiving l : leashables) {
                l.clearLeashed(true, true);
            }
            for (EntityModBoat boat : boats) {
                boat.dropLeash(true);
            }
            Vibrations.emit(e.worldObj, e.posX, e.posY, e.posZ, 6, player);
        }
        return true;
    }

    // ------------------------------------------------------------------ the elastic lead

    /** Leashable's ENTITY_ATTACHMENT_POINT and LEASHER_ATTACHMENT_POINT, of the boxes' sizes. */
    private static final double[] ENTITY_ATTACHMENT_POINT = { 0.0D, 0.5D, 0.5D };
    private static final double[] LEASHER_ATTACHMENT_POINT = { 0.0D, 0.5D, 0.0D };

    /** Elastic lead tick: breaks past snap distance, a spring pulls it past elastic distance. */
    public static void tickElastic(EntityLiving entity) {
        Elastic elastic = (Elastic) entity;
        Entity holder = entity.getLeashedToEntity();
        if (entity.worldObj.isRemote || !entity.getLeashed() || holder == null || holder.worldObj != entity.worldObj) {
            return;
        }
        double distanceTo = leashDistanceTo(entity, holder);
        elastic.whenLeashedTo(holder);
        if (holder instanceof EntityHappyGhast) {
            ((EntityHappyGhast) holder).notifyLeashHolder(entity);
        }
        if (distanceTo > elastic.leashSnapDistance()) {
            entity.worldObj
                .playSoundEffect(holder.posX, holder.posY, holder.posZ, FutureOld.MOD_ID + ":item.lead.break", 1.0F,
                    1.0F);
            entity.clearLeashed(true, true);
        } else if (distanceTo > elastic.leashElasticDistance() - holder.width - entity.width
            && checkElasticInteractions(entity, elastic, holder)) {
                elastic.onElasticLeashPull();
            }
        entity.rotationYaw = (float) (entity.rotationYaw - elastic.angularMomentum());
        elastic.setAngularMomentum(elastic.angularMomentum() * angularFriction(entity));
    }

    /** angularFriction. */
    static float angularFriction(Entity e) {
        if (e.onGround) {
            net.minecraft.block.Block below = e.worldObj.getBlock(
                MathHelper.floor_double(e.posX),
                MathHelper.floor_double(e.boundingBox.minY - 0.5000001D),
                MathHelper.floor_double(e.posZ));
            return below.slipperiness * 0.91F;
        }
        return e.isInWater() || e.handleLavaMovement() ? 0.8F : 0.91F;
    }

    /** Known movement of an entity, by its moves for players and remote entities, else its motion. */
    private static double[] knownMovement(Entity e) {
        if (e instanceof EntityLeashKnot) {
            return new double[3];
        }
        if (e instanceof EntityPlayer || e.worldObj.isRemote && !(e instanceof EntityModBoat)) {
            return new double[] { e.posX - e.prevPosX, e.posY - e.prevPosY, e.posZ - e.prevPosZ };
        }
        return new double[] { e.motionX, e.motionY, e.motionZ };
    }

    /** Vec3.yRot. */
    private static double[] yRot(double x, double y, double z, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new double[] { x * cos + z * sin, y, z * cos - x * sin };
    }

    /** Leashable's SHARED_QUAD_ATTACHMENT_POINTS, of the boxes' sizes. */
    private static final double[][] SHARED_QUAD_ATTACHMENT_POINTS = { { -0.5D, 0.5D, 0.5D }, { -0.5D, 0.5D, -0.5D },
        { 0.5D, 0.5D, -0.5D }, { 0.5D, 0.5D, 0.5D } };

    /** Applies the elastic lead's spring force and torque to the leashed entity. */
    static boolean checkElasticInteractions(Entity entity, Elastic elastic, Entity holder) {
        boolean quad = supportQuadLeashAsHolder(holder) && supportQuadLeash(entity);
        double[][] mine = quad ? SHARED_QUAD_ATTACHMENT_POINTS : new double[][] { ENTITY_ATTACHMENT_POINT };
        double[][] its = quad ? SHARED_QUAD_ATTACHMENT_POINTS : new double[][] { LEASHER_ATTACHMENT_POINT };
        double slack = elastic.leashElasticDistance();
        double[] currentMovement = knownMovement(entity);
        double entityYRot = entity.rotationYaw * Math.PI / 180.0D;
        double leasherYRot = holder.rotationYaw * Math.PI / 180.0D;
        double fx = 0.0D, fy = 0.0D, fz = 0.0D, torque = 0.0D;
        boolean any = false;
        for (int i = 0; i < mine.length; i++) {
            double[] lever = yRot(mine[i][0] * entity.width, mine[i][1] * entity.height, mine[i][2] * entity.width,
                -entityYRot);
            double ex = entity.posX + lever[0];
            double ey = entity.boundingBox.minY + lever[1];
            double ez = entity.posZ + lever[2];
            double[] h = yRot(its[i][0] * holder.width, its[i][1] * holder.height, its[i][2] * holder.width,
                -leasherYRot);
            double hx = holder.posX + h[0];
            double hy = holder.boundingBox.minY + h[1];
            double hz = holder.posZ + h[2];
            // computeDampenedSpringInteraction
            double dx = hx - ex;
            double dy = hy - ey;
            double dz = hz - ez;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < slack) {
                continue;
            }
            double k = distance < 1.0E-4D ? 0.0D : (distance - slack) / distance;
            dx *= k;
            dy *= k;
            dz *= k;
            torque += lever[2] * dx - lever[0] * dz;
            if (currentMovement[0] * dx + currentMovement[1] * dy + currentMovement[2] * dz >= 0.0D) {
                dx *= 0.3F;
                dy *= 0.3F;
                dz *= 0.3F;
            }
            fx += dx;
            fy += dy;
            fz += dz;
            any = true;
        }
        if (!any) {
            return false;
        }
        // Wrench.accumulate(...).scale(quad ? 0.25 : 1)
        double scale = quad ? 0.25D : 1.0D;
        elastic.setAngularMomentum(elastic.angularMomentum() + 10.0D * torque * scale);
        double[] holderMovement = knownMovement(holder);
        entity.motionX += fx * scale * 0.8D + (holderMovement[0] - currentMovement[0]) * 0.11D;
        entity.motionY += fy * scale * 0.2D + (holderMovement[1] - currentMovement[1]) * 0.11D;
        entity.motionZ += fz * scale * 0.8D + (holderMovement[2] - currentMovement[2]) * 0.11D;
        return true;
    }

}
