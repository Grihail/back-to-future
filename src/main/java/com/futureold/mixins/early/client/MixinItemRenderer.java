package com.futureold.mixins.early.client;

import net.minecraft.block.Block;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * First-person items as in 26.3:
 * the hand sways by the partial-tick yaw, so it doesn't jerk while a boat turns;
 * thin blocks (trapdoors, pressure plates, carpets, snow) are lifted as 26.3's thin_block, not left below the view.
 */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {

    @Redirect(
        method = "renderItemInFirstPerson",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/entity/EntityClientPlayerMP;rotationYaw:F",
            ordinal = 1))
    private float futureold$viewYaw(EntityClientPlayerMP player, float partial) {
        return player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * partial;
    }

    @Redirect(
        method = "renderItem(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;ILnet/minecraftforge/client/IItemRenderer$ItemRenderType;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderBlocks;renderBlockAsItem(Lnet/minecraft/block/Block;IF)V"))
    private void futureold$thinLifted(RenderBlocks renderer, Block block, int meta, float brightness,
        EntityLivingBase entity, ItemStack stack, int pass, IItemRenderer.ItemRenderType type) {
        boolean lift = type == IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON && futureold$thin(block);
        if (lift) {
            // thin_block's 4.2 pixels up, under first-person scale 0.4
            GL11.glTranslatef(0.0F, 0.65625F, 0.0F);
        }
        renderer.renderBlockAsItem(block, meta, brightness);
        if (lift) {
            GL11.glTranslatef(0.0F, -0.65625F, 0.0F);
        }
    }

    /** A block whose item lies at the bottom, no higher than 6 pixels: 26.3 gives such items thin_block. */
    @Unique
    private static boolean futureold$thin(Block block) {
        block.setBlockBoundsForItemRender();
        return block.getBlockBoundsMinY() == 0.0D && block.getBlockBoundsMaxY() <= 0.375D;
    }
}
