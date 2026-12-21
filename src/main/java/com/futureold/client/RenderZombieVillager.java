package com.futureold.client;

import net.minecraft.entity.EntityLivingBase;

import com.futureold.entity.EntityZombieVillager;
import com.futureold.trade.Trades;

/** Zombie villager renderer with the villager type, profession and level layers. */
public class RenderZombieVillager extends RenderModMonster {

    private final ModelHumanoid26 adultNoHat = ModelZombieVillager.adult(true);
    private final ModelHumanoid26 babyNoHat = ModelZombieVillager.baby(true);
    private final ModelHumanoid26 adult;
    private final ModelHumanoid26 baby;
    private float partial;

    public RenderZombieVillager() {
        this(ModelZombieVillager.adult(false), ModelZombieVillager.baby(false));
    }

    private RenderZombieVillager(ModelHumanoid26 adult, ModelHumanoid26 baby) {
        super(adult, baby, ModelHumanoid26.Kind.ZOMBIE, "textures/entity/zombie_villager/zombie_villager.png",
            "textures/entity/zombie_villager/zombie_villager_baby.png", 1.0F);
        this.adult = adult;
        this.baby = baby;
        withArmor(ModelZombieVillager.armor(1.0F), ModelZombieVillager.armor(0.5F));
    }

    @Override
    public void doRender(net.minecraft.entity.EntityLiving e, double x, double y, double z, float yaw, float partial) {
        this.partial = partial;
        super.doRender(e, x, y, z, yaw, partial);
    }

    @Override
    protected void renderModel(EntityLivingBase e, float limbSwing, float limbAmount, float age, float headYaw,
        float headPitch, float scale) {
        super.renderModel(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
        if (!(e instanceof EntityZombieVillager) || e.isInvisible()) {
            return;
        }
        EntityZombieVillager z = (EntityZombieVillager) e;
        boolean isBaby = z.isBaby();
        ModelHumanoid26 main = isBaby ? this.baby : this.adult;
        for (VillagerLayers.Layer l : VillagerLayers.of("zombie_villager", Trades.type(z.villagerType()),
            Trades.profession(z.villagerProfession()).id, z.villagerLevel(), isBaby)) {
            ModelHumanoid26 m = l.noHat ? isBaby ? this.babyNoHat : this.adultNoHat : main;
            if (m != main) {
                m.setState(z, this.partial);
                m.onGround = main.onGround;
                m.isRiding = main.isRiding;
            }
            bindTexture(l.texture);
            m.render(e, limbSwing, limbAmount, age, headYaw, headPitch, scale);
        }
    }
}
