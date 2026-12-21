package com.futureold.entity;

import java.util.Random;
import java.util.UUID;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.trade.Gossips;
import com.futureold.trade.MerchantOffers;
import com.futureold.trade.Trades;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** The zombie villager: keeps the villager's data, cured by a golden apple while weakened. */
public class EntityZombieVillager extends EntityModZombie {

    /** VillagerData: type | profession << 4 | level << 10 | finalized << 13. */
    private static final int DATA = 24;
    /** DATA_CONVERTING_ID. */
    private static final int CURING = 25;

    private int villagerConversionTime = -1;
    private int villagerXp;
    private UUID conversionStarter;
    private MerchantOffers tradeOffers;
    private Gossips gossips;

    public EntityZombieVillager(World world) {
        super(world);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityZombieVillager.class, "zombie_villager", 66, mod, 128, 3, true);
    }

    /** Monster.checkMonsterSpawnRules: no sky needed (not a surface monster as the husk). */
    @Override
    protected boolean needsSkyToSpawn() {
        return false;
    }

    /** initializeZombieVillagerData: plains, any profession, level 1. */
    @Override
    protected void entityInit() {
        super.entityInit();
        int profession = new Random().nextInt(Math.max(1, Trades.professionCount()));
        this.dataWatcher.addObject(DATA, Trades.type("plains") | profession << 4 | 1 << 10);
        this.dataWatcher.addObject(CURING, (byte) 0);
    }

    // ------------------------------------------------------------------ VillagerData

    private int raw() {
        return this.dataWatcher.getWatchableObjectInt(DATA);
    }

    public int villagerType() {
        return raw() & 15;
    }

    public int villagerProfession() {
        return raw() >> 4 & 63;
    }

    public int villagerLevel() {
        return Math.max(1, raw() >> 10 & 7);
    }

    public boolean getVillagerDataFinalized() {
        return (raw() & 1 << 13) != 0;
    }

    /** setVillagerData: another profession forgets the trades. */
    public void setVillagerData(int type, int profession, int level) {
        if (profession != villagerProfession()) {
            this.tradeOffers = null;
        }
        this.dataWatcher
            .updateObject(DATA, type & 15 | (profession & 63) << 4 | (level & 7) << 10 | (raw() & 1 << 13));
    }

    public void setVillagerDataFinalized(boolean finalized) {
        int r = raw();
        this.dataWatcher.updateObject(DATA, finalized ? r | 1 << 13 : r & ~(1 << 13));
    }

    public void setGossips(Gossips gossips) {
        this.gossips = gossips;
    }

    public void setTradeOffers(MerchantOffers offers) {
        this.tradeOffers = offers;
    }

    public void setVillagerXp(int xp) {
        this.villagerXp = xp;
    }

    /** finalizeVillagerType: once, the biome's type. */
    private void finalizeVillagerType() {
        if (!getVillagerDataFinalized()) {
            int type = Villagers
                .typeOfBiome(this.worldObj, MathHelper.floor_double(this.posX), MathHelper.floor_double(this.posZ));
            setVillagerData(type, villagerProfession(), villagerLevel());
            setVillagerDataFinalized(true);
        }
    }

    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        finalizeVillagerType();
        return super.onSpawnWithEgg(groupData);
    }

    // ------------------------------------------------------------------ kind

    @Override
    protected float babyEyeHeight() {
        return 0.67F;
    }

    @Override
    protected EntityModZombie createSameKind() {
        return new EntityZombieVillager(this.worldObj);
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    protected boolean convertsWhenFreezing() {
        return false;
    }

    @Override
    protected EntityLiving createDrowned() {
        return null;
    }

    @Override
    protected void playConversionSound() {}

    /** removeWhenFarAway: not while curing, nor once traded with. */
    @Override
    protected boolean canDespawn() {
        return super.canDespawn() && !isConverting() && this.villagerXp == 0;
    }

    // ------------------------------------------------------------------ the cure

    public boolean isConverting() {
        return this.dataWatcher.getWatchableObjectByte(CURING) != 0;
    }

    /** mobInteract: a golden apple (not an enchanted one) while it has Weakness starts the cure. */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() == Items.golden_apple && held.getItemDamage() == 0) {
            if (isPotionActive(Potion.weakness)) {
                if (!player.capabilities.isCreativeMode) {
                    held.stackSize--;
                    if (held.stackSize <= 0) {
                        player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                    }
                }
                if (!this.worldObj.isRemote) {
                    startConverting(player.getUniqueID(), this.rand.nextInt(2401) + 3600);
                }
            }
            return true;
        }
        return super.interact(player);
    }

    private void startConverting(UUID player, int time) {
        this.conversionStarter = player;
        this.villagerConversionTime = time;
        this.dataWatcher.updateObject(CURING, (byte) 1);
        removePotionEffect(Potion.weakness.id);
        addPotionEffect(
            new PotionEffect(
                Potion.damageBoost.id,
                time,
                Math.min(this.worldObj.difficultySetting.getDifficultyId() - 1, 0)));
        this.worldObj.setEntityState(this, (byte) 16);
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == 16) {
            this.worldObj.playSound(
                this.posX,
                this.posY + getEyeHeight(),
                this.posZ,
                FutureOld.MOD_ID + ":entity.zombie_villager.cure",
                1.0F + this.rand.nextFloat(),
                this.rand.nextFloat() * 0.7F + 0.3F,
                false);
        } else {
            super.handleHealthUpdate(id);
        }
    }

    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && isEntityAlive() && isConverting()) {
            this.villagerConversionTime -= getConversionProgress();
            if (this.villagerConversionTime <= 0) {
                finishConversion();
                return;
            }
        }
        super.onUpdate();
    }

    /** getConversionProgress: a tick, more near iron bars and beds. */
    private int getConversionProgress() {
        int amount = 1;
        if (this.rand.nextFloat() < 0.01F) {
            int count = 0;
            int bx = net.minecraft.util.MathHelper.floor_double(this.posX);
            int by = net.minecraft.util.MathHelper.floor_double(this.posY);
            int bz = net.minecraft.util.MathHelper.floor_double(this.posZ);
            for (int x = bx - 4; x < bx + 4 && count < 14; x++) {
                for (int y = by - 4; y < by + 4 && count < 14; y++) {
                    for (int z = bz - 4; z < bz + 4 && count < 14; z++) {
                        if (ModBlocks.isAnyBlock(Villagers.data().curing, this.worldObj, x, y, z)) {
                            if (this.rand.nextFloat() < 0.3F) {
                                amount++;
                            }
                            count++;
                        }
                    }
                }
            }
        }
        return amount;
    }

    /** finishConversion. */
    private void finishConversion() {
        EntityVillager villager = new EntityVillager(this.worldObj);
        // dropPreservedEquipment: what it picked up; what wears Curse of Binding goes on to the villager instead
        for (int slot = 0; slot < 5; slot++) {
            ItemStack s = getEquipmentInSlot(slot);
            if (s != null) {
                if (com.futureold.item.ModEnchantments.level(com.futureold.item.ModEnchantments.BINDING_CURSE, s) > 0) {
                    villager.setCurrentItemOrArmor(slot, s);
                } else if (this.equipmentDropChances[slot] > 1.0F) {
                    entityDropItem(s, 0.0F);
                }
                setCurrentItemOrArmor(slot, null);
            }
        }
        Villagers.fromZombie(villager, villagerType(), villagerProfession(), villagerLevel(),
            getVillagerDataFinalized(), this.gossips, this.tradeOffers, this.villagerXp);
        Villagers.finalizeType(villager);
        if (isBaby()) {
            villager.setGrowingAge(-24000);
        }
        Conversion.single(this, villager, false);
        if (this.conversionStarter != null) {
            EntityPlayer player = this.worldObj.func_152378_a(this.conversionStarter);
            if (player != null) {
                Villagers.onReputationEvent(villager, Villagers.Reputation.ZOMBIE_VILLAGER_CURED, player);
                com.futureold.advancement.Triggers.curedZombieVillager(player, this, villager);
            }
        }
        villager.addPotionEffect(new PotionEffect(Potion.confusion.id, 200, 0));
        // level event 1027
        this.worldObj.playSoundEffect(
            this.posX,
            this.posY,
            this.posZ,
            FutureOld.MOD_ID + ":entity.zombie_villager.converted",
            2.0F,
            (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
    }

    // ------------------------------------------------------------------ a villager killed

    /** A villager killed by a zombie may turn into a zombie villager; true if it did. */
    public static boolean convertVillager(EntityLiving killer, EntityVillager villager) {
        EnumDifficulty d = killer.worldObj.difficultySetting;
        if (d != EnumDifficulty.NORMAL && d != EnumDifficulty.HARD || Villagers.foreign(villager)) {
            return false;
        }
        if (d != EnumDifficulty.HARD && killer.getRNG()
            .nextBoolean()) {
            return false;
        }
        EntityZombieVillager zombie = new EntityZombieVillager(killer.worldObj);
        zombie.setLocationAndAngles(villager.posX, villager.posY, villager.posZ, villager.rotationYaw, 0.0F);
        zombie.spawnReason = SpawnReason.CONVERSION;
        zombie.onSpawnWithEgg(new GroupData(false, true));
        Villagers.toZombie(villager, zombie);
        Conversion.single(villager, zombie, true);
        if (villager.isChild()) {
            zombie.setBaby(true);
        }
        killer.worldObj.playSoundEffect(
            killer.posX,
            killer.posY,
            killer.posZ,
            FutureOld.MOD_ID + ":entity.zombie.infect",
            2.0F,
            (killer.getRNG()
                .nextFloat()
                - killer.getRNG()
                    .nextFloat())
                * 0.2F + 1.0F);
        return true;
    }

    // ------------------------------------------------------------------ loot

    private DamageSource deathSource;

    @Override
    public void onDeath(DamageSource source) {
        this.deathSource = source;
        super.onDeath(source);
    }

    /** Drops rotten flesh and, killed by a player, rarely an iron ingot, carrot or potato. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Random r = this.rand;
        int flesh = r.nextInt(3) + Math.round(looting * r.nextFloat());
        if (flesh > 0) {
            dropItem(Items.rotten_flesh, flesh);
        }
        float chance = looting > 0 ? 0.035F + 0.01F * (looting - 1) : 0.025F;
        if (recentlyHit && r.nextFloat() < chance) {
            int which = r.nextInt(3);
            Item item = which == 0 ? Items.iron_ingot : which == 1 ? Items.carrot : smeltsLoot() ? Items.baked_potato
                : Items.potato;
            entityDropItem(new ItemStack(item), 0.0F);
        }
    }

    private boolean smeltsLoot() {
        if (isBurning()) {
            return true;
        }
        Entity direct = this.deathSource == null ? null : this.deathSource.getSourceOfDamage();
        return direct instanceof EntityLivingBase && EnchantmentHelper
            .getEnchantmentLevel(Enchantment.fireAspect.effectId, ((EntityLivingBase) direct).getHeldItem()) > 0;
    }

    @Override
    protected void dropRareDrop(int superRare) {}

    // ------------------------------------------------------------------ sounds

    /** getVoicePitch: a baby's about 2, an adult's about 1. */
    @Override
    protected float getSoundPitch() {
        return (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + (isBaby() ? 2.0F : 1.0F);
    }

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.zombie_villager.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.zombie_villager.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.zombie_villager.death";
    }

    @Override
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.zombie_villager.step";
    }

    // ------------------------------------------------------------------ save

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        NBTTagCompound d = new NBTTagCompound();
        d.setString("type", "minecraft:" + Trades.type(villagerType()));
        d.setString("profession", "minecraft:" + Trades.profession(villagerProfession()).id);
        d.setInteger("level", villagerLevel());
        tag.setTag("VillagerData", d);
        tag.setBoolean("VillagerDataFinalized", getVillagerDataFinalized());
        if (this.tradeOffers != null) {
            tag.setTag("Offers", this.tradeOffers.save());
        }
        if (this.gossips != null) {
            tag.setTag("Gossips", this.gossips.save());
        }
        tag.setInteger("ConversionTime", isConverting() ? this.villagerConversionTime : -1);
        if (this.conversionStarter != null) {
            long most = this.conversionStarter.getMostSignificantBits();
            long least = this.conversionStarter.getLeastSignificantBits();
            tag.setIntArray("ConversionPlayer",
                new int[] { (int) (most >> 32), (int) most, (int) (least >> 32), (int) least });
        }
        tag.setInteger("Xp", this.villagerXp);
    }

    private static String plain(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("VillagerData", 10)) {
            NBTTagCompound d = tag.getCompoundTag("VillagerData");
            int profession = Math.max(0, Trades.profession(plain(d.getString("profession"))));
            this.dataWatcher.updateObject(DATA, Trades.type(plain(d.getString("type"))) | profession << 4
                | Math.max(1, d.getInteger("level")) << 10 | 1 << 13);
        } else if (tag.getBoolean("VillagerDataFinalized")) {
            setVillagerDataFinalized(true);
        }
        this.tradeOffers = tag.hasKey("Offers", 10) ? MerchantOffers.load(tag.getCompoundTag("Offers")) : null;
        if (tag.hasKey("Gossips", 9)) {
            this.gossips = new Gossips();
            this.gossips.load(tag.getTagList("Gossips", 10));
        } else {
            this.gossips = null;
        }
        int time = tag.hasKey("ConversionTime") ? tag.getInteger("ConversionTime") : -1;
        if (time != -1) {
            int[] u = tag.getIntArray("ConversionPlayer");
            UUID starter = u.length == 4
                ? new UUID((long) u[0] << 32 | u[1] & 0xFFFFFFFFL, (long) u[2] << 32 | u[3] & 0xFFFFFFFFL)
                : null;
            startConverting(starter, time);
        } else {
            this.dataWatcher.updateObject(CURING, (byte) 0);
            this.villagerConversionTime = -1;
        }
        this.villagerXp = tag.getInteger("Xp");
    }

    // ------------------------------------------------------------------ 1.7.10's zombie villagers

    /** Turns 1.7.10 zombie villagers into the mod's on their first tick. */
    public static final class Events {

        @SubscribeEvent
        public void onUpdate(net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent event) {
            Entity e = event.entity;
            if (e.worldObj.isRemote || e.isDead || !(e instanceof EntityZombie) || e instanceof EntityPigZombie
                || !((EntityZombie) e).isVillager()) {
                return;
            }
            EntityZombie old = (EntityZombie) e;
            EntityZombieVillager z = new EntityZombieVillager(e.worldObj);
            NBTTagCompound tag = new NBTTagCompound();
            old.writeToNBT(tag);
            tag.removeTag("UUIDMost");
            tag.removeTag("UUIDLeast");
            tag.removeTag("IsVillager");
            tag.removeTag("ConversionTime");
            z.readFromNBT(tag);
            z.setBaby(old.isChild());
            z.finalizeVillagerType();
            old.setDead();
            e.worldObj.spawnEntityInWorld(z);
            event.setCanceled(true);
        }
    }
}
