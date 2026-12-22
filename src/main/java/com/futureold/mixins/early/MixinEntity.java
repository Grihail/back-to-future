package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.BlockMilk;
import com.futureold.block.Stuck;

/** Swimming in milk, block bounces, powder snow slowdown, and the mod's spawn egg on pick. */
@Mixin(Entity.class)
public abstract class MixinEntity implements Stuck {

    @Shadow
    public double motionX;
    @Shadow
    public double motionY;
    @Shadow
    public double motionZ;
    @Shadow
    public World worldObj;
    @Shadow
    public AxisAlignedBB boundingBox;
    @Shadow
    public float fallDistance;
    @Shadow
    protected boolean inWater;

    @Shadow
    public abstract void extinguish();

    @Shadow
    protected abstract void func_145780_a(int x, int y, int z, net.minecraft.block.Block block);

    /** A sprinting entity's particles of the block under it: none of a block without terrain particles (the barrier). */
    @Redirect(
        method = "onEntityUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;spawnParticle(Ljava/lang/String;DDDDDD)V"))
    private void futureold$sprintParticles(World world, String particle, double x, double y, double z, double vx,
        double vy, double vz) {
        if (!com.futureold.block.BlockBarrier.noTerrainParticles(particle)) {
            world.spawnParticle(particle, x, y, z, vx, vy, vz);
        }
    }

    /** The fire the entity is in, for the color of its flame on the client (entity/ProjectileFire; not 26.3). */
    @Inject(method = "onEntityUpdate", at = @At("TAIL"))
    private void futureold$flameKind(CallbackInfo ci) {
        if (this.worldObj != null && this.worldObj.isRemote) {
            com.futureold.entity.ProjectileFire.entityTick((Entity) (Object) this);
        }
    }

    /** In milk as in water: swimming, its drag, no fall damage, no fire (vanilla's handleWaterMovement). */
    @Inject(method = "handleWaterMovement", at = @At("RETURN"), cancellable = true)
    private void futureold$milk(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || this.worldObj == null) {
            return;
        }
        if (this.worldObj.handleMaterialAcceleration(
            this.boundingBox.expand(0.0D, -0.4D, 0.0D)
                .contract(0.001D, 0.001D, 0.001D),
            BlockMilk.MATERIAL,
            (Entity) (Object) this)) {
            this.fallDistance = 0.0F;
            this.inWater = true;
            extinguish();
            cir.setReturnValue(true);
        }
    }

    /** Set by the block during this move (its collisions come at the end of it), used by the next move. */
    @Unique
    private boolean futureold$pending;
    @Unique
    private boolean futureold$active;
    @Unique
    private final double[] futureold$next = new double[3];
    @Unique
    private final double[] futureold$scale = new double[3];
    @Unique
    private boolean futureold$bouncing;
    @Unique
    private double futureold$bounceY;

    @Override
    public void futureold$bounce(double y) {
        this.futureold$bouncing = true;
        this.futureold$bounceY = y;
    }

    @Override
    public boolean futureold$isStuck() {
        return this.futureold$active;
    }

    @Override
    public void futureold$stick(double x, double y, double z) {
        this.futureold$pending = true;
        this.futureold$next[0] = x;
        this.futureold$next[1] = y;
        this.futureold$next[2] = z;
    }

    @ModifyVariable(method = "moveEntity", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private double futureold$x(double x) {
        return this.futureold$active ? x * this.futureold$scale[0] : x;
    }

    @ModifyVariable(method = "moveEntity", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private double futureold$y(double y) {
        return this.futureold$active ? y * this.futureold$scale[1] : y;
    }

    @ModifyVariable(method = "moveEntity", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private double futureold$z(double z) {
        return this.futureold$active ? z * this.futureold$scale[2] : z;
    }

    @Inject(method = "moveEntity", at = @At("HEAD"))
    private void futureold$drop(double x, double y, double z, CallbackInfo ci) {
        if (this.futureold$active) {
            this.motionX = 0.0D;
            this.motionY = 0.0D;
            this.motionZ = 0.0D;
        }
    }

    @Shadow
    public float stepHeight;
    @Shadow
    protected boolean isInWeb;

    /** The box before this move and its horizontal part (after the scaling above and a cobweb's), for the step up. */
    @Unique
    private AxisAlignedBB futureold$moveFrom;
    @Unique
    private double futureold$moveX;
    @Unique
    private double futureold$moveZ;

    @Inject(method = "moveEntity", at = @At("HEAD"))
    private void futureold$stepFrom(double x, double y, double z, CallbackInfo ci) {
        // Attributes.STEP_HEIGHT 0.6 (1.7.10's living default 0.5; also when something sets that default again)
        if (this.stepHeight == 0.5F && (Object) this instanceof net.minecraft.entity.EntityLivingBase) {
            this.stepHeight = 0.6F;
        }
        double web = this.isInWeb ? 0.25D : 1.0D;
        this.futureold$moveFrom = this.boundingBox.copy();
        this.futureold$moveX = x * web;
        this.futureold$moveZ = z * web;
    }

    /** Steps up only as high as needed, so a low ledge under a lintel does not stop entities. */
    @Redirect(
        method = "moveEntity",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/entity/Entity;stepHeight:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD,
            ordinal = 1))
    private float futureold$stepUpHeight(Entity self) {
        AxisAlignedBB from = this.futureold$moveFrom;
        if (from == null) {
            return this.stepHeight;
        }
        double dx = this.futureold$moveX;
        double dz = this.futureold$moveZ;
        double plainX = this.boundingBox.minX - from.minX;
        double plainZ = this.boundingBox.minZ - from.minZ;
        double plain = plainX * plainX + plainZ * plainZ;
        java.util.List<?> colliders = this.worldObj
            .getCollidingBoundingBoxes(self, from.addCoord(dx, this.stepHeight, dz));
        float[] candidates = new float[colliders.size() * 2];
        int n = 0;
        for (Object o : colliders) {
            AxisAlignedBB box = (AxisAlignedBB) o;
            for (double y : new double[] { box.minY, box.maxY }) {
                float relative = (float) (y - from.minY);
                if (relative > 0.0F && relative < this.stepHeight) {
                    candidates[n++] = relative;
                }
            }
        }
        java.util.Arrays.sort(candidates, 0, n);
        for (int i = 0; i < n; i++) {
            if (i > 0 && candidates[i] == candidates[i - 1]) {
                continue;
            }
            // vanilla's step with this height: up, then along x and z through what is about that move
            float h = candidates[i];
            java.util.List<?> boxes = this.worldObj.getCollidingBoundingBoxes(self, from.addCoord(dx, h, dz));
            AxisAlignedBB bb = from.copy();
            double y = h;
            for (Object o : boxes) {
                y = ((AxisAlignedBB) o).calculateYOffset(bb, y);
            }
            bb.offset(0.0D, y, 0.0D);
            double x = dx;
            for (Object o : boxes) {
                x = ((AxisAlignedBB) o).calculateXOffset(bb, x);
            }
            bb.offset(x, 0.0D, 0.0D);
            double z = dz;
            for (Object o : boxes) {
                z = ((AxisAlignedBB) o).calculateZOffset(bb, z);
            }
            if (x * x + z * z > plain) {
                return h;
            }
        }
        return this.stepHeight;
    }

    /** Slime's and honey's effects on what moves over them (BlockSticky.afterMove). */
    @Inject(method = "moveEntity", at = @At("RETURN"))
    private void futureold$sticky(double x, double y, double z, CallbackInfo ci) {
        com.futureold.block.BlockSticky.afterMove((Entity) (Object) this);
    }

    /** Step sounds only on the ground and not while swimming or gliding. */
    @Redirect(
        method = "moveEntity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;func_145780_a(IIILnet/minecraft/block/Block;)V"))
    private void futureold$stepSound(Entity self, int x, int y, int z, net.minecraft.block.Block block) {
        if (this.inWater && (!self.onGround || "swim".equals(com.grihail.modernposes.api.ModernPoses.poseName(self)))) {
            return;
        }
        if (com.futureold.entity.Elytra.isFlying(self)) {
            return;
        }
        func_145780_a(x, y, z, block);
    }

    /** A player hears leaf litter, petals, carpets and the like over the ground (block/StepSounds). */
    @Inject(method = "func_145780_a", at = @At("HEAD"), cancellable = true)
    private void futureold$stepOver(int x, int y, int z, net.minecraft.block.Block block, CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.entity.player.EntityPlayer
            && com.futureold.block.StepSounds.play((net.minecraft.entity.player.EntityPlayer) (Object) this, x, y, z, block)) {
            ci.cancel();
        }
    }

    @Inject(method = "moveEntity", at = @At("RETURN"))
    private void futureold$next(double x, double y, double z, CallbackInfo ci) {
        this.futureold$active = this.futureold$pending;
        this.futureold$pending = false;
        System.arraycopy(this.futureold$next, 0, this.futureold$scale, 0, 3);
        if (this.futureold$bouncing) {
            this.futureold$bouncing = false;
            this.motionY = this.futureold$bounceY;
        }
    }

    /** Picking a mob in creative gives the mod's egg of its kind (Mob.getPickResult), where vanilla has none. */
    @Inject(method = "getPickedResult", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$pickEgg(net.minecraft.util.MovingObjectPosition target,
        CallbackInfoReturnable<net.minecraft.item.ItemStack> cir) {
        if ((Object) this instanceof net.minecraft.entity.item.EntityEnderCrystal) {
            // EndCrystal.getPickResult
            cir.setReturnValue(com.futureold.item.ModItems.stack("end_crystal", 1));
            return;
        }
        net.minecraft.item.ItemStack egg = com.futureold.item.ItemModSpawnEgg.forEntity((Entity) (Object) this);
        if (egg != null) {
            cir.setReturnValue(egg);
        }
    }

    /** SkeletonHorse.playSwimSound's volume (entity/VanillaSounds); the swim sound is moveEntity's first. */
    @Redirect(
        method = "moveEntity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;playSound(Ljava/lang/String;FF)V", ordinal = 0))
    private void futureold$swimVolume(Entity self, String sound, float volume, float pitch) {
        self.playSound(sound, com.futureold.entity.VanillaSounds.swimVolume(self, sound, volume), pitch);
    }

    /** SkeletonHorse.getSwimSound (entity/VanillaSounds). */
    @Inject(method = "getSwimSound", at = @At("HEAD"), cancellable = true)
    private void futureold$swimSound(CallbackInfoReturnable<String> cir) {
        String s = com.futureold.entity.VanillaSounds.swim((Entity) (Object) this);
        if (s != null) {
            cir.setReturnValue(s);
        }
    }

    /** Lava hurt plays its sound. */
    @Redirect(
        method = "setOnFireFromLava",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z"))
    private boolean futureold$lavaHurt(Entity self, net.minecraft.util.DamageSource source, float amount) {
        boolean hurt = self.attackEntityFrom(source, amount);
        if (hurt && !self.worldObj.isRemote && !(self instanceof net.minecraft.entity.item.EntityItem)) {
            self.worldObj.playSoundEffect(self.posX, self.posY, self.posZ,
                com.futureold.FutureOld.MOD_ID + ":entity.generic.burn", 0.4F, 2.0F + self.worldObj.rand.nextFloat() * 0.4F);
        }
        return hurt;
    }
}
