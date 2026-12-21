package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockBanner;

/** Sheep with 26.3 models, undercoat and wool layers tinted by color (jeb_ cycles). */
public class RenderSheep26 extends RenderLiving {

    private static final ResourceLocation SHEEP = texture("sheep");
    private static final ResourceLocation SHEEP_BABY = texture("sheep_baby");
    private static final ResourceLocation WOOL = texture("sheep_wool");
    private static final ResourceLocation WOOL_BABY = texture("sheep_wool_baby");
    private static final ResourceLocation WOOL_UNDERCOAT = texture("sheep_wool_undercoat");
    /** ColorLerper.Type.SHEEP: the colors by DyeColor id (= 1.7.10's wool meta). */
    private static final int[] WOOL_COLORS = new int[16];

    static {
        for (int i = 0; i < WOOL_COLORS.length; i++) {
            WOOL_COLORS[i] = modifiedColor(i, 0.75F);
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/sheep/" + name + ".png");
    }

    /** ColorLerper.getModifiedColor: white's own gray, else the dye's texture color times the brightness. */
    private static int modifiedColor(int dye, float brightness) {
        if (dye == 0) {
            return 0xE6E6E6;
        }
        int src = BlockBanner.COLORS[dye];
        int r = MathHelper.clamp_int(MathHelper.floor_float((src >> 16 & 255) * brightness), 0, 255);
        int g = MathHelper.clamp_int(MathHelper.floor_float((src >> 8 & 255) * brightness), 0, 255);
        int b = MathHelper.clamp_int(MathHelper.floor_float((src & 255) * brightness), 0, 255);
        return r << 16 | g << 8 | b;
    }

    /** ColorLerper.getLerpedColor(SHEEP, tick): ARGB.srgbLerp of a color and the next by Mth.lerpInt. */
    private static int lerpedColor(float tick) {
        int tickCount = MathHelper.floor_float(tick);
        int value = tickCount / 25;
        int c1 = WOOL_COLORS[value % 16];
        int c2 = WOOL_COLORS[(value + 1) % 16];
        float subStep = (tickCount % 25 + (tick - MathHelper.floor_float(tick))) / 25.0F;
        int color = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = c1 >> shift & 255;
            int b = c2 >> shift & 255;
            color |= (a + MathHelper.floor_float(subStep * (b - a))) << shift;
        }
        return color;
    }

    private final ModelSheep26 adult = new ModelSheep26(ModelSheep26.Kind.ADULT);
    private final ModelSheep26 baby = new ModelSheep26(ModelSheep26.Kind.BABY);
    /** ModelLayers.SHEEP_WOOL_UNDERCOAT (the body layer), SHEEP_WOOL, SHEEP_BABY_WOOL (the baby's body layer). */
    private final ModelSheep26 undercoat = new ModelSheep26(ModelSheep26.Kind.ADULT);
    private final ModelSheep26 wool = new ModelSheep26(ModelSheep26.Kind.WOOL);
    private final ModelSheep26 babyWool = new ModelSheep26(ModelSheep26.Kind.BABY);

    public RenderSheep26() {
        super(new ModelSheep26(ModelSheep26.Kind.ADULT), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntitySheep) entity).isChild() ? SHEEP_BABY : SHEEP;
    }

    /** The undercoat layer (pass 0), the wool layer (pass 1), each tinted with the wool color. */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntitySheep sheep = (EntitySheep) entity;
        if (pass > 1 || sheep.isInvisible()) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            return -1;
        }
        boolean jeb = sheep.hasCustomNameTag() && "jeb_".equals(sheep.getCustomNameTag());
        if (pass == 0) {
            if (sheep.isChild() || !jeb && sheep.getFleeceColor() == 0) {
                return -1;
            }
            bindTexture(WOOL_UNDERCOAT);
            setRenderPassModel(this.undercoat);
        } else {
            if (sheep.getSheared()) {
                return -1;
            }
            bindTexture(sheep.isChild() ? WOOL_BABY : WOOL);
            setRenderPassModel(sheep.isChild() ? this.babyWool : this.wool);
        }
        int color = jeb ? lerpedColor(sheep.ticksExisted + partial) : WOOL_COLORS[sheep.getFleeceColor() & 15];
        GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
        return 1;
    }
}
