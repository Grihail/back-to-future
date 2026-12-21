package com.futureold.entity;

import net.minecraft.entity.IEntityLivingData;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Tropical fish with a pattern and two colors packed into one variant int, kept in its bucket. */
public class EntityTropicalFish extends EntityModSchoolingFish {

    /** TropicalFish.Pattern, in its order: name, large body, index on it. */
    public static final String[] PATTERNS = { "kob", "sunstreak", "snooper", "dasher", "brinely", "spotty", "flopper",
        "stripey", "glitter", "blockfish", "betty", "clayfish" };
    /** DyeColor ids, white to black. */
    public static final String[] COLORS = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
        "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };
    /** COMMON_VARIANTS: pattern, base color, pattern color. */
    public static final int[] COMMON_VARIANTS = { pack(7, 1, 7), pack(6, 7, 7), pack(6, 7, 11), pack(11, 0, 7),
        pack(1, 11, 7), pack(0, 1, 0), pack(5, 6, 3), pack(9, 10, 4), pack(11, 0, 14), pack(5, 0, 4), pack(8, 0, 7),
        pack(11, 0, 1), pack(3, 9, 6), pack(4, 5, 3), pack(10, 14, 0), pack(2, 7, 14), pack(9, 14, 0), pack(6, 0, 4),
        pack(0, 14, 0), pack(1, 7, 0), pack(3, 9, 4), pack(6, 4, 4) };
    private static final int DATA_VARIANT = 17;

    public EntityTropicalFish(World world) {
        super(world);
        setSize(0.5F, 0.4F);
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityTropicalFish.class, "tropical_fish", 18, mod, 64, 3, true);
    }

    /** The packed id of a pattern (its index in {@link #PATTERNS}): base | index << 8. */
    public static int patternId(int pattern) {
        return (pattern < 6 ? 0 : 1) | (pattern % 6) << 8;
    }

    /** packVariant. */
    public static int pack(int pattern, int baseColor, int patternColor) {
        return patternId(pattern) & 65535 | (baseColor & 255) << 16 | (patternColor & 255) << 24;
    }

    /** The pattern (its index in {@link #PATTERNS}) of a packed variant; KOB for an unknown one. */
    public static int pattern(int packed) {
        int id = packed & 65535;
        for (int i = 0; i < PATTERNS.length; i++) {
            if (patternId(i) == id) {
                return i;
            }
        }
        return 0;
    }

    public static int baseColor(int packed) {
        return (packed >> 16 & 255) % 16;
    }

    public static int patternColor(int packed) {
        return (packed >> 24 & 255) % 16;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        // DEFAULT_VARIANT: a white kob
        this.dataWatcher.addObject(DATA_VARIANT, pack(0, 0, 0));
    }

    public int getVariant() {
        return this.dataWatcher.getWatchableObjectInt(DATA_VARIANT);
    }

    private void setVariant(int packed) {
        this.dataWatcher.updateObject(DATA_VARIANT, packed);
    }

    @Override
    public float getEyeHeight() {
        return 0.26F;
    }

    /** finalizeSpawn: the group's common fish, or (1 in 10, alone) any. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        int variant;
        if (data instanceof Group) {
            variant = ((Group) data).variant;
        } else if (this.rand.nextFloat() < 0.9F) {
            variant = COMMON_VARIANTS[this.rand.nextInt(COMMON_VARIANTS.length)];
            data = new Group(this, variant);
        } else {
            variant = pack(this.rand.nextInt(PATTERNS.length), this.rand.nextInt(16), this.rand.nextInt(16));
        }
        setVariant(variant);
        return data;
    }

    /** TropicalFishGroupData: its leader and the variant of the group. */
    private static final class Group extends School {

        final int variant;

        Group(EntityModSchoolingFish leader, int variant) {
            super(leader);
            this.variant = variant;
        }
    }

    @Override
    protected String flopSound() {
        return FutureOld.MOD_ID + ":entity.tropical_fish.flop";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.tropical_fish.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.tropical_fish.death";
    }

    @Override
    protected String bucket() {
        return "tropical_fish_bucket";
    }

    /** Its loot table: one tropical fish, never cooked. */
    @Override
    protected void dropFish(boolean burning) {
        entityDropItem(new ItemStack(Items.fish, 1, 2), 0.0F);
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        BucketMob.saveDefault(this, bucket)
            .setInteger("Variant", getVariant());
    }

    @Override
    public void loadFromBucketTag(NBTTagCompound data) {
        super.loadFromBucketTag(data);
        if (data.hasKey("Variant")) {
            setVariant(data.getInteger("Variant"));
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Variant", getVariant());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("Variant")) {
            setVariant(tag.getInteger("Variant"));
        }
    }
}
