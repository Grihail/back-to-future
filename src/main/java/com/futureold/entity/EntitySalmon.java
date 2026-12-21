package com.futureold.entity;

import net.minecraft.entity.IEntityLivingData;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Salmon in three sizes, schooling up to 5; size is kept in its bucket. */
public class EntitySalmon extends EntityModSchoolingFish {

    public static final String[] VARIANTS = { "small", "medium", "large" };
    private static final float[] SCALES = { 0.5F, 1.0F, 1.5F };
    private static final int DATA_TYPE = 17;

    public EntitySalmon(World world) {
        super(world);
        refreshDimensions();
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntitySalmon.class, "salmon", 17, mod, 64, 3, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_TYPE, 1);
    }

    public int getVariant() {
        return Math.max(0, Math.min(2, this.dataWatcher.getWatchableObjectInt(DATA_TYPE)));
    }

    private void setVariant(int variant) {
        this.dataWatcher.updateObject(DATA_TYPE, variant);
        refreshDimensions();
    }

    private static int byName(String name) {
        for (int i = 0; i < VARIANTS.length; i++) {
            if (VARIANTS[i].equals(name)) {
                return i;
            }
        }
        return 1;
    }

    /** getDefaultDimensions: 0.7 by 0.4 at its scale. */
    private void refreshDimensions() {
        float s = SCALES[getVariant()];
        if (this.width != 0.7F * s || this.height != 0.4F * s) {
            setSize(0.7F * s, 0.4F * s);
        }
    }

    @Override
    public void onUpdate() {
        refreshDimensions();
        super.onUpdate();
    }

    @Override
    public float getEyeHeight() {
        return 0.26F * SCALES[getVariant()];
    }

    @Override
    public int maxSchoolSize() {
        return 5;
    }

    /** finalizeSpawn: small 30, medium 50, large 15. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        int r = this.rand.nextInt(95);
        setVariant(r < 30 ? 0 : r < 80 ? 1 : 2);
        return super.onSpawnWithEgg(data);
    }

    @Override
    protected String flopSound() {
        return FutureOld.MOD_ID + ":entity.salmon.flop";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.salmon.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.salmon.death";
    }

    @Override
    protected String bucket() {
        return "salmon_bucket";
    }

    @Override
    protected void dropFish(boolean burning) {
        entityDropItem(new ItemStack(burning ? Items.cooked_fished : Items.fish, 1, 1), 0.0F);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        BucketMob.saveDefault(this, bucket)
            .setString("type", VARIANTS[getVariant()]);
    }

    @Override
    public void loadFromBucketTag(NBTTagCompound data) {
        super.loadFromBucketTag(data);
        if (data.hasKey("type")) {
            setVariant(byName(data.getString("type")));
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("type", VARIANTS[getVariant()]);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setVariant(byName(tag.getString("type")));
    }
}
