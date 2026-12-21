package com.futureold.mixins.early;

import java.util.ArrayList;

import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.FutureOld;
import com.futureold.entity.SnowGolems;

/** Shears take the snow golem's pumpkin off, dropping a carved pumpkin. */
@Mixin(EntitySnowman.class)
public abstract class MixinEntitySnowman extends EntityGolem implements IShearable {

    public MixinEntitySnowman(World world) {
        super(world);
    }

    private EntitySnowman futureold$self() {
        return (EntitySnowman) (Object) this;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        SnowGolems.defineData(futureold$self());
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("Pumpkin", SnowGolems.hasPumpkin(futureold$self()));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        SnowGolems.setPumpkin(futureold$self(), !tag.hasKey("Pumpkin") || tag.getBoolean("Pumpkin"));
    }

    /** SnowGolem.performRangedAttack: its own sound, at 0.4 / (0.8 to 1.2), not the bow at 1 / (0.8 to 1.2). */
    @Redirect(
        method = "attackEntityWithRangedAttack",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/monster/EntitySnowman;playSound(Ljava/lang/String;FF)V"))
    private void futureold$shoot(EntitySnowman self, String name, float volume, float pitch) {
        self.playSound(FutureOld.MOD_ID + ":entity.snow_golem.shoot", volume, pitch * 0.4F);
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return SnowGolems.hasPumpkin(futureold$self());
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        EntitySnowman self = futureold$self();
        ((World) world).playSoundAtEntity(self, FutureOld.MOD_ID + ":entity.snow_golem.shear", 1.0F, 1.0F);
        SnowGolems.setPumpkin(self, false);
        ArrayList<ItemStack> drops = new ArrayList<>();
        drops.add(new ItemStack(Blocks.pumpkin));
        return drops;
    }
}
