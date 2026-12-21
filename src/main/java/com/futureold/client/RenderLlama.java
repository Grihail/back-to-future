package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityLlama;

/** Llama renderer with its carpet or trader decor. */
public class RenderLlama extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[EntityLlama.VARIANTS.length * 2];
    private static final ResourceLocation[] CARPETS = new ResourceLocation[EntityLlama.COLORS.length];
    private static final ResourceLocation TRADER = decor("trader_llama");
    private static final ResourceLocation TRADER_BABY = decor("trader_llama_baby");

    static {
        for (int i = 0; i < EntityLlama.VARIANTS.length; i++) {
            TEXTURES[i] = texture(EntityLlama.VARIANTS[i]);
            TEXTURES[i + EntityLlama.VARIANTS.length] = texture(EntityLlama.VARIANTS[i] + "_baby");
        }
        for (int i = 0; i < CARPETS.length; i++) {
            CARPETS[i] = decor(EntityLlama.COLORS[i]);
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/llama/llama_" + name + ".png");
    }

    private static ResourceLocation decor(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/llama_body/" + name + ".png");
    }

    private final ModelLlama adult = new ModelLlama(false, 0.0F);
    private final ModelLlama baby = new ModelLlama(true, 0.0F);
    private final ModelLlama adultDecor = new ModelLlama(false, 0.5F);
    private final ModelLlama babyDecor = new ModelLlama(true, 0.2F);

    public RenderLlama() {
        super(new ModelLlama(false, 0.0F), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityLlama llama = (EntityLlama) entity;
        return TEXTURES[llama.getVariant() + (llama.isChild() ? EntityLlama.VARIANTS.length : 0)];
    }

    /** LlamaDecorLayer.submit. */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        if (pass != 0) {
            return -1;
        }
        EntityLlama llama = (EntityLlama) entity;
        ItemStack body = llama.getBodyItem();
        ResourceLocation tex = null;
        if (EntityLlama.isCarpet(body) && !llama.isChild()) {
            tex = CARPETS[Math.max(0, Math.min(15, body.getItemDamage()))];
        } else if (llama.isTraderLlama()) {
            tex = llama.isChild() ? TRADER_BABY : TRADER;
        }
        if (tex == null) {
            return -1;
        }
        bindTexture(tex);
        setRenderPassModel(llama.isChild() ? this.babyDecor : this.adultDecor);
        return 1;
    }
}
