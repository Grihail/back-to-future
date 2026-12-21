package com.futureold.mixins.early;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.content.Spec;
import com.futureold.entity.Cows;
import com.futureold.entity.Mooshrooms;

/** Mooshroom variant, stew effects, lightning swap, bred calf variant and brown mushroom shearing. */
@Mixin(EntityMooshroom.class)
public abstract class MixinEntityMooshroom extends EntityCow implements Mooshrooms.Mooshroom {

    @Unique
    private List<Spec.StewEffect> futureold$stewEffects;

    @Unique
    private UUID futureold$lastBolt;

    public MixinEntityMooshroom(World world) {
        super(world);
    }

    private EntityMooshroom futureold$self() {
        return (EntityMooshroom) (Object) this;
    }

    @Override
    public List<Spec.StewEffect> futureold$stewEffects() {
        return this.futureold$stewEffects;
    }

    @Override
    public void futureold$setStewEffects(List<Spec.StewEffect> effects) {
        this.futureold$stewEffects = effects;
    }

    @Override
    public UUID futureold$lastBolt() {
        return this.futureold$lastBolt;
    }

    @Override
    public void futureold$setLastBolt(UUID bolt) {
        this.futureold$lastBolt = bolt;
    }

    /** EntityTypes.MOOSHROOM's size (its constructor sets 1.7.10's 1.3 again, which its server keeps). */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$size(World world, CallbackInfo ci) {
        Cows.resize(futureold$self(), isChild());
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        Mooshrooms.defineData(futureold$self());
    }

    /** thunderHit (not Entity's: no harm, no fire). */
    @Override
    public void onStruckByLightning(EntityLightningBolt bolt) {
        Mooshrooms.thunderHit(futureold$self(), bolt);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$interact(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (Mooshrooms.interact(futureold$self(), player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityMooshroom;",
        at = @At("RETURN"))
    private void futureold$child(EntityAgeable partner, CallbackInfoReturnable<EntityMooshroom> cir) {
        if (cir.getReturnValue() != null) {
            Mooshrooms.bred(futureold$self(), partner, cir.getReturnValue());
        }
    }

    @Inject(method = "onSheared", at = @At("RETURN"), remap = false)
    private void futureold$sheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune,
        CallbackInfoReturnable<ArrayList<ItemStack>> cir) {
        Mooshrooms.sheared(futureold$self(), cir.getReturnValue());
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        Mooshrooms.write(futureold$self(), tag);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        Mooshrooms.read(futureold$self(), tag);
    }
}
