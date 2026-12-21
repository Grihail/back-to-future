package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;

/** Thrown lingering potion that leaves its cloud where it hits. */
public class EntityLingeringPotion extends EntityPotion implements IEntityAdditionalSpawnData {

    private ItemStack stack;

    public EntityLingeringPotion(World world) {
        super(world);
    }

    public EntityLingeringPotion(World world, EntityLivingBase thrower, ItemStack stack) {
        super(world, thrower, stack);
        this.stack = stack;
        Potions.shoot(this, thrower);
    }

    /** A lingering potion where it is, not thrown by anyone (an ominous item spawner's). */
    public EntityLingeringPotion(World world, double x, double y, double z, ItemStack stack) {
        super(world, x, y, z, stack);
        this.stack = stack;
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityLingeringPotion.class, "lingering_potion", 10, mod, 64, 10, true);
    }

    /** The lingering potion it is (for its color: its damage). */
    public ItemStack stack() {
        if (this.stack == null) {
            this.stack = ModItems.stack("lingering_potion", 1);
            this.stack.setItemDamage(getPotionDamage());
        }
        return this.stack;
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        Potions.impact(this, hit, stack(), true);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("Potion", 10)) {
            this.stack = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Potion"));
        }
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeInt(getPotionDamage());
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        setPotionDamage(buf.readInt());
    }

}
