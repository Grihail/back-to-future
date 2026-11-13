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

/**
 * 26.3's leads (Leashable, Entity.interact) beyond 1.7.10's, all entities':
 * <ul>
 * <li>a sneaking player's click on a mob that may be leashed (alive, not a baby) ties to it the mobs leashed to the
 * player within 32 that may be (within their snap distance), with the lead's tied sound;</li>
 * <li>shears on an entity cut every lead to and from it (dropping them, the shears' snip) before anything else;</li>
 * <li>the elastic lead ({@link Elastic}, the happy ghast's): pulled back by a spring past its elastic distance less both
 * widths, broken past its snap distance (MixinEntityCreature puts it in place of 1.7.10's pull).</li>
 * </ul>
 * Other mobs keep 1.7.10's lead (pulled past 6, broken past 10).
 */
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

    /** supportQuadLeash: the horses and camels (AbstractHorse; not the llamas), the sniffer. */
    public static boolean supportQuadLeash(Entity e) {
        return e instanceof EntityHorse || e instanceof EntityCamel || e instanceof EntitySniffer;
    }

    /**
     * canBeLeashed: 1.7.10's allowLeashing, which is false for one already leashed; such a one by 26.3's rule (not a
     * monster).
     */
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
            if (anyLeashed) {
                Vibrations.emit(target.worldObj, target.posX, target.posY, target.posZ, 4, player);
                target.playSound(FutureOld.MOD_ID + ":item.lead.tied", 1.0F, 1.0F);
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

    /** dropAllLeashConnections: the leads of what it holds and its own dropped (the server); whether there were. */
    static boolean dropAllLeashConnections(Entity e, EntityPlayer player) {
        List<EntityLiving> leashables = leashableInArea(e, l -> l.getLeashed() && l.getLeashedToEntity() == e);
        boolean dropped = !leashables.isEmpty();
        boolean own = e instanceof EntityLiving && ((EntityLiving) e).getLeashed();
        if (!dropped && !own) {
            return false;
        }
        if (!e.worldObj.isRemote) {
            if (own) {
                ((EntityLiving) e).clearLeashed(true, true);
            }
            for (EntityLiving l : leashables) {
                l.clearLeashed(true, true);
            }
            Vibrations.emit(e.worldObj, e.posX, e.posY, e.posZ, 6, player);
        }
        return true;
    }

    // ------------------------------------------------------------------ the elastic lead

    /** Leashable's ENTITY_ATTACHMENT_POINT and LEASHER_ATTACHMENT_POINT, of the boxes' sizes. */
    private static final double[] ENTITY_ATTACHMENT_POINT = { 0.0D, 0.5D, 0.5D };
    private static final double[] LEASHER_ATTACHMENT_POINT = { 0.0D, 0.5D, 0.0D };

    /**
     * Leashable.tickLeash of an elastic one (after 1.7.10's own, which keeps or drops a lead whose holder is gone):
     * past its snap distance the lead breaks (its sound at the holder); past its elastic distance less both widths the
     * spring pulls it (and turns it); its turn slows.
     */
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

    private static float angularFriction(EntityLiving e) {
        if (e.onGround) {
            net.minecraft.block.Block below = e.worldObj.getBlock(
                MathHelper.floor_double(e.posX),
                MathHelper.floor_double(e.boundingBox.minY - 0.5000001D),
                MathHelper.floor_double(e.posZ));
            return below.slipperiness * 0.91F;
        }
        return e.isInWater() || e.handleLavaMovement() ? 0.8F : 0.91F;
    }

    /** getKnownMovement: a player's by its moves (the client moves it), others' their motion; a knot none. */
    private static double[] knownMovement(Entity e) {
        if (e instanceof EntityLeashKnot) {
            return new double[3];
        }
        if (e instanceof EntityPlayer) {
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

    /** checkElasticInteractions of one connection: the damped spring's force and torque added to its motion and turn. */
    private static boolean checkElasticInteractions(EntityLiving entity, Elastic elastic, Entity holder) {
        double slack = elastic.leashElasticDistance();
        double[] currentMovement = knownMovement(entity);
        double entityYRot = entity.rotationYaw * Math.PI / 180.0D;
        double leasherYRot = holder.rotationYaw * Math.PI / 180.0D;
        double[] lever = yRot(
            ENTITY_ATTACHMENT_POINT[0] * entity.width,
            ENTITY_ATTACHMENT_POINT[1] * entity.height,
            ENTITY_ATTACHMENT_POINT[2] * entity.width,
            -entityYRot);
        double ex = entity.posX + lever[0];
        double ey = entity.boundingBox.minY + lever[1];
        double ez = entity.posZ + lever[2];
        double[] h = yRot(
            LEASHER_ATTACHMENT_POINT[0] * holder.width,
            LEASHER_ATTACHMENT_POINT[1] * holder.height,
            LEASHER_ATTACHMENT_POINT[2] * holder.width,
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
            return false;
        }
        double k = distance < 1.0E-4D ? 0.0D : (distance - slack) / distance;
        dx *= k;
        dy *= k;
        dz *= k;
        double torque = lever[2] * dx - lever[0] * dz;
        if (currentMovement[0] * dx + currentMovement[1] * dy + currentMovement[2] * dz >= 0.0D) {
            dx *= 0.3F;
            dy *= 0.3F;
            dz *= 0.3F;
        }
        elastic.setAngularMomentum(elastic.angularMomentum() + 10.0D * torque);
        double[] holderMovement = knownMovement(holder);
        entity.motionX += dx * 0.8D + (holderMovement[0] - currentMovement[0]) * 0.11D;
        entity.motionY += dy * 0.2D + (holderMovement[1] - currentMovement[1]) * 0.11D;
        entity.motionZ += dz * 0.8D + (holderMovement[2] - currentMovement[2]) * 0.11D;
        return true;
    }

}
