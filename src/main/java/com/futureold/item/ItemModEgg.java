package com.futureold.item;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorProjectileDispense;
import net.minecraft.dispenser.IPosition;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.item.ItemEgg;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.futureold.entity.Chickens;

/** Brown and blue eggs, thrown like vanilla's and hatching chicks of their variant. */
public class ItemModEgg extends ItemEgg {

    private final int variant;

    public ItemModEgg(int variant) {
        this.variant = variant;
        BlockDispenser.dispenseBehaviorRegistry.putObject(this, new BehaviorProjectileDispense() {

            @Override
            protected IProjectile getProjectileEntity(World world, IPosition pos) {
                EntityEgg egg = new EntityEgg(world, pos.getX(), pos.getY(), pos.getZ());
                Chickens.setEggVariant(egg, ItemModEgg.this.variant);
                return egg;
            }
        });
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        world.playSoundAtEntity(player, com.futureold.FutureOld.MOD_ID + ":entity.egg.throw", 0.5F, 0.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
        if (!world.isRemote) {
            EntityEgg egg = new EntityEgg(world, player);
            Chickens.setEggVariant(egg, this.variant);
            world.spawnEntityInWorld(egg);
        }
        return stack;
    }
}
