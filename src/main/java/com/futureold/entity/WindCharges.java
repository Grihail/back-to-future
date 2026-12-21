package com.futureold.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingFallEvent;

import com.futureold.FutureOld;
import com.futureold.block.BlockCandle;
import com.futureold.block.BlockModButton;
import com.futureold.block.Vibrations;
import com.futureold.compat.Height;
import com.futureold.item.VanillaEnchantments;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Wind charge burst: toggles doors and levers, pushes entities, breaks nothing. */
public final class WindCharges {

    /** SimpleExplosionDamageCalculator's resistance of an immune block. */
    private static final float IMMUNE_RESISTANCE = 3600000.0F;
    private static final String IMPACT = "current_explosion_impact_pos";
    private static final String GRACE = "current_impulse_context_reset_grace_time";

    /** Projectile.lastDeflectedBy of the projectiles that are not the mod's (1.7.10's have no field for it). */
    private static final Map<Entity, Entity> LAST_DEFLECTED_BY = new WeakHashMap<>();

    // ------------------------------------------------------------------ the burst

    /** Wind burst by a charge at a place. */
    public static void burst(EntityAbstractWindCharge charge, double x, double y, double z, float radius,
        Float knockbackMultiplier, boolean breeze) {
        burst(charge.worldObj, charge, charge.getOwner(), x, y, z, radius, knockbackMultiplier, breeze);
    }

    /** Wind burst with no source entity, pushing everyone including the user. */
    public static void burst(World world, double x, double y, double z, float radius, Float knockbackMultiplier) {
        burst(world, null, null, null, x, y, z, radius, knockbackMultiplier, false, true);
    }

    /** Wind burst when a mob's Wind Charged effect ends. */
    public static void burstOfMob(EntityLivingBase mob, double x, double y, double z, float radius) {
        burst(mob.worldObj, null, mob, mob, x, y, z, radius, null, true, true);
    }

    private static void burst(World world, EntityAbstractWindCharge charge, Entity owner, double x, double y,
        double z, float radius, Float knockbackMultiplier, boolean breeze) {
        burst(world, charge, charge, owner, x, y, z, radius, knockbackMultiplier, breeze, !breeze || world
            .getGameRules()
            .getGameRuleBooleanValue("mobGriefing"));
    }

    private static void burst(World world, EntityAbstractWindCharge charge, Entity source, Entity owner, double x,
        double y, double z, float radius, Float knockbackMultiplier, boolean breeze, boolean canTrigger) {
        if (world.isRemote) {
            return;
        }
        Vibrations.emit(world, x, y, z, 15, source);
        List<int[]> toBlow = calculateExplodedPositions(world, x, y, z, radius, source);
        Map<EntityPlayer, double[]> hitPlayers = hurtEntities(world, charge, source, owner, x, y, z, radius,
            knockbackMultiplier, breeze);
        Collections.shuffle(toBlow, new java.util.Random(world.rand.nextLong()));
        for (int[] p : toBlow) {
            onExplosionHit(world, p[0], p[1], p[2], canTrigger);
        }
        // isSmall: under a radius of 2 (a burst always works on blocks)
        boolean large = radius >= 2.0F;
        for (Object o : world.playerEntities) {
            EntityPlayerMP player = (EntityPlayerMP) o;
            if (player.getDistanceSq(x, y, z) < 4096.0D) {
                SignNet.sendWindBurst(player, x, y, z, large, breeze, hitPlayers.get(player));
            }
        }
    }

