package com.futureold.mixins.early;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.advancement.AdvancementEvents;

/** Lightning advancements: lightning_fire, channeled_lightning and lightning_strike. */
@Mixin(EntityLightningBolt.class)
public abstract class MixinEntityLightningBoltAdvancements {

    @Unique
    private final List<Entity> futureold$struck = new ArrayList<>();

    @Redirect(
        method = { "<init>", "onUpdate" },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;setBlock(IIILnet/minecraft/block/Block;)Z"))
    private boolean futureold$fire(World world, int x, int y, int z, Block block) {
        boolean set = world.setBlock(x, y, z, block);
        if (set && block == Blocks.fire && !world.isRemote) {
            AdvancementEvents.lightningFire((EntityLightningBolt) (Object) this);
        }
        return set;
    }

    @Redirect(
        method = "onUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;onStruckByLightning(Lnet/minecraft/entity/effect/EntityLightningBolt;)V"))
    private void futureold$struck(Entity e, EntityLightningBolt bolt) {
        e.onStruckByLightning(bolt);
        this.futureold$struck.add(e);
    }

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void futureold$hit(CallbackInfo ci) {
        if (!this.futureold$struck.isEmpty()) {
            AdvancementEvents.lightningHit((EntityLightningBolt) (Object) this, this.futureold$struck);
            this.futureold$struck.clear();
        }
    }

    @Inject(
        method = "onUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/effect/EntityLightningBolt;setDead()V"))
    private void futureold$ended(CallbackInfo ci) {
        AdvancementEvents.lightningEnded((EntityLightningBolt) (Object) this);
    }
}
