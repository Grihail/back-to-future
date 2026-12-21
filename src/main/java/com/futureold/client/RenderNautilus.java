package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityModNautilus;
import com.futureold.entity.EntityZombieNautilus;
import com.futureold.item.ItemNautilusArmor;

/** Nautilus and zombie nautilus renderer with body armor and saddle layers. */
public class RenderNautilus extends RenderLiving {

    private static final ResourceLocation NAUTILUS = texture("nautilus");
    private static final ResourceLocation NAUTILUS_BABY = texture("nautilus_baby");
    private static final ResourceLocation ZOMBIE = texture("zombie_nautilus");
    private static final ResourceLocation ZOMBIE_CORAL = texture("zombie_nautilus_coral");
    private static final ResourceLocation SADDLE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/equipment/nautilus_saddle/saddle.png");
    private static final ResourceLocation[] ARMOR = new ResourceLocation[ItemNautilusArmor.MATERIALS.length];

    static {
        for (int i = 0; i < ARMOR.length; i++) {
            ARMOR[i] = new ResourceLocation(
                FutureOld.MOD_ID,
                "textures/entity/equipment/nautilus_body/" + ItemNautilusArmor.MATERIALS[i] + ".png");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/nautilus/" + name + ".png");
    }

    private final ModelNautilus adult = new ModelNautilus(ModelNautilus.Kind.ADULT);
    private final ModelNautilus baby = new ModelNautilus(ModelNautilus.Kind.BABY);
    private final ModelNautilus coral = new ModelNautilus(ModelNautilus.Kind.CORAL);
    private final ModelNautilus armor = new ModelNautilus(ModelNautilus.Kind.ARMOR);
    private final ModelNautilus saddle = new ModelNautilus(ModelNautilus.Kind.SADDLE);

    public RenderNautilus() {
        super(new ModelNautilus(ModelNautilus.Kind.ADULT), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        if (entity instanceof EntityZombieNautilus) {
            this.mainModel = ((EntityZombieNautilus) entity).getVariant() == EntityZombieNautilus.WARM ? this.coral
                : this.adult;
            this.shadowSize = 0.7F;
        } else {
            this.mainModel = entity.isChild() ? this.baby : this.adult;
            this.shadowSize = 0.7F;
        }
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        if (entity instanceof EntityZombieNautilus) {
            return ((EntityZombieNautilus) entity).getVariant() == EntityZombieNautilus.WARM ? ZOMBIE_CORAL : ZOMBIE;
        }
        return ((EntityLiving) entity).isChild() ? NAUTILUS_BABY : NAUTILUS;
    }

    /** The equipment layers: its body armor, then its saddle. */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityModNautilus n = (EntityModNautilus) entity;
        if (pass == 0) {
            ItemStack body = n.getBodyArmor();
            if (ItemNautilusArmor.is(body)) {
                bindTexture(ARMOR[((ItemNautilusArmor) body.getItem()).index]);
                setRenderPassModel(this.armor);
                return 1;
            }
        } else if (pass == 1 && n.getSaddle() != null) {
            bindTexture(SADDLE);
            setRenderPassModel(this.saddle);
            return 1;
        }
        return -1;
    }
}