    /** ServerExplosion.calculateExplodedPositions: the blocks the rays reach (none is ever left out). */
    private static List<int[]> calculateExplodedPositions(World world, double cx, double cy, double cz, float radius,
        Entity source) {
        Set<Long> seen = new HashSet<>();
        List<int[]> toBlow = new ArrayList<>();
        for (int xx = 0; xx < 16; xx++) {
            for (int yy = 0; yy < 16; yy++) {
                for (int zz = 0; zz < 16; zz++) {
                    if (xx != 0 && xx != 15 && yy != 0 && yy != 15 && zz != 0 && zz != 15) {
                        continue;
                    }
                    double xd = xx / 15.0F * 2.0F - 1.0F;
                    double yd = yy / 15.0F * 2.0F - 1.0F;
                    double zd = zz / 15.0F * 2.0F - 1.0F;
                    double d = Math.sqrt(xd * xd + yd * yd + zd * zd);
                    xd /= d;
                    yd /= d;
                    zd /= d;
                    float remainingPower = radius * (0.7F + world.rand.nextFloat() * 0.6F);
                    double xp = cx;
                    double yp = cy;
                    double zp = cz;
                    while (remainingPower > 0.0F) {
                        int bx = MathHelper.floor_double(xp);
                        int by = MathHelper.floor_double(yp);
                        int bz = MathHelper.floor_double(zp);
                        if (Height.isOutside(world, by)) {
                            break;
                        }
                        Block block = world.getBlock(bx, by, bz);
                        if (block.getMaterial() != net.minecraft.block.material.Material.air) {
                            float resistance = block == Blocks.bedrock
                                || block instanceof com.futureold.block.BlockBarrier ? IMMUNE_RESISTANCE
                                : block.getExplosionResistance(source, world, bx, by, bz, cx, cy, cz);
                            remainingPower -= (resistance + 0.3F) * 0.3F;
                        }
                        if (remainingPower > 0.0F) {
                            long key = ((long) bx & 0x3FFFFFFL) << 38 | ((long) by & 0xFFFL) << 26 | (long) bz & 0x3FFFFFFL;
                            if (seen.add(key)) {
                                toBlow.add(new int[] { bx, by, bz });
                            }
                        }
                        xp += xd * 0.3F;
                        yp += yd * 0.3F;
                        zp += zd * 0.3F;
                        remainingPower -= 0.22500001F;
                    }
                }
            }
        }
        return toBlow;
    }

