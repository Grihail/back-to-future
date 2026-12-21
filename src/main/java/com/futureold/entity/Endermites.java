package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

/** Endermite hooks into vanilla: spawning from ender pearls and endermen hunting them. */
public final class Endermites {

    /** Enderman's follow range in 26.3 (createAttributes). */
    private static final double ENDERMAN_FOLLOW_RANGE = 64.0D;

    private Endermites() {}

    /** 5% chance to spawn an endermite where the pearl's thrower stood. */
    public static void fromPearl(World world, EntityLivingBase thrower, boolean spawnMonsters) {
        if (world.isRemote || !(thrower instanceof EntityPlayerMP)) {
            return;
        }
        if (world.rand.nextFloat() < 0.05F && spawnMonsters && world.difficultySetting != EnumDifficulty.PEACEFUL) {
            EntityEndermite endermite = new EntityEndermite(world);
            endermite.setLocationAndAngles(
                thrower.posX,
                thrower.posY,
                thrower.posZ,
                thrower.rotationYaw,
                thrower.rotationPitch);
            world.spawnEntityInWorld(endermite);
        }
    }

    /** The nearest visible endermite within 64 for an enderman with no player to attack. */
    public static EntityEndermite target(EntityEnderman enderman) {
        if (enderman.getRNG()
            .nextInt(10) != 0) {
            return null;
        }
        EntityEndermite best = null;
        double bestDist = -1.0D;
        double eyeY = enderman.posY + enderman.getEyeHeight();
        for (Object o : enderman.worldObj.getEntitiesWithinAABB(
            EntityEndermite.class,
            enderman.boundingBox.expand(ENDERMAN_FOLLOW_RANGE, ENDERMAN_FOLLOW_RANGE, ENDERMAN_FOLLOW_RANGE))) {
            EntityEndermite e = (EntityEndermite) o;
            if (!e.isEntityAlive() || e.getDistanceSqToEntity(enderman) > ENDERMAN_FOLLOW_RANGE * ENDERMAN_FOLLOW_RANGE
                || !enderman.canEntityBeSeen(e)) {
                continue;
            }
            double d = e.getDistanceSq(enderman.posX, eyeY, enderman.posZ);
            if (best == null || d < bestDist) {
                best = e;
                bestDist = d;
            }
        }
        return best;
    }
}
