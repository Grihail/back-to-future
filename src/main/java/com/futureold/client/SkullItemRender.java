package com.futureold.client;

import net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.mojang.authlib.GameProfile;

/** Vanilla mob heads drawn as 3D items, a player head with its owner's skin. */
final class SkullItemRender implements IItemRenderer {

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type != ItemRenderType.FIRST_PERSON_MAP;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.INVENTORY_BLOCK || helper == ItemRendererHelper.ENTITY_BOBBING
            || helper == ItemRendererHelper.ENTITY_ROTATION;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        GameProfile owner = null;
        if (item.getItemDamage() == 3 && item.hasTagCompound()) {
            NBTTagCompound tag = item.getTagCompound();
            if (tag.hasKey("SkullOwner", 10)) {
                owner = NBTUtil.func_152459_a(tag.getCompoundTag("SkullOwner"));
            }
        }
        GL11.glPushMatrix();
        if (type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY) {
            // Scale 1.6 to match 26.3's template_skull, centered like a block with the face east
            GL11.glScalef(1.6F, 1.6F, 1.6F);
            TileEntitySkullRenderer.field_147536_b
                .func_152674_a(-0.5F, -0.25F, -0.5F, 1, 90.0F, item.getItemDamage(), owner);
        } else {
            TileEntitySkullRenderer.field_147536_b
                .func_152674_a(0.0F, 0.25F, 0.0F, 1, 135.0F, item.getItemDamage(), owner);
        }
        GL11.glPopMatrix();
    }

}