    /** ServerExplosion.hurtEntities without damage: the pushes, and the players' (for their clients). */
    private static Map<EntityPlayer, double[]> hurtEntities(World world, EntityAbstractWindCharge charge, Entity source,
        Entity owner, double cx, double cy, double cz, float radius, Float knockbackMultiplier, boolean breeze) {
        Map<EntityPlayer, double[]> hitPlayers = new HashMap<>();
        if (radius < 1.0E-5F) {
            return hitPlayers;
        }
        float doubleRadius = radius * 2.0F;
        int x0 = MathHelper.floor_double(cx - doubleRadius - 1.0D);
        int x1 = MathHelper.floor_double(cx + doubleRadius + 1.0D);
        int y0 = MathHelper.floor_double(cy - doubleRadius - 1.0D);
        int y1 = MathHelper.floor_double(cy + doubleRadius + 1.0D);
        int z0 = MathHelper.floor_double(cz - doubleRadius - 1.0D);
        int z1 = MathHelper.floor_double(cz + doubleRadius + 1.0D);
        List<?> entities = world
            .getEntitiesWithinAABBExcludingEntity(source, AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1));
        for (Object o : entities) {
            Entity entity = (Entity) o;
            if (ignoreExplosion(entity, owner, breeze)) {
                continue;
            }
            double dist = Math.sqrt(entity.getDistanceSq(cx, cy, cz)) / doubleRadius;
            if (dist > 1.0D) {
                continue;
            }
            double ox = entity.posX;
            double oy = entity instanceof EntityTNTPrimed ? entity.posY : entity.boundingBox.minY + entity.getEyeHeight();
            double oz = entity.posZ;
            double dx = ox - cx, dy = oy - cy, dz = oz - cz;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1.0E-4D) {
                dx = dy = dz = 0.0D;
            } else {
                dx /= len;
                dy /= len;
                dz /= len;
            }
            float multiplier = knockbackMultiplier(entity, knockbackMultiplier);
            float exposure = multiplier == 0.0F ? 0.0F : getSeenPercent(world, cx, cy, cz, entity);
            double resistance = entity instanceof EntityLivingBase
                ? VanillaEnchantments.explosionKnockbackResistance((EntityLivingBase) entity)
                : 0.0D;
            double power = (1.0D - dist) * exposure * multiplier * (1.0D - resistance);
            double kx = dx * power, ky = dy * power, kz = dz * power;
            if (entity instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) entity;
                if (!player.capabilities.isCreativeMode || !player.capabilities.isFlying) {
                    hitPlayers.put(player, new double[] { kx, ky, kz });
                }
            } else if (!(entity instanceof EntityAbstractWindCharge)) {
                // pushFromExplosion (a wind charge's push does nothing)
                entity.motionX += kx;
                entity.motionY += ky;
                entity.motionZ += kz;
                entity.velocityChanged = true;
                entity.isAirBorne = true;
            }
            // REDIRECTABLE_PROJECTILE: the burst's owner is theirs
            if (entity instanceof EntityFireball && owner instanceof EntityLivingBase) {
                ((EntityFireball) entity).shootingEntity = (EntityLivingBase) owner;
            } else if (entity instanceof EntityAbstractWindCharge) {
                ((EntityAbstractWindCharge) entity).setOwner(owner);
            } else if (entity instanceof EntityPlayerMP) {
                onExplosionHit((EntityPlayerMP) entity, charge);
            }
        }
        return hitPlayers;
    }

    /** Entities a wind burst does not push. */
    private static boolean ignoreExplosion(Entity e, Entity owner, boolean breeze) {
        if (e instanceof EntityItem || e instanceof EntityHanging
            || e instanceof EntityArmorStand
            || e instanceof EntityFenceRope) {
            return true;
        }
        if ((e instanceof EntityBoat || e instanceof EntityModBoat || e instanceof EntityMinecart)
            && owner instanceof net.minecraft.entity.EntityLiving
            && !e.worldObj.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
            return true;
        }
        return e instanceof EntityWarden && ((EntityWarden) e).isDiggingOrEmerging();
    }

    /** SimpleExplosionDamageCalculator.getKnockbackMultiplier: none for a flying player, else the charge's. */
    private static float knockbackMultiplier(Entity e, Float multiplier) {
        if (e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isFlying) {
            return 0.0F;
        }
        return multiplier != null ? multiplier : 1.0F;
    }

    /** ServerExplosion.getSeenPercent: of points across its box, those from which the middle is not hidden by blocks. */
    private static float getSeenPercent(World world, double cx, double cy, double cz, Entity entity) {
        AxisAlignedBB bb = entity.boundingBox;
        double xs = 1.0D / ((bb.maxX - bb.minX) * 2.0D + 1.0D);
        double ys = 1.0D / ((bb.maxY - bb.minY) * 2.0D + 1.0D);
        double zs = 1.0D / ((bb.maxZ - bb.minZ) * 2.0D + 1.0D);
        double xOffset = (1.0D - Math.floor(1.0D / xs) * xs) / 2.0D;
        double zOffset = (1.0D - Math.floor(1.0D / zs) * zs) / 2.0D;
        if (xs < 0.0D || ys < 0.0D || zs < 0.0D) {
            return 0.0F;
        }
        int hits = 0;
        int count = 0;
        for (double xx = 0.0D; xx <= 1.0D; xx += xs) {
            for (double yy = 0.0D; yy <= 1.0D; yy += ys) {
                for (double zz = 0.0D; zz <= 1.0D; zz += zs) {
                    double x = bb.minX + (bb.maxX - bb.minX) * xx;
                    double y = bb.minY + (bb.maxY - bb.minY) * yy;
                    double z = bb.minZ + (bb.maxZ - bb.minZ) * zz;
                    MovingObjectPosition hit = world.func_147447_a(
                        Vec3.createVectorHelper(x + xOffset, y, z + zOffset),
                        Vec3.createVectorHelper(cx, cy, cz),
                        false,
                        true,
                        false);
                    if (hit == null) {
                        hits++;
                    }
                    count++;
                }
            }
        }
        return (float) hits / count;
    }

    /** Wind burst on a block: puts out candles, presses buttons, pulls levers, rings bells, toggles unpowered doors. */
    private static void onExplosionHit(World world, int x, int y, int z, boolean canTrigger) {
        if (!canTrigger) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (BlockCandle.extinguishAt(world, x, y, z)) {
            return;
        }
        if (block instanceof com.futureold.block.BlockBell) {
            com.futureold.block.BlockBell.explosionHit(world, x, y, z);
        } else if (block instanceof BlockButton) {
            if ((meta & 8) == 0) {
                block.onBlockActivated(world, x, y, z, null, 0, 0.0F, 0.0F, 0.0F);
            }
        } else if (block instanceof BlockModButton) {
            if ((meta & 8) == 0) {
                block.onBlockActivated(world, x, y, z, null, 0, 0.0F, 0.0F, 0.0F);
            }
        } else if (block instanceof BlockLever) {
            block.onBlockActivated(world, x, y, z, null, 0, 0.0F, 0.0F, 0.0F);
        } else if (block instanceof BlockDoor) {
            // lower half, unpowered only; iron doors do nothing
            if ((meta & 8) == 0 && !world.isBlockIndirectlyGettingPowered(x, y, z)
                && !world.isBlockIndirectlyGettingPowered(x, y + 1, z)) {
                block.onBlockActivated(world, x, y, z, null, 0, 0.0F, 0.0F, 0.0F);
            }
        } else if (block instanceof BlockTrapDoor) {
            if (!world.isBlockIndirectlyGettingPowered(x, y, z)) {
                block.onBlockActivated(world, x, y, z, null, 0, 0.0F, 0.0F, 0.0F);
            }
        } else if (block instanceof BlockFenceGate) {
            // the gate keeps its powered bit (8, MixinBlockFenceGate); it turns no way, it only opens or closes
            if ((meta & 8) == 0) {
                world.setBlockMetadataWithNotify(x, y, z, meta ^ 4, 3);
                world.playAuxSFXAtEntity(null, 1003, x, y, z, 0);
            }
        }
    }

    // ------------------------------------------------------------------ the hit

    /** Wind charge damage source, with the owner as the attacker. */
    public static DamageSource damage(Entity charge, Entity owner) {
        return new EntityDamageSourceIndirect("mob", charge, owner) {

            @Override
            public float getHungerDamage() {
                return 0.1F;
            }

            @Override
            public boolean isDifficultyScaled() {
                return false;
            }
        }.setProjectile();
    }

    /** Difficulty scaling of wind charge damage from a non-player mob. */
    public static float scaled(Entity target, Entity owner, float damage) {
        if (!(target instanceof EntityPlayer) || !(owner instanceof EntityLivingBase) || owner instanceof EntityPlayer) {
            return damage;
        }
        EnumDifficulty difficulty = target.worldObj.difficultySetting;
        if (difficulty == EnumDifficulty.PEACEFUL) {
            return 0.0F;
        }
        if (difficulty == EnumDifficulty.EASY) {
            return Math.min(damage / 2.0F + 1.0F, damage);
        }
        return difficulty == EnumDifficulty.HARD ? damage * 3.0F / 2.0F : damage;
    }

    /** Hurts the target with a wind charge, keeping some mobs from getting angry at its owner. */
    public static boolean hurt(Entity target, Entity charge, Entity owner, float damage) {
        if (target instanceof EntityLivingBase && EntityTags.is(target, "no_anger_from_wind_charge")) {
            return NoAnger.hurt(target, damage(charge, owner), scaled(target, owner, damage));
        }
        return target.attackEntityFrom(damage(charge, owner), scaled(target, owner, damage));
    }

    // ------------------------------------------------------------------ turned back by a breeze

    /** Entity.deflection: a breeze (deflects_projectiles) turns back every projectile but wind charges. */
    public static boolean deflects(Entity target, Entity projectile) {
        return target != null && EntityTags.is(target, "deflects_projectiles")
            && !(projectile instanceof EntityAbstractWindCharge);
    }

    /** Turns a projectile back off an entity that deflects it; true if it deflected. */
    public static boolean deflected(Entity projectile, Entity target) {
        if (!deflects(target, projectile)) {
            return false;
        }
        if (!projectile.worldObj.isRemote && LAST_DEFLECTED_BY.get(projectile) != target) {
            LAST_DEFLECTED_BY.put(projectile, target);
            target.worldObj.playSoundAtEntity(target, FutureOld.MOD_ID + ":entity.breeze.deflect", 1.0F, 1.0F);
            reverse(projectile, projectile.worldObj.rand, 1.0D);
        }
        return true;
    }

    /** ProjectileDeflection.REVERSE: back at half the speed, turned 170 to 190 degrees. */
    public static void reverse(Entity projectile, java.util.Random random, double power) {
        float rotation = 170.0F + random.nextFloat() * 20.0F;
        projectile.motionX *= -power * 0.5D;
        projectile.motionY *= -power * 0.5D;
        projectile.motionZ *= -power * 0.5D;
        projectile.rotationYaw += rotation;
        projectile.prevRotationYaw += rotation;
        projectile.velocityChanged = true;
        if (projectile instanceof EntityFireball) {
            // a fireball's acceleration is its way too (AbstractHurtingProjectile: accelerationPower halved)
            EntityFireball f = (EntityFireball) projectile;
            f.accelerationX *= -0.5D;
            f.accelerationY *= -0.5D;
            f.accelerationZ *= -0.5D;
        }
    }

    // ------------------------------------------------------------------ a player's fall after its own burst

    /** A player's own wind charge starts ignoring fall damage above the impact spot. */
    private static void onExplosionHit(EntityPlayerMP player, EntityAbstractWindCharge charge) {
        com.futureold.advancement.AdvancementEvents.explosionHit(player, charge);
        if (charge instanceof EntityWindCharge) {
            ignoreFallFrom(player, player.posX, player.boundingBox.minY, player.posZ);
        } else {
            player.getEntityData()
                .setInteger(GRACE, 0);
        }
    }

    /** Ignores fall damage above the given spot, with 40 ticks of grace. */
    public static void ignoreFallFrom(EntityPlayer player, double x, double y, double z) {
        NBTTagCompound data = player.getEntityData();
        data.setInteger(GRACE, Math.max(data.getInteger(GRACE), 40));
        NBTTagCompound pos = new NBTTagCompound();
        pos.setDouble("x", x);
        pos.setDouble("y", y);
        pos.setDouble("z", z);
        data.setTag(IMPACT, pos);
    }

    /** currentImpulseImpactPos: x, y, z, or null when the player's falls are not being ignored. */
    public static double[] impactPos(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(IMPACT)) {
            return null;
        }
        NBTTagCompound pos = data.getCompoundTag(IMPACT);
        return new double[] { pos.getDouble("x"), pos.getDouble("y"), pos.getDouble("z") };
    }

    /** LivingEntity.resetCurrentImpulseContext. */
    public static void resetImpulse(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        data.setInteger(GRACE, 0);
        data.removeTag(IMPACT);
    }

    /** LivingEntity.tryResetCurrentImpulseContext: when the grace is over. */
    private static void tryResetImpulse(EntityPlayer player) {
        if (player.getEntityData()
            .getInteger(GRACE) == 0) {
            resetImpulse(player);
        }
    }

    /** Counts only the fall below the wind charge impact. */
    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (!(event.entityLiving instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.entityLiving;
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(IMPACT)) {
            return;
        }
        double effective = Math.min(event.distance, data.getCompoundTag(IMPACT)
            .getDouble("y") - player.boundingBox.minY);
        if (effective <= 0.0D) {
            resetImpulse(player);
        } else {
            tryResetImpulse(player);
        }
        event.distance = (float) Math.max(0.0D, effective);
        // calculateFallDamage over 0 (1.7.10's: the fall less 3 and the jump boost)
        net.minecraft.potion.PotionEffect jump = player.getActivePotionEffect(net.minecraft.potion.Potion.jump);
        float reduction = jump != null ? jump.getAmplifier() + 1 : 0.0F;
        if (MathHelper.ceiling_float_int(event.distance - 3.0F - reduction) > 0) {
            resetImpulse(player);
        }
    }

    /** Counts down the grace and ends it on ground, in liquid, on a ladder or gliding. */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.worldObj.isRemote) {
            return;
        }
        EntityPlayer player = event.player;
        NBTTagCompound data = player.getEntityData();
        int grace = data.getInteger(GRACE);
        if (grace > 0) {
            data.setInteger(GRACE, grace - 1);
        }
        if (data.hasKey(IMPACT) && (player.onGround || player.isInWater()
            || player.handleLavaMovement()
            || player.isOnLadder()
            || Elytra.isFlying(player))) {
            tryResetImpulse(player);
        }
    }
}
