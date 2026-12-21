package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemHangingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.entity.Paintings;

/** Painting item tooltip: title, author and size. */
@Mixin(ItemHangingEntity.class)
public abstract class MixinItemHangingEntityTooltip extends Item {

    @Shadow
    @Final
    private Class<?> hangingEntityClass;

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> lines, boolean advanced) {
        if (this.hangingEntityClass != EntityPainting.class) {
            return;
        }
        Paintings.Variant v = Paintings.of(Paintings.ofItem(stack));
        if (v != null) {
            String key = "painting.minecraft." + v.id;
            lines.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal(key + ".title"));
            if (v.hasAuthor) {
                lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key + ".author"));
            }
            lines.add(
                EnumChatFormatting.WHITE + StatCollector.translateToLocalFormatted("painting.dimensions", v.width, v.height));
        } else if (player != null && player.capabilities.isCreativeMode) {
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("painting.random"));
        }
    }
}
