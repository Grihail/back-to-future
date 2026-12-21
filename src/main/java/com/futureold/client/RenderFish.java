package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockBanner;
import com.futureold.entity.EntityPufferfish;
import com.futureold.entity.EntitySalmon;
import com.futureold.entity.EntityTropicalFish;

/** Fish renderer: their textures and shadows; the body sways and lies on its side out of water. */
class RenderFish extends RenderLiving {

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/fish/" + name + ".png");
    }

    private final ResourceLocation texture;
    /** The sway's amplitude and speed out of water (the salmon's are greater), its offset lying on its side. */
    private final float dryAmplitude, dryAngle, lieX, lieZ;

    private RenderFish(ModelBase model, float shadow, String texture, float dryAmplitude, float dryAngle, float lieX,
        float lieZ) {
        super(model, shadow);
        this.texture = texture == null ? null : texture(texture);
        this.dryAmplitude = dryAmplitude;
        this.dryAngle = dryAngle;
        this.lieX = lieX;
        this.lieZ = lieZ;
    }

    /** CodRenderer. */
    static RenderFish cod() {
        return new RenderFish(new ModelFish.Cod(), 0.3F, "cod", 1.0F, 1.0F, 0.1F, -0.1F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return this.texture;
    }

    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float yaw, float partial) {
        super.rotateCorpse(entity, ageInTicks, yaw, partial);
        boolean wet = entity.isInWater();
        float amplitude = wet ? 1.0F : this.dryAmplitude;
        float angle = wet ? 1.0F : this.dryAngle;
        GL11.glRotatef(amplitude * 4.3F * MathHelper.sin(angle * 0.6F * ageInTicks), 0.0F, 1.0F, 0.0F);
        if (!wet) {
            GL11.glTranslatef(this.lieX, 0.1F, this.lieZ);
            GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
        }
    }

    /** SalmonRenderer: the model of its size. */
    static final class Salmon extends RenderFish {

        private final ModelBase[] models = { new ModelFish.Salmon(0.5F), new ModelFish.Salmon(1.0F),
            new ModelFish.Salmon(1.5F) };

        Salmon() {
            super(new ModelFish.Salmon(1.0F), 0.4F, "salmon", 1.3F, 1.7F, 0.2F, 0.0F);
        }

        @Override
        public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
            this.mainModel = this.models[((EntitySalmon) entity).getVariant()];
            super.doRender(entity, x, y, z, yaw, partial);
        }
    }

    /** Tropical fish: tinted small or large body with a tinted pattern layer over it. */
    static final class Tropical extends RenderFish {

        private final ModelBase[] bodies = { new ModelFish.Tropical(false, 0.0F), new ModelFish.Tropical(true, 0.0F) };
        private final ModelBase[] patterns = { new ModelFish.Tropical(false, 0.008F),
            new ModelFish.Tropical(true, 0.008F) };
        private final ResourceLocation[] bodyTextures = { texture("tropical_a"), texture("tropical_b") };
        private final ResourceLocation[] patternTextures = new ResourceLocation[12];

        Tropical() {
            super(new ModelFish.Tropical(false, 0.0F), 0.15F, null, 1.0F, 1.0F, 0.2F, 0.0F);
            for (int i = 0; i < 12; i++) {
                this.patternTextures[i] = texture("tropical_" + (i < 6 ? "a" : "b") + "_pattern_" + (i % 6 + 1));
            }
        }

        private static int large(Entity entity) {
            return EntityTropicalFish.pattern(((EntityTropicalFish) entity).getVariant()) < 6 ? 0 : 1;
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return this.bodyTextures[large(entity)];
        }

        @Override
        public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
            this.mainModel = this.bodies[large(entity)];
            super.doRender(entity, x, y, z, yaw, partial);
        }

        private static void color(int rgb) {
            GL11.glColor4f((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1.0F);
        }

        @Override
        protected void renderModel(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float ageInTicks,
            float headYaw, float headPitch, float scale) {
            int packed = ((EntityTropicalFish) entity).getVariant();
            color(BlockBanner.COLORS[EntityTropicalFish.baseColor(packed)]);
            super.renderModel(entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
            if (!entity.isInvisible()) {
                bindTexture(this.patternTextures[EntityTropicalFish.pattern(packed)]);
                color(BlockBanner.COLORS[EntityTropicalFish.patternColor(packed)]);
                this.patterns[large(entity)]
                    .render(entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /** PufferfishRenderer: the model of its puff state, a shadow growing with it, and a slow bob. */
    static final class Puffer extends RenderFish {

        private final ModelBase[] models = { new ModelFish.Puffer(0), new ModelFish.Puffer(1),
            new ModelFish.Puffer(2) };

        Puffer() {
            super(new ModelFish.Puffer(2), 0.2F, "pufferfish", 1.0F, 1.0F, 0.0F, 0.0F);
        }

        @Override
        public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
            int puff = ((EntityPufferfish) entity).getPuffState();
            this.mainModel = this.models[puff];
            this.shadowSize = 0.1F + 0.1F * puff;
            super.doRender(entity, x, y, z, yaw, partial);
        }

        /** Only the bob: the pufferfish neither sways nor lies on its side. */
        @Override
        protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float yaw, float partial) {
            GL11.glTranslatef(0.0F, MathHelper.cos(ageInTicks * 0.05F) * 0.08F, 0.0F);
            rotateCorpseVanilla(entity, ageInTicks, yaw, partial);
        }
    }

    /** RendererLivingEntity.rotateCorpse itself (for the pufferfish, which has no fish sway). */
    protected void rotateCorpseVanilla(EntityLivingBase entity, float ageInTicks, float yaw, float partial) {
        super.rotateCorpse(entity, ageInTicks, yaw, partial);
    }
}
