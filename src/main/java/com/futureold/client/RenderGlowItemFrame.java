package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.renderer.tileentity.RenderItemFrame;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.event.RenderItemInFrameEvent;

import com.futureold.FutureOld;
import com.futureold.entity.EntityGlowItemFrame;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Glow item frame: the glow back texture and its item drawn at full light. */
public final class RenderGlowItemFrame extends RenderItemFrame {

    @Override
    public void updateIcons(final IIconRegister register) {
        super.updateIcons(new IIconRegister() {

            @Override
            public IIcon registerIcon(String name) {
                return register
                    .registerIcon("itemframe_background".equals(name) ? FutureOld.MOD_ID + ":glow_item_frame" : name);
            }
        });
    }

    @SubscribeEvent
    public void onItemInFrame(RenderItemInFrameEvent event) {
        if (!EntityGlowItemFrame.isGlow(event.entityItemFrame)) {
            return;
        }
        ItemStack item = event.item;
        boolean map = item != null && item.getItem() instanceof net.minecraft.item.ItemMap;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, map ? 210.0F : 240.0F, 240.0F);
    }
}
