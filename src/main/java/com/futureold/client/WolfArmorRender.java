package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.WolfArmor;
import com.futureold.item.ArmorTrims;

/** Wolf armor on a grown wolf: the scute layer, its dye overlay if dyed, then its cracks. */
public final class WolfArmorRender {

    private static final ResourceLocation ARMOR = tex("entity/equipment/wolf_body/armadillo_scute");
    private static final ResourceLocation OVERLAY = tex("entity/equipment/wolf_body/armadillo_scute_overlay");
    private static final ResourceLocation[] CRACKS = { null, tex("entity/wolf/wolf_armor_crackiness_low"),
        tex("entity/wolf/wolf_armor_crackiness_medium"), tex("entity/wolf/wolf_armor_crackiness_high") };

    private static ResourceLocation tex(String path) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/" + path + ".png");
    }

    private static ModelWolf26 model;

    private WolfArmorRender() {}

    /** After the wolf is drawn (RenderWolf26.renderModel), with the arguments its model was drawn with. */
    public static void render(EntityWolf wolf, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale, float partial) {
        ItemStack armor = WolfArmor.get(wolf);
        if (armor == null || wolf.isChild() || wolf.isInvisible()) {
            return;
        }
        if (model == null) {
            model = new ModelWolf26(false, 0.2F);
        }
        model.partial = partial;
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager()
            .bindTexture(ARMOR);
        model.render(wolf, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
        int color = ArmorTrims.color(armor);
        if (color >= 0) {
            mc.getTextureManager()
                .bindTexture(OVERLAY);
            GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
            model.render(wolf, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        int crack = WolfArmor.crackiness(armor);
        if (crack > 0) {
            mc.getTextureManager()
                .bindTexture(CRACKS[crack]);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            model.render(wolf, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
            GL11.glDisable(GL11.GL_BLEND);
        }
    }
}
