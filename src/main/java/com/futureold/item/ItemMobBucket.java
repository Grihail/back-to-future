package com.futureold.item;

import java.util.List;
import java.util.function.Function;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Facing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.waterlog.Waterlog;
import com.futureold.entity.BucketMob;
import com.futureold.entity.EntityCod;
import com.futureold.entity.EntityPufferfish;
import com.futureold.entity.EntitySalmon;
import com.futureold.entity.EntityTadpole;
import com.futureold.entity.EntityTropicalFish;

/** Water bucket with a mob: pours its water and lets the mob out, leaving an empty bucket. */
public class ItemMobBucket extends Item {

    private final Function<World, EntityLiving> mob;
    private final String emptySound;
    private final boolean tropical;

    private ItemMobBucket(Function<World, EntityLiving> mob, String emptySound, boolean tropical) {
        this.mob = mob;
        this.emptySound = emptySound;
        this.tropical = tropical;
        setMaxStackSize(1);
        setContainerItem(Items.bucket);
    }

    /** The bucket of a 26.3 name, or null. */
    public static Item of(String name) {
        String fish = FutureOld.MOD_ID + ":item.bucket.empty_fish";
        switch (name) {
            case "tadpole_bucket":
                return new ItemMobBucket(EntityTadpole::new, FutureOld.MOD_ID + ":item.bucket.empty_tadpole", false);
            case "cod_bucket":
                return new ItemMobBucket(EntityCod::new, fish, false);
            case "salmon_bucket":
                return new ItemMobBucket(EntitySalmon::new, fish, false);
            case "tropical_fish_bucket":
                return new ItemMobBucket(EntityTropicalFish::new, fish, true);
            case "pufferfish_bucket":
                return new ItemMobBucket(EntityPufferfish::new, fish, false);
            case "axolotl_bucket":
                return new ItemMobBucket(
                    com.futureold.entity.EntityAxolotl::new,
                    FutureOld.MOD_ID + ":item.bucket.empty_axolotl",
                    false);
            default:
                return null;
        }
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        // MobBucketItem.getFluidContext: NONE
        MovingObjectPosition hit = getMovingObjectPositionFromPlayer(world, player, false);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return stack;
        }
        int x = hit.blockX + Facing.offsetsXForSide[hit.sideHit];
        int y = hit.blockY + Facing.offsetsYForSide[hit.sideHit];
        int z = hit.blockZ + Facing.offsetsZForSide[hit.sideHit];
        if (!world.canMineBlock(player, hit.blockX, hit.blockY, hit.blockZ)
            || !player.canPlayerEdit(x, y, z, hit.sideHit, stack)) {
            return stack;
        }
        boolean evaporates = world.provider.isHellWorld;
        // Water goes into the clicked block if it can hold water, else the one before it; the Nether evaporates it
        if (!evaporates && Waterlog.canWaterlog(world, hit.blockX, hit.blockY, hit.blockZ)) {
            x = hit.blockX;
            y = hit.blockY;
            z = hit.blockZ;
            if (!world.isRemote) {
                Waterlog.setWaterlogged(world, x, y, z);
            }
        } else if (!evaporates && Waterlog.canWaterlog(world, x, y, z)) {
            if (!world.isRemote) {
                Waterlog.setWaterlogged(world, x, y, z);
            }
        } else if (!((ItemBucket) Items.water_bucket).tryPlaceContainedLiquid(world, x, y, z)) {
            return stack;
        }
        if (!evaporates) {
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, this.emptySound, 1.0F, 1.0F);
        }
        if (!world.isRemote) {
            EntityLiving mob = this.mob.apply(world);
            mob.setLocationAndAngles(x + 0.5D, y, z + 0.5D, world.rand.nextFloat() * 360.0F, 0.0F);
            if (stack.hasDisplayName()) {
                mob.setCustomNameTag(stack.getDisplayName());
            }
            if (((BucketMob) mob).finalizeFromBucket()) {
                mob.onSpawnWithEgg(null);
            }
            if (stack.hasTagCompound()) {
                ((BucketMob) mob).loadFromBucketTag(data(stack));
            }
            ((BucketMob) mob).setFromBucket(true);
            world.spawnEntityInWorld(mob);
            mob.playLivingSound();
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 14, player);
        }
        return player.capabilities.isCreativeMode ? stack : new ItemStack(Items.bucket);
    }

    private static NBTTagCompound data(ItemStack stack) {
        return stack.hasTagCompound() ? stack.getTagCompound()
            .getCompoundTag("BucketEntityData") : new NBTTagCompound();
    }

    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        NBTTagCompound data = data(stack);
        if (!this.tropical || !data.hasKey("Variant")) {
            return;
        }
        int packed = data.getInteger("Variant");
        int pattern = EntityTropicalFish.pattern(packed);
        int base = EntityTropicalFish.baseColor(packed);
        int patternColor = EntityTropicalFish.patternColor(packed);
        String style = EnumChatFormatting.GRAY.toString() + EnumChatFormatting.ITALIC;
        int common = -1;
        for (int i = 0; i < EntityTropicalFish.COMMON_VARIANTS.length; i++) {
            if (EntityTropicalFish.COMMON_VARIANTS[i] == EntityTropicalFish.pack(pattern, base, patternColor)) {
                common = i;
                break;
            }
        }
        if (common >= 0) {
            lines.add(style + text("tropical_fish.predefined." + common));
            return;
        }
        lines.add(style + text("tropical_fish.type." + EntityTropicalFish.PATTERNS[pattern]));
        String colors = text("color.minecraft." + EntityTropicalFish.COLORS[base]);
        if (base != patternColor) {
            colors += ", " + text("color.minecraft." + EntityTropicalFish.COLORS[patternColor]);
        }
        lines.add(style + colors);
    }

    private static String text(String key) {
        return StatCollector.translateToLocal(FutureOld.MOD_ID + "." + key);
    }
}
