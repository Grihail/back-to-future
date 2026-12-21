package com.futureold.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** 26.3 crossbow: charges with an arrow or rocket, then shoots it; mobs use it through the same code. */
public class ItemCrossbow extends Item {

    private static final int USE_DURATION = 72000;
    private static final float START_SOUND_PERCENT = 0.2F;
    private static final float MID_SOUND_PERCENT = 0.5F;

    /** As 26.3's, kept on the item itself (one crossbow item for all its users). */
    private boolean startSoundPlayed;
    private boolean midLoadSoundPlayed;

    @SideOnly(Side.CLIENT)
    private IIcon[] pulling;
    @SideOnly(Side.CLIENT)
    private IIcon arrow;
    @SideOnly(Side.CLIENT)
    private IIcon firework;

    public ItemCrossbow() {
        setMaxStackSize(1);
        setMaxDamage(465);
        setFull3D();
    }

    @Override
    public int getItemEnchantability() {
        return 1;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.none;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    /** use: charged, it shoots; else with a projectile it starts charging; else nothing. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (Crossbows.isCharged(stack)) {
            Crossbows.performShooting(world, player, stack, Crossbows.shootingPower(stack), 1.0F, null);
            return stack;
        }
        if (Crossbows.projectile(player, stack) != null) {
            this.startSoundPlayed = false;
            this.midLoadSoundPlayed = false;
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
        }
        return stack;
    }

    @Override
    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
        onUseTick(player.worldObj, player, stack, count);
    }

    /** Charging: sounds at a fifth and half the charge, projectiles loaded once at the end. */
    public void onUseTick(World world, EntityLivingBase entity, ItemStack stack, int ticksRemaining) {
        if (world.isRemote) {
            return;
        }
        String[] sounds = Crossbows.chargingSounds(stack);
        float tickPercent = (float) (USE_DURATION - ticksRemaining) / Crossbows.chargeDuration(stack);
        if (tickPercent < START_SOUND_PERCENT) {
            this.startSoundPlayed = false;
            this.midLoadSoundPlayed = false;
        }
        if (tickPercent >= START_SOUND_PERCENT && !this.startSoundPlayed) {
            this.startSoundPlayed = true;
            if (sounds[0] != null) {
                world.playSoundEffect(entity.posX, entity.boundingBox.minY, entity.posZ, sounds[0], 0.5F, 1.0F);
            }
        }
        if (tickPercent >= MID_SOUND_PERCENT && !this.midLoadSoundPlayed) {
            this.midLoadSoundPlayed = true;
            if (sounds[1] != null) {
                world.playSoundEffect(entity.posX, entity.boundingBox.minY, entity.posZ, sounds[1], 0.5F, 1.0F);
            }
        }
        if (tickPercent >= 1.0F && !Crossbows.isCharged(stack) && Crossbows.tryLoadProjectiles(entity, stack)) {
            world.playSoundEffect(
                entity.posX,
                entity.boundingBox.minY,
                entity.posZ,
                sounds[2],
                1.0F,
                1.0F / (world.rand.nextFloat() * 0.5F + 1.0F) + 0.2F);
        }
    }

    // ------------------------------------------------------------------ the sprites

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister reg) {
        String base = FutureOld.MOD_ID + ":crossbow_";
        this.itemIcon = reg.registerIcon(base + "standby");
        this.pulling = new IIcon[3];
        for (int i = 0; i < 3; i++) {
            this.pulling[i] = reg.registerIcon(base + "pulling_" + i);
        }
        this.arrow = reg.registerIcon(base + "arrow");
        this.firework = reg.registerIcon(base + "firework");
    }

    /** The sprite out of hands: the charge's, else standing by. */
    @Override
    public IIcon getIconIndex(ItemStack stack) {
        return icon(stack, -1.0F);
    }

    @Override
    public IIcon getIcon(ItemStack stack, int pass) {
        return getIconIndex(stack);
    }

    /** A player's in hand: pulled while it uses it. */
    @Override
    public IIcon getIcon(ItemStack stack, int pass, EntityPlayer player, ItemStack usingItem, int useRemaining) {
        return icon(stack, usingItem == stack ? (float) (USE_DURATION - useRemaining) : -1.0F);
    }

    /** The sprite: arrow or rocket when charged, else the pull stage by charge; ticks below 0 mean not in use. */
    @SideOnly(Side.CLIENT)
    public IIcon icon(ItemStack stack, float ticksUsing) {
        if (this.pulling == null) {
            return this.itemIcon;
        }
        if (Crossbows.isCharged(stack)) {
            return Crossbows.chargedWithRocket(stack) ? this.firework : this.arrow;
        }
        if (ticksUsing < 0.0F) {
            return this.itemIcon;
        }
        float pull = ticksUsing / Crossbows.chargeDuration(stack);
        return this.pulling[pull >= 1.0F ? 2 : pull >= 0.58F ? 1 : 0];
    }

    // ------------------------------------------------------------------ the tooltip

    /** Tooltip: each run of the same projectile as "Projectile: [name]", with its own lines indented. */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        ItemStack current = null;
        int count = 0;
        for (ItemStack projectile : Crossbows.charged(stack)) {
            Crossbows.unmarkIntangible(projectile);
            if (current == null) {
                current = projectile;
                count = 1;
            } else if (ItemStack.areItemStacksEqual(current, projectile)) {
                count++;
            } else {
                projectileLines(lines, current, count, player, advanced);
                current = projectile;
                count = 1;
            }
        }
        if (current != null) {
            projectileLines(lines, current, count, player, advanced);
        }
    }

    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void projectileLines(List lines, ItemStack projectile, int count, EntityPlayer player,
        boolean advanced) {
        String name = "[" + projectile.getDisplayName() + "]";
        lines.add(
            count == 1 ? StatCollector.translateToLocalFormatted("item.futureold.crossbow.projectile.single", name)
                : StatCollector.translateToLocalFormatted("item.futureold.crossbow.projectile.multiple", count, name));
        List details = new ArrayList();
        projectile.getItem()
            .addInformation(projectile, player, details, advanced);
        for (Object line : details) {
            lines.add(EnumChatFormatting.GRAY + "  " + line);
        }
    }
}
