package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.futureold.FutureOld;
import com.futureold.network.SignNet;
import com.futureold.trade.ContainerMerchant;
import com.futureold.trade.Gossips;
import com.futureold.trade.MerchantOffer;
import com.futureold.trade.MerchantOffers;
import com.futureold.trade.TradeStats;
import com.futureold.trade.Trades;
import com.google.gson.Gson;

/** 26.3 villager data and behavior on 1.7.10's villager: type, profession, level, trades, gossip, sleep. */
public final class Villagers {

    /** The watcher's VillagerData: type | profession << 4 | level << 10 | finalized << 13 | another mod's << 14. */
    public static final int DATA = 17;
    /** DATA_UNHAPPY_COUNTER. */
    public static final int UNHAPPY = 18;
    /** SLEEPING_POS_ID: the bed's x, y (Integer.MIN_VALUE: not asleep), z. */
    public static final int SLEEP_X = 19;
    public static final int SLEEP_Y = 20;
    public static final int SLEEP_Z = 21;
    /** The trading screen (x: the merchant's entity id). */
    public static final int GUI = 11;

    public static final int NONE = 0;
    private static final int[] NEXT_LEVEL_XP_THRESHOLDS = { 0, 10, 70, 150, 250 };

    /** What the mixin keeps on the villager. */
    public interface Holder {

        State futureold$state();
    }

    /** The villager's 26.3 data beside its watcher's. */
    public static final class State {

        public MerchantOffers offers;
        public final Gossips gossips = new Gossips();
        public int xp;
        public long lastGossipDecayTime;
        public long lastRestockGameTime;
        public int numberOfRestocksToday;
        public long lastRestockCheckDay;
        public EntityPlayer lastTradedPlayer;
        /** Read from a save (else new: made in the world this session). */
        public boolean loaded;
        public boolean initialized;
        /** Its brain (entity/VillagerAi), made again when its profession or age changes (refreshBrain). */
        public com.futureold.entity.ai.brain.Brain<EntityVillager> brain;
        public long lastScheduleUpdate = -9999L;
        /** AbstractVillager's inventory (8), Villager's food level and last gossip. */
        public final ItemStack[] inventory = new ItemStack[8];
        public int foodLevel;
        public long lastGossipTime;
        boolean wasChild;
    }

    /** villagers.json: the hats of the textures, the villager types of 1.7.10's biomes, the blocks that speed cures. */
    public static final class Data {

        public Map<String, String> hats = Collections.emptyMap();
        public Map<String, String> biomes = Collections.emptyMap();
        /** speeds_up_zombie_villager_curing. */
        public List<String> curing = Collections.emptyList();
        /** villager_picks_up, villager_plantable_seeds; the nutrition of villager food. */
        public List<String> picks_up = Collections.emptyList();
        public List<String> plantable = Collections.emptyList();
        public Map<String, Integer> food = Collections.emptyMap();
        /** The farmer's requested items and secondary place (farmland). */
        public List<String> farmer_requested = Collections.emptyList();
        public String farmland;
        /** The hero's gifts of each profession (and baby, unemployed). */
        public Map<String, List<Gift>> gifts = Collections.emptyMap();
    }

    /** A gift table's entry: its item (null: one the mod lacks), weight and count. */
    public static final class Gift {

        public String item;
        public int weight = 1;
        public int min = 1;
        public int max = 1;
    }

    private static Data data;

    private Villagers() {}

    public static Data data() {
        if (data == null) {
            try (InputStream in = Villagers.class.getResourceAsStream("/assets/futureold/villagers.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("villagers.json", e);
                data = new Data();
            }
        }
        return data;
    }

    public static State state(EntityVillager v) {
        return ((Holder) v).futureold$state();
    }

    // ------------------------------------------------------------------ VillagerData

    public static void entityInit(EntityVillager v) {
        v.getDataWatcher()
            .addObject(DATA, packed(Trades.type("plains"), NONE, 1, false, false));
        v.getDataWatcher()
            .addObject(UNHAPPY, 0);
        v.getDataWatcher()
            .addObject(SLEEP_X, 0);
        v.getDataWatcher()
            .addObject(SLEEP_Y, Integer.MIN_VALUE);
        v.getDataWatcher()
            .addObject(SLEEP_Z, 0);
    }

    private static int packed(int type, int profession, int level, boolean finalized, boolean foreign) {
        return type & 15 | (profession & 63) << 4 | (level & 7) << 10 | (finalized ? 1 << 13 : 0)
            | (foreign ? 1 << 14 : 0);
    }

    private static int raw(Entity v) {
        return v.getDataWatcher()
            .getWatchableObjectInt(DATA);
    }

    public static int type(Entity v) {
        return raw(v) & 15;
    }

    public static int profession(Entity v) {
        return raw(v) >> 4 & 63;
    }

    public static int level(Entity v) {
        return Math.max(1, raw(v) >> 10 & 7);
    }

    public static boolean finalized(Entity v) {
        return (raw(v) & 1 << 13) != 0;
    }

    /** Another mod's villager (its own profession): 1.7.10's in all. */
    public static boolean foreign(Entity v) {
        return v instanceof EntityVillager && (raw(v) & 1 << 14) != 0;
    }

    public static String professionId(Entity v) {
        return Trades.profession(profession(v)).id;
    }

    public static String typeId(Entity v) {
        return Trades.type(type(v));
    }

    /** setVillagerData: a new profession forgets the trades. */
    public static void setData(EntityVillager v, int type, int profession, int level) {
        if (profession != profession(v)) {
            state(v).offers = null;
            v.setProfession(vanillaProfession(profession, v.getProfession()));
        }
        set(v, packed(type, profession, level, finalized(v), false));
    }

    private static void set(Entity v, int value) {
        v.getDataWatcher()
            .updateObject(DATA, value);
    }

    public static void setFinalized(Entity v, boolean finalized) {
        int r = raw(v);
        set(v, finalized ? r | 1 << 13 : r & ~(1 << 13));
    }

    private static void setForeign(EntityVillager v) {
        set(v, raw(v) | 1 << 14 | 1 << 13);
    }

    /** VillagerDataFix.upgradeData backwards: 1.7.10's profession of 26.3's (none and nitwit keep the old). */
    private static int vanillaProfession(int profession, int old) {
        switch (Trades.profession(profession).id) {
            case "farmer":
            case "fisherman":
            case "shepherd":
            case "fletcher":
                return 0;
            case "librarian":
            case "cartographer":
                return 1;
            case "cleric":
                return 2;
            case "armorer":
            case "weaponsmith":
            case "toolsmith":
                return 3;
            case "butcher":
            case "leatherworker":
                return 4;
            default:
                return old;
        }
    }

    /** VillagerData.getMinXpPerLevel. */
    public static int minXp(int level) {
        return canLevelUp(level) ? NEXT_LEVEL_XP_THRESHOLDS[level - 1] : 0;
    }

    /** VillagerData.getMaxXpPerLevel. */
    public static int maxXp(int level) {
        return canLevelUp(level) ? NEXT_LEVEL_XP_THRESHOLDS[level] : 0;
    }

    public static boolean canLevelUp(int level) {
        return level >= 1 && level < 5;
    }

    /** VillagerType.byBiome: vanilla's biomes by their 26.3 names; other mods' by their kind. */
    public static int typeOfBiome(World world, int x, int z) {
        BiomeGenBase b = com.futureold.worldgen.platform.Biomes3D.column(world, x, z);
        if (b == null) {
            return Trades.type("plains");
        }
        if (b.getClass()
            .getName()
            .startsWith("net.minecraft.")) {
            String t = data().biomes.get(String.valueOf(b.biomeID));
            return Trades.type(t == null ? "plains" : t);
        }
        if (BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.MESA)
            || BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.SANDY)
                && BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.HOT)) {
            return Trades.type("desert");
        }
        if (BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.JUNGLE)) {
            return Trades.type("jungle");
        }
        if (BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.SAVANNA)) {
            return Trades.type("savanna");
        }
        if (BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.SNOWY)) {
            return Trades.type("snow");
        }
        if (BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.SWAMP)) {
            return Trades.type("swamp");
        }
        if (BiomeDictionary.isBiomeOfType(b, BiomeDictionary.Type.CONIFEROUS)) {
            return Trades.type("taiga");
        }
        return Trades.type("plains");
    }

    /** EntityTypes' size (0.6 by 1.95) and BABY_DIMENSIONS (0.49 by 0.98). */
    public static void resize(EntityVillager v, boolean child) {
        EntityHoglin.resize(v, child ? 0.49F : 0.6F, child ? 0.98F : 1.95F);
    }

    /** finalizeVillagerType: once, the biome's type. */
    public static void finalizeType(EntityVillager v) {
        if (!finalized(v)) {
            int type = typeOfBiome(v.worldObj, MathHelper.floor_double(v.posX), MathHelper.floor_double(v.posZ));
            set(v, packed(type, profession(v), level(v), true, false));
        }
    }

    // ------------------------------------------------------------------ spawning, breeding, first tick

    /** finalizeSpawn (a spawn egg, or another mod's spawning): unemployed, the biome's type. */
    public static void onSpawnWithEgg(EntityVillager v) {
        State s = state(v);
        s.initialized = true;
        s.offers = null;
        set(v, packed(type(v), NONE, 1, false, false));
        finalizeType(v);
    }

    /** getBreedOffspring: unemployed, of the biome's type half the time, else of either parent's. */
    public static void breed(EntityVillager parent, EntityVillager partner, EntityVillager baby) {
        double roll = parent.getRNG()
            .nextDouble();
        int type;
        if (roll < 0.5D) {
            type = typeOfBiome(parent.worldObj, MathHelper.floor_double(parent.posX),
                MathHelper.floor_double(parent.posZ));
        } else if (roll < 0.75D) {
            type = type(parent);
        } else {
            type = type(partner);
        }
        State s = state(baby);
        s.initialized = true;
        s.offers = null;
        set(baby, packed(type, NONE, 1, true, false));
    }

    /** First tick of a villager not from an egg: unemployed of its biome's type, unless another mod's. */
    private static void initialize(EntityVillager v) {
        State s = state(v);
        s.initialized = true;
        if (s.loaded || finalized(v)) {
            return;
        }
        if (v.getProfession() >= 5) {
            setForeign(v);
            return;
        }
        set(v, packed(type(v), NONE, 1, false, false));
        finalizeType(v);
    }

    // ------------------------------------------------------------------ ticks

    /** tick: the head shake counts down; the gossip decays daily (server). */
    public static void onUpdate(EntityVillager v) {
        if (v.worldObj.isRemote) {
            // Asleep it lies along the whole bed, so draw it whenever in range
            v.ignoreFrustumCheck = isSleeping(v);
            return;
        }
        State s = state(v);
        if (!s.initialized) {
            initialize(v);
        }
        if (foreign(v)) {
            return;
        }
        int unhappy = getUnhappyCounter(v);
        if (unhappy > 0) {
            setUnhappyCounter(v, unhappy - 1);
        }
        long time = v.worldObj.getTotalWorldTime();
        if (s.lastGossipDecayTime == 0L) {
            s.lastGossipDecayTime = time;
        } else if (time >= s.lastGossipDecayTime + 24000L) {
            s.gossips.decay();
            s.lastGossipDecayTime = time;
        }
        // ageBoundaryReached: a baby grown up has an adult's brain
        if (s.wasChild != v.isChild()) {
            s.wasChild = v.isChild();
            refreshBrain(v);
        }
        // LivingEntity.tick: its bed gone, it wakes
        if (isSleeping(v) && !checkBedExists(v)) {
            stopSleeping(v);
        }
        pickUpItems(v);
    }

    /** The villager's brain (made on first use). */
    public static com.futureold.entity.ai.brain.Brain<EntityVillager> brain(EntityVillager v) {
        State s = state(v);
        if (s.brain == null) {
            s.wasChild = v.isChild();
            s.brain = VillagerAi.makeBrain(v);
            VillagerAi.startSchedule(v);
        }
        return s.brain;
    }

    /** refreshBrain: a new brain of its profession and age, with the memories saved of the old. */
    public static void refreshBrain(EntityVillager v) {
        State s = state(v);
        if (s.brain == null) {
            brain(v);
            return;
        }
        com.futureold.entity.ai.brain.Brain<EntityVillager> old = s.brain;
        old.stopAll(v.worldObj, v);
        net.minecraft.nbt.NBTTagCompound packed = old.save();
        s.brain = VillagerAi.makeBrain(v);
        s.brain.load(packed);
        VillagerAi.startSchedule(v);
    }

    /** customServerAiStep: its brain; the trade's gossip and happy particles; trading stops with no offers. */
    public static void serverAiStep(EntityVillager v) {
        State s = state(v);
        brain(v).tick(v.worldObj, v);
        if (s.lastTradedPlayer != null) {
            onReputationEvent(v, Reputation.TRADE, s.lastTradedPlayer);
            v.worldObj.setEntityState(v, (byte) 14);
            s.lastTradedPlayer = null;
        }
        if ((s.offers == null || s.offers.isEmpty()) && v.isTrading()) {
            stopTrading(v);
        }
        if (v.getRNG()
            .nextInt(100) == 0) {
            // In a raid going on it sweats (26.3's entity event 42: a mod's level event with its id)
            Raid raid = Raids.getRaidAt(
                v.worldObj,
                MathHelper.floor_double(v.posX),
                MathHelper.floor_double(v.posY),
                MathHelper.floor_double(v.posZ));
            if (raid != null && raid.isActive() && !raid.isOver()) {
                v.worldObj.playAuxSFX(
                    Raids.VILLAGER_SWEAT,
                    MathHelper.floor_double(v.posX),
                    MathHelper.floor_double(v.posY),
                    MathHelper.floor_double(v.posZ),
                    v.getEntityId());
            }
        }
    }

    public static int getUnhappyCounter(Entity v) {
        return v.getDataWatcher()
            .getWatchableObjectInt(UNHAPPY);
    }

    public static void setUnhappyCounter(Entity v, int value) {
        v.getDataWatcher()
            .updateObject(UNHAPPY, value);
    }

    private static void setUnhappy(EntityVillager v) {
        setUnhappyCounter(v, 40);
        if (!v.worldObj.isRemote) {
            makeSound(v, "entity.villager.no");
        }
    }

    public static void makeSound(EntityLivingBase v, String sound) {
        float pitch = (v.getRNG()
            .nextFloat()
            - v.getRNG()
                .nextFloat())
            * 0.2F + (v.isChild() ? 1.5F : 1.0F);
        v.playSound(FutureOld.MOD_ID + ":" + sound, 1.0F, pitch);
    }

    // ------------------------------------------------------------------ interaction

    /** Right-click: a baby or a villager with no offers shakes its head, else it trades. */
    public static boolean interact(EntityVillager v, EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && (held.getItem() == Items.spawn_egg
            || held.getItem() == Items.name_tag && held.hasDisplayName())) {
            return false;
        }
        if (!v.isEntityAlive() || v.isTrading() || isSleeping(v)) {
            return false;
        }
        if (v.isChild()) {
            setUnhappy(v);
            return true;
        }
        if (!v.worldObj.isRemote) {
            boolean noOffers = getOffers(v).isEmpty();
            if (noOffers) {
                setUnhappy(v);
            }
            TradeStats.talked(player);
            if (noOffers) {
                return true;
            }
            startTrading(v, player);
        }
        return true;
    }

    private static void startTrading(EntityVillager v, EntityPlayer player) {
        updateSpecialPrices(v, player);
        setTradingPlayer(v, player);
        openTradingScreen(v, player, level(v), getVillagerXp(v), true, true);
    }

    /** Merchant.openTradingScreen: the screen and then the offers. */
    public static void openTradingScreen(Entity merchant, EntityPlayer player, int level, int xp, boolean progress,
        boolean restock) {
        player.openGui(FutureOld.instance, GUI, merchant.worldObj, merchant.getEntityId(), 0, 0);
        if (player.openContainer instanceof ContainerMerchant && player instanceof EntityPlayerMP) {
            MerchantOffers offers = ((ContainerMerchant) player.openContainer).getOffers();
            if (!offers.isEmpty()) {
                SignNet.sendMerchantOffers(
                    (EntityPlayerMP) player,
                    player.openContainer.windowId,
                    offers,
                    level,
                    xp,
                    progress,
                    restock);
            }
        }
    }

    /** Sets the trading player and clears special prices when the player leaves. */
    public static void setTradingPlayer(EntityVillager v, EntityPlayer player) {
        v.setCustomer(player);
        if (player == null) {
            resetSpecialPrices(v);
        }
    }

    private static void stopTrading(EntityVillager v) {
        setTradingPlayer(v, null);
        resetSpecialPrices(v);
    }

    /** Merchant.stillValid: its player, alive, its box within the player's reach (3) and 4 more of its eyes. */
    public static boolean stillValid(Entity merchant, EntityPlayer tradingPlayer, EntityPlayer player) {
        if (tradingPlayer != player || !merchant.isEntityAlive()) {
            return false;
        }
        AxisAlignedBB b = merchant.boundingBox;
        double ex = player.posX;
        double ey = player.posY + player.getEyeHeight();
        double ez = player.posZ;
        double dx = Math.max(Math.max(b.minX - ex, ex - b.maxX), 0.0D);
        double dy = Math.max(Math.max(b.minY - ey, ey - b.maxY), 0.0D);
        double dz = Math.max(Math.max(b.minZ - ez, ez - b.maxZ), 0.0D);
        return dx * dx + dy * dy + dz * dz < 7.0D * 7.0D;
    }

    // ------------------------------------------------------------------ offers

    public static MerchantOffers getOffers(EntityVillager v) {
        State s = state(v);
        if (s.offers == null) {
            s.offers = new MerchantOffers();
            updateTrades(v);
        }
        return s.offers;
    }

    /** updateTrades: the trades of its profession's set of its level. */
    private static void updateTrades(EntityVillager v) {
        String key = Trades.profession(profession(v)).trades.get(String.valueOf(level(v)));
        if (key != null) {
            Trades.addOffersFromTradeSet(v.getRNG(), typeId(v), state(v).offers, key, v);
            EntityPlayer p = v.getCustomer();
            if (p != null) {
                updateSpecialPrices(v, p);
            }
        }
    }

    /** notifyTrade: a use, the ambient sound held off, the experience. */
    public static void notifyTrade(EntityVillager v, MerchantOffer offer) {
        offer.increaseUses();
        v.livingSoundTime = -v.getTalkInterval();
        rewardTradeXp(v, offer);
    }

    /** notifyTradeUpdated: yes or no to the result, at most a second apart. */
    public static void notifyTradeUpdated(EntityLivingBase v, ItemStack stack, String yes, String no) {
        if (!v.worldObj.isRemote && ((net.minecraft.entity.EntityLiving) v).livingSoundTime
            > -((net.minecraft.entity.EntityLiving) v).getTalkInterval() + 20) {
            ((net.minecraft.entity.EntityLiving) v).livingSoundTime = -((net.minecraft.entity.EntityLiving) v)
                .getTalkInterval();
            makeSound(v, stack != null ? yes : no);
        }
    }

    /** rewardTradeXp: 3 to 6 experience (5 more on a new level, with Regeneration). */
    private static void rewardTradeXp(EntityVillager v, MerchantOffer offer) {
        State s = state(v);
        int popXp = 3 + v.getRNG()
            .nextInt(4);
        s.xp += offer.getXp();
        s.lastTradedPlayer = v.getCustomer();
        if (shouldIncreaseLevel(v)) {
            if (!v.worldObj.isRemote) {
                setData(v, type(v), profession(v), level(v) + 1);
                updateTrades(v);
                v.addPotionEffect(new PotionEffect(Potion.regeneration.id, 200, 0));
            }
            popXp += 5;
        }
        if (offer.shouldRewardExp()) {
            v.worldObj.spawnEntityInWorld(new EntityXPOrb(v.worldObj, v.posX, v.posY + 0.5D, v.posZ, popXp));
        }
    }

    private static boolean shouldIncreaseLevel(EntityVillager v) {
        int level = level(v);
        return canLevelUp(level) && state(v).xp >= maxXp(level);
    }

    public static int getVillagerXp(EntityVillager v) {
        return state(v).xp;
    }

    // ------------------------------------------------------------------ restocking (WorkAtPoi)

    public static void restock(EntityVillager v) {
        State s = state(v);
        updateDemand(v);
        for (MerchantOffer offer : getOffers(v)) {
            offer.resetUses();
        }
        EntityPlayer p = v.getCustomer();
        if (p != null) {
            updateSpecialPrices(v, p);
        }
        s.lastRestockGameTime = v.worldObj.getTotalWorldTime();
        s.numberOfRestocksToday++;
    }

    private static boolean needsToRestock(EntityVillager v) {
        for (MerchantOffer offer : getOffers(v)) {
            if (offer.needsRestock()) {
                return true;
            }
        }
        return false;
    }

    private static boolean allowedToRestock(EntityVillager v) {
        State s = state(v);
        return s.numberOfRestocksToday == 0
            || s.numberOfRestocksToday < 2 && v.worldObj.getTotalWorldTime() > s.lastRestockGameTime + 2400L;
    }

    /** Whether it may restock: half a day since the last, or a new day. */
    public static boolean shouldRestock(EntityVillager v) {
        State s = state(v);
        long gameTime = v.worldObj.getTotalWorldTime();
        boolean isNewDay = gameTime > s.lastRestockGameTime + 12000L;
        long currentDay = v.worldObj.getWorldTime() / 24000L;
        isNewDay |= s.lastRestockCheckDay > 0L && currentDay > s.lastRestockCheckDay;
        s.lastRestockCheckDay = currentDay;
        if (isNewDay) {
            s.lastRestockGameTime = gameTime;
            catchUpDemand(v);
            s.numberOfRestocksToday = 0;
        }
        return allowedToRestock(v) && needsToRestock(v);
    }

    private static void catchUpDemand(EntityVillager v) {
        int missed = 2 - state(v).numberOfRestocksToday;
        if (missed > 0) {
            for (MerchantOffer offer : getOffers(v)) {
                offer.resetUses();
            }
        }
        for (int i = 0; i < missed; i++) {
            updateDemand(v);
        }
        EntityPlayer p = v.getCustomer();
        if (p != null) {
            updateSpecialPrices(v, p);
        }
    }

    private static void updateDemand(EntityVillager v) {
        for (MerchantOffer offer : getOffers(v)) {
            offer.updateDemand();
        }
    }

    /** playWorkSound: its profession's. */
    public static void playWorkSound(EntityVillager v) {
        String id = professionId(v);
        if (!"none".equals(id) && !"nitwit".equals(id)) {
            makeSound(v, "entity.villager.work_" + id);
        }
    }

    // ------------------------------------------------------------------ prices and gossip

    private static void resetSpecialPrices(EntityVillager v) {
        if (!v.worldObj.isRemote && state(v).offers != null) {
            for (MerchantOffer offer : state(v).offers) {
                offer.resetSpecialPriceDiff();
            }
        }
    }

    /** Adjusts prices by the player's reputation and hero discount and sends them. */
    private static void updateSpecialPrices(EntityVillager v, EntityPlayer player) {
        resetSpecialPrices(v);
        int reputation = state(v).gossips.getReputation(player.getUniqueID());
        int hero = HeroOfTheVillage.amplifier(player);
        double heroModifier = hero < 0 ? 0.0D : 0.3F + 0.0625F * hero;
        MerchantOffers offers = getOffers(v);
        for (MerchantOffer offer : offers) {
            if (reputation != 0) {
                offer.addToSpecialPriceDiff(-MathHelper.floor_float(reputation * offer.getPriceMultiplier()));
            }
            if (heroModifier > 0.0D) {
                int costReduction = (int) Math.floor(heroModifier * offer.getBaseCostA().stackSize);
                offer.addToSpecialPriceDiff(-Math.max(costReduction, 1));
            }
        }
        EntityPlayer trading = v.getCustomer();
        if (trading instanceof EntityPlayerMP && !offers.isEmpty()
            && trading.openContainer instanceof ContainerMerchant) {
            ((ContainerMerchant) trading.openContainer).updateSellItem();
            SignNet.sendMerchantOffers(
                (EntityPlayerMP) trading,
                trading.openContainer.windowId,
                offers,
                level(v),
                getVillagerXp(v),
                true,
                true);
        }
    }

    /** ReputationEventType. */
    public enum Reputation {
        ZOMBIE_VILLAGER_CURED, TRADE, VILLAGER_HURT, VILLAGER_KILLED
    }

    /** onReputationEventFrom. */
    public static void onReputationEvent(EntityVillager v, Reputation type, Entity source) {
        Gossips g = state(v).gossips;
        switch (type) {
            case ZOMBIE_VILLAGER_CURED:
                g.add(source.getUniqueID(), Gossips.Type.MAJOR_POSITIVE, 20);
                g.add(source.getUniqueID(), Gossips.Type.MINOR_POSITIVE, 25);
                break;
            case TRADE:
                g.add(source.getUniqueID(), Gossips.Type.TRADING, 2);
                break;
            case VILLAGER_HURT:
                g.add(source.getUniqueID(), Gossips.Type.MINOR_NEGATIVE, 25);
                break;
            case VILLAGER_KILLED:
                g.add(source.getUniqueID(), Gossips.Type.MAJOR_NEGATIVE, 25);
                break;
        }
        EntityPlayer p = v.getCustomer();
        if (p != null && p.getUniqueID()
            .equals(source.getUniqueID())) {
            updateSpecialPrices(v, p);
        }
    }

    /** setLastHurtByMob: the gossip of being hurt, angry particles for a player. */
    public static void hurtBy(EntityVillager v, EntityLivingBase attacker) {
        if (attacker != null && !v.worldObj.isRemote) {
            onReputationEvent(v, Reputation.VILLAGER_HURT, attacker);
            if (v.isEntityAlive() && attacker instanceof EntityPlayer) {
                v.worldObj.setEntityState(v, (byte) 13);
            }
        }
    }

    /** On death, nearby villagers remember the killer and its job site is freed. */
    public static void onDeath(EntityVillager v, DamageSource source) {
        if (v.worldObj.isRemote) {
            return;
        }
        Entity murderer = source.getEntity();
        java.util.Optional<com.futureold.entity.ai.brain.NearestVisibleLivingEntities> witnesses = brain(v)
            .getMemory(com.futureold.entity.ai.brain.Memory.NEAREST_VISIBLE_LIVING_ENTITIES);
        if (murderer != null && witnesses.isPresent()) {
            for (net.minecraft.entity.EntityLivingBase w : witnesses.get()
                .findAll(e -> e instanceof EntityVillager && !foreign(e))) {
                onReputationEvent((EntityVillager) w, Reputation.VILLAGER_KILLED, murderer);
            }
        }
        VillagerAi.releaseAllPois(v);
        stopTrading(v);
        // LivingEntity.die: its bed free again
        if (isSleeping(v)) {
            stopSleeping(v);
        }
    }

    /** thunderHit: a witch, not on peaceful. */
    public static boolean struckByLightning(EntityVillager v) {
        if (v.worldObj.difficultySetting == EnumDifficulty.PEACEFUL || v.isDead) {
            return false;
        }
        EntityWitch witch = new EntityWitch(v.worldObj);
        witch.onSpawnWithEgg(null);
        witch.func_110163_bv();
        VillagerAi.releaseAllPois(v);
        Conversion.single(v, witch, false);
        return true;
    }

    // ------------------------------------------------------------------ sleeping (LivingEntity, Villager)

    public static boolean isSleeping(Entity v) {
        return v.getDataWatcher()
            .getWatchableObjectInt(SLEEP_Y) != Integer.MIN_VALUE;
    }

    /** getSleepingPos, or null. */
    public static int[] sleepingPos(Entity v) {
        if (!isSleeping(v)) {
            return null;
        }
        net.minecraft.entity.DataWatcher w = v.getDataWatcher();
        return new int[] { w.getWatchableObjectInt(SLEEP_X), w.getWatchableObjectInt(SLEEP_Y),
            w.getWatchableObjectInt(SLEEP_Z) };
    }

    private static boolean checkBedExists(EntityVillager v) {
        int[] p = sleepingPos(v);
        return p != null && v.worldObj.getBlock(p[0], p[1], p[2]) instanceof net.minecraft.block.BlockBed;
    }

    /** Lies down on the bed and marks it occupied. */
    public static boolean startSleeping(EntityVillager v, int x, int y, int z) {
        if (!(v.worldObj.getBlock(x, y, z) instanceof net.minecraft.block.BlockBed)) {
            return false;
        }
        if (v.ridingEntity != null) {
            v.mountEntity(null);
        }
        v.setPosition(x + 0.5D, y + 0.5625D + 0.125D, z + 0.5D);
        net.minecraft.block.BlockBed.func_149979_a(v.worldObj, x, y, z, true);
        net.minecraft.entity.DataWatcher w = v.getDataWatcher();
        w.updateObject(SLEEP_X, x);
        w.updateObject(SLEEP_Y, y);
        w.updateObject(SLEEP_Z, z);
        EntityHoglin.resize(v, 0.2F, 0.2F);
        v.motionX = v.motionY = v.motionZ = 0.0D;
        return true;
    }

    /** Frees the bed and stands the villager beside it. */
    public static void stopSleeping(EntityVillager v) {
        int[] p = sleepingPos(v);
        World world = v.worldObj;
        if (p != null && world.blockExists(p[0], p[1], p[2])
            && world.getBlock(p[0], p[1], p[2]) instanceof net.minecraft.block.BlockBed) {
            net.minecraft.block.BlockBed.func_149979_a(world, p[0], p[1], p[2], false);
            net.minecraft.util.ChunkCoordinates c = net.minecraft.block.BlockBed.func_149977_a(world, p[0], p[1], p[2], 0);
            double sx, sy, sz;
            if (c != null) {
                sx = c.posX + 0.5D;
                sy = c.posY + 0.1D;
                sz = c.posZ + 0.5D;
            } else {
                sx = p[0] + 0.5D;
                sy = p[1] + 1.1D;
                sz = p[2] + 0.5D;
            }
            double dx = p[0] + 0.5D - sx;
            double dz = p[2] + 0.5D - sz;
            v.rotationYaw = MathHelper.wrapAngleTo180_float((float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F);
            v.rotationPitch = 0.0F;
            v.setPosition(sx, sy, sz);
        }
        v.getDataWatcher()
            .updateObject(SLEEP_Y, Integer.MIN_VALUE);
        resize(v, v.isChild());
        if (!world.isRemote) {
            brain(v).setMemory(com.futureold.entity.ai.brain.Memory.LAST_WOKEN, world.getTotalWorldTime());
        }
    }

    // ------------------------------------------------------------------ inventory and food (InventoryCarrier)

    private static boolean sameStack(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getItemDamage() == b.getItemDamage()
            && ItemStack.areItemStackTagsEqual(a, b);
    }

    /** SimpleContainer.canAddItem. */
    public static boolean canAddItem(EntityVillager v, ItemStack stack) {
        for (ItemStack s : state(v).inventory) {
            if (s == null || sameStack(s, stack) && s.stackSize < s.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    /** SimpleContainer.addItem: into the stacks of its kind, then empty slots; what is left, or null. */
    public static ItemStack addItem(EntityVillager v, ItemStack stack) {
        ItemStack[] inv = state(v).inventory;
        ItemStack rest = stack.copy();
        for (ItemStack s : inv) {
            if (s != null && sameStack(s, rest)) {
                int move = Math.min(s.getMaxStackSize() - s.stackSize, rest.stackSize);
                if (move > 0) {
                    s.stackSize += move;
                    rest.stackSize -= move;
                    if (rest.stackSize <= 0) {
                        return null;
                    }
                }
            }
        }
        for (int i = 0; i < inv.length; i++) {
            if (inv[i] == null) {
                inv[i] = rest;
                return null;
            }
        }
        return rest;
    }

    /** countItem of an item (any damage: -1). */
    public static int countItem(EntityVillager v, net.minecraft.item.Item item, int damage) {
        int n = 0;
        for (ItemStack s : state(v).inventory) {
            if (s != null && s.getItem() == item && (damage < 0 || s.getItemDamage() == damage)) {
                n += s.stackSize;
            }
        }
        return n;
    }

    public static ItemStack findItem(EntityVillager v, net.minecraft.item.Item item, int damage) {
        for (ItemStack s : state(v).inventory) {
            if (s != null && s.getItem() == item && (damage < 0 || s.getItemDamage() == damage)) {
                return s;
            }
        }
        return null;
    }

    /** The stacks used up gone. */
    public static void cleanInventory(EntityVillager v) {
        ItemStack[] inv = state(v).inventory;
        for (int i = 0; i < inv.length; i++) {
            if (inv[i] != null && inv[i].stackSize <= 0) {
                inv[i] = null;
            }
        }
    }

    /** removeItemType: up to that many of an item. */
    private static void removeItemType(EntityVillager v, net.minecraft.item.Item item, int count) {
        ItemStack[] inv = state(v).inventory;
        for (int i = 0; i < inv.length && count > 0; i++) {
            if (inv[i] != null && inv[i].getItem() == item) {
                int take = Math.min(count, inv[i].stackSize);
                inv[i].stackSize -= take;
                count -= take;
                if (inv[i].stackSize <= 0) {
                    inv[i] = null;
                }
            }
        }
    }

    /** VILLAGER_FOOD: its nutrition, or 0. */
    public static int nutrition(ItemStack s) {
        if (s == null) {
            return 0;
        }
        for (Map.Entry<String, Integer> e : data().food.entrySet()) {
            if (com.futureold.content.Refs.matchesAny(Collections.singletonList(e.getKey()), s)) {
                return e.getValue();
            }
        }
        return 0;
    }

    public static boolean isFood(ItemStack s) {
        return nutrition(s) > 0;
    }

    private static int countFoodPointsInInventory(EntityVillager v) {
        int points = 0;
        for (ItemStack s : state(v).inventory) {
            points += s == null ? 0 : s.stackSize * nutrition(s);
        }
        return points;
    }

    /** canBreed: 12 food points (eaten and carried), awake, of age 0. */
    public static boolean canBreed(EntityVillager v) {
        return state(v).foodLevel + countFoodPointsInInventory(v) >= 12 && !isSleeping(v) && v.getGrowingAge() == 0;
    }

    public static boolean hasExcessFood(EntityVillager v) {
        return countFoodPointsInInventory(v) >= 24;
    }

    public static boolean wantsMoreFood(EntityVillager v) {
        return countFoodPointsInInventory(v) < 12;
    }

    /** eatAndDigestFood: eats until its food level is 12, then uses 12. */
    public static void eatAndDigestFood(EntityVillager v) {
        State s = state(v);
        if (s.foodLevel < 12) {
            outer: for (int i = 0; i < s.inventory.length; i++) {
                ItemStack st = s.inventory[i];
                int n = nutrition(st);
                if (n <= 0) {
                    continue;
                }
                while (st.stackSize > 0) {
                    s.foodLevel += n;
                    st.stackSize--;
                    if (s.foodLevel >= 12) {
                        break outer;
                    }
                }
            }
            cleanInventory(v);
        }
        s.foodLevel -= 12;
    }

    /** WorkAtComposter.makeBread: with 36 bread or fewer, up to 3 of its wheat by 3. */
    public static void makeBread(EntityVillager v) {
        if (countItem(v, net.minecraft.init.Items.bread, -1) > 36) {
            return;
        }
        int bread = Math.min(3, countItem(v, net.minecraft.init.Items.wheat, -1) / 3);
        if (bread != 0) {
            removeItemType(v, net.minecraft.init.Items.wheat, bread * 3);
            ItemStack rest = addItem(v, new ItemStack(net.minecraft.init.Items.bread, bread));
            if (rest != null) {
                v.entityDropItem(rest, 0.5F);
            }
        }
    }

    private static java.util.List<String> beetrootSeedRefs;

    /** WorkAtComposter's composted items besides wheat seeds: beetroot seeds. */
    public static java.util.List<String> beetrootSeeds() {
        if (beetrootSeedRefs == null) {
            java.util.List<String> l = new java.util.ArrayList<>();
            for (String r : data().plantable) {
                if (r.contains("beetroot_seeds")) {
                    l.add(r);
                }
            }
            beetrootSeedRefs = l;
        }
        return beetrootSeedRefs;
    }

    /** hasFarmSeeds: villager_plantable_seeds. */
    public static boolean hasFarmSeeds(EntityVillager v) {
        for (ItemStack s : state(v).inventory) {
            if (s != null && com.futureold.content.Refs.matchesAny(data().plantable, s)) {
                return true;
            }
        }
        return false;
    }

    /** HarvestFarmland's planting: the first seed it has, its crop placed (CROP_PLANTED's sound). */
    public static void plantSeed(EntityVillager v, int x, int y, int z) {
        ItemStack[] inv = state(v).inventory;
        for (int i = 0; i < inv.length; i++) {
            ItemStack s = inv[i];
            if (s != null && com.futureold.content.Refs.matchesAny(data().plantable, s)
                && s.getItem() instanceof net.minecraftforge.common.IPlantable) {
                net.minecraftforge.common.IPlantable plant = (net.minecraftforge.common.IPlantable) s.getItem();
                v.worldObj.setBlock(x, y, z, plant.getPlant(v.worldObj, x, y, z),
                    plant.getPlantMetadata(v.worldObj, x, y, z), 3);
                v.worldObj.playSoundEffect(x, y, z, FutureOld.MOD_ID + ":item.crop.plant", 1.0F, 1.0F);
                s.stackSize--;
                if (s.stackSize <= 0) {
                    inv[i] = null;
                }
                return;
            }
        }
    }

    /** VillagerProfession.requestedItems: the farmer's. */
    public static java.util.List<String> requestedItems(EntityVillager v) {
        return "farmer".equals(professionId(v)) ? data().farmer_requested : Collections.<String>emptyList();
    }

    /** wantsToPickUp: villager_picks_up, its food, its profession's requested items, where it has room. */
    public static boolean wantsToPickUp(EntityVillager v, ItemStack s) {
        return (com.futureold.content.Refs.matchesAny(data().picks_up, s) || isFood(s)
            || com.futureold.content.Refs.matchesAny(requestedItems(v), s)) && canAddItem(v, s);
    }

    /** Mob.aiStep's pickup (mobGriefing): the items it wants about it (1 each way, its height) into its inventory. */
    @SuppressWarnings("unchecked")
    private static void pickUpItems(EntityVillager v) {
        if (!v.isEntityAlive() || !v.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing")) {
            return;
        }
        for (net.minecraft.entity.item.EntityItem item : (List<net.minecraft.entity.item.EntityItem>) v.worldObj
            .getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class, v.boundingBox.expand(1.0D, 0.0D, 1.0D))) {
            ItemStack s = item.getEntityItem();
            if (item.isDead || s == null || item.delayBeforeCanPickup > 0 || !wantsToPickUp(v, s)) {
                continue;
            }
            int count = s.stackSize;
            ItemStack rest = addItem(v, s);
            int taken = count - (rest == null ? 0 : rest.stackSize);
            v.onItemPickup(item, taken);
            if (rest == null) {
                item.setDead();
            } else {
                s.stackSize = rest.stackSize;
            }
        }
    }

    // ------------------------------------------------------------------ iron golems (Villager, SpawnUtil)

    /** wantsToSpawnGolem: slept within a day, no golem seen lately. */
    public static boolean wantsToSpawnGolem(EntityVillager v, long time) {
        com.futureold.entity.ai.brain.Brain<EntityVillager> b = brain(v);
        java.util.Optional<Long> slept = b.getMemory(com.futureold.entity.ai.brain.Memory.LAST_SLEPT);
        return slept.isPresent() && v.worldObj.getTotalWorldTime() - slept.get() < 24000L
            && !b.hasMemoryValue(com.futureold.entity.ai.brain.Memory.GOLEM_DETECTED_RECENTLY);
    }

    /** spawnGolemIfNeeded: so many villagers within 10 wanting one (5 counted at most) call an iron golem. */
    @SuppressWarnings("unchecked")
    public static void spawnGolemIfNeeded(EntityVillager v, long time, int needed) {
        if (!wantsToSpawnGolem(v, time)) {
            return;
        }
        List<EntityVillager> near = v.worldObj
            .getEntitiesWithinAABB(EntityVillager.class, v.boundingBox.expand(10.0D, 10.0D, 10.0D));
        int wanting = 0;
        for (EntityVillager o : near) {
            if (!foreign(o) && wantsToSpawnGolem(o, time) && ++wanting >= 5) {
                break;
            }
        }
        if (wanting >= needed && trySpawnGolem(v)) {
            for (EntityVillager o : near) {
                if (!foreign(o)) {
                    VillagerAi.golemDetected(o);
                }
            }
        }
    }

    /** SpawnUtil.trySpawnMob(IRON_GOLEM, 10 tries, 8 about, 6 up and down, LEGACY_IRON_GOLEM). */
    private static boolean trySpawnGolem(EntityVillager v) {
        World w = v.worldObj;
        int bx = MathHelper.floor_double(v.posX), by = MathHelper.floor_double(v.posY),
            bz = MathHelper.floor_double(v.posZ);
        for (int i = 0; i < 10; i++) {
            int x = bx + v.getRNG()
                .nextInt(17) - 8;
            int z = bz + v.getRNG()
                .nextInt(17) - 8;
            int y = by + 6;
            net.minecraft.block.Block above = w.getBlock(x, y, z);
            boolean found = false;
            for (int dy = 6; dy >= -6; dy--) {
                y--;
                net.minecraft.block.Block current = w.getBlock(x, y, z);
                if (legacyIronGolemCanSpawnOn(w, x, y, z, current, above)) {
                    y++;
                    found = true;
                    break;
                }
                above = current;
            }
            if (!found) {
                continue;
            }
            net.minecraft.entity.monster.EntityIronGolem golem = new net.minecraft.entity.monster.EntityIronGolem(w);
            golem.setLocationAndAngles(x + 0.5D, y, z + 0.5D, v.getRNG()
                .nextFloat() * 360.0F, 0.0F);
            if (golemSpawnObstruction(w, golem, x, y, z)) {
                w.spawnEntityInWorld(golem);
                golem.playLivingSound();
                return true;
            }
        }
        return false;
    }

    /** SpawnUtil.Strategy.LEGACY_IRON_GOLEM: a solid block (or powder snow) not of glass, leaves and such, open above. */
    private static boolean legacyIronGolemCanSpawnOn(World w, int x, int y, int z, net.minecraft.block.Block b,
        net.minecraft.block.Block above) {
        if (b == net.minecraft.init.Blocks.web || b == net.minecraft.init.Blocks.cactus
            || b == net.minecraft.init.Blocks.glass_pane || b == net.minecraft.init.Blocks.stained_glass_pane
            || b == net.minecraft.init.Blocks.stained_glass || b instanceof net.minecraft.block.BlockLeavesBase
            || b == com.futureold.block.ModBlocks.get("conduit") || b == net.minecraft.init.Blocks.ice
            || b == net.minecraft.init.Blocks.tnt || b == net.minecraft.init.Blocks.glowstone
            || b == net.minecraft.init.Blocks.beacon || b == com.futureold.block.ModBlocks.get("sea_lantern")
            || b == com.futureold.block.ModBlocks.get("tinted_glass") || b == net.minecraft.init.Blocks.glass) {
            return false;
        }
        boolean openAbove = above.isAir(w, x, y + 1, z) || above.getMaterial()
            .isLiquid();
        return openAbove && (b.getMaterial()
            .isSolid() || b == com.futureold.block.ModBlocks.get("powder_snow"));
    }

    /** IronGolem.checkSpawnObstruction: standing on something, the place and two above empty, nothing in the way. */
    private static boolean golemSpawnObstruction(World w, net.minecraft.entity.monster.EntityIronGolem golem, int x, int y,
        int z) {
        if (!World.doesBlockHaveSolidTopSurface(w, x, y - 1, z)) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            net.minecraft.block.Block b = w.getBlock(x, y + i, z);
            if (b.isNormalCube() || b.getMaterial()
                .isLiquid() || b.canProvidePower()) {
                return false;
            }
        }
        return w.checkNoEntityCollision(golem.boundingBox) && w.getCollidingBoundingBoxes(golem, golem.boundingBox)
            .isEmpty();
    }

    // ------------------------------------------------------------------ gossip between villagers

    /** gossip: a minute apart for both, it hears up to 10 of the other's gossips; 5 agreeing call a golem. */
    public static void gossip(EntityVillager v, EntityVillager target, long time) {
        State s = state(v);
        State t = state(target);
        if ((time < s.lastGossipTime || time >= s.lastGossipTime + 1200L)
            && (time < t.lastGossipTime || time >= t.lastGossipTime + 1200L)) {
            int heard = s.gossips.transferFrom(t.gossips, v.getRNG(), 10);
            s.lastGossipTime = time;
            t.lastGossipTime = time;
            spawnGolemIfNeeded(v, time, 5);
            EntityPlayer p = v.getCustomer();
            if (p != null && heard > 0) {
                updateSpecialPrices(v, p);
            }
        }
    }

    // ------------------------------------------------------------------ gifts to a hero

    /** dropFromGiftLootTable: one of its profession's gifts (a baby's, the unemployed's), or null. */
    public static ItemStack giftFor(EntityVillager v) {
        String id = professionId(v);
        String table = v.isChild() ? "baby" : data().gifts.containsKey(id) ? id : "unemployed";
        List<Gift> entries = data().gifts.get(table);
        if (entries == null || entries.isEmpty()) {
            return null;
        }
        int total = 0;
        for (Gift g : entries) {
            total += g.weight;
        }
        int roll = v.getRNG()
            .nextInt(Math.max(1, total));
        for (Gift g : entries) {
            roll -= g.weight;
            if (roll < 0) {
                if (g.item == null) {
                    return null;
                }
                int count = g.min + v.getRNG()
                    .nextInt(g.max - g.min + 1);
                return count <= 0 ? null : com.futureold.content.Refs.stack(g.item, count);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ name and sounds

    /** getTypeName: its profession's name (the unemployed's "Villager"). */
    public static String typeName(Entity v) {
        return StatCollector.translateToLocal(FutureOld.MOD_ID + ".villager." + professionId(v));
    }

    public static String ambientSound(EntityVillager v) {
        return FutureOld.MOD_ID + (v.isTrading() ? ":entity.villager.trade" : ":entity.villager.ambient");
    }

    // ------------------------------------------------------------------ save

    public static void write(EntityVillager v, NBTTagCompound tag) {
        State s = state(v);
        NBTTagCompound d = new NBTTagCompound();
        d.setString("type", "minecraft:" + typeId(v));
        d.setString("profession", "minecraft:" + professionId(v));
        d.setInteger("level", level(v));
        tag.setTag("VillagerData", d);
        tag.setBoolean("VillagerDataFinalized", finalized(v));
        if (s.offers != null) {
            tag.setTag("Offers", s.offers.save());
        } else {
            tag.removeTag("Offers");
        }
        tag.setTag("Gossips", s.gossips.save());
        tag.setInteger("Xp", s.xp);
        tag.setLong("LastRestock", s.lastRestockGameTime);
        tag.setLong("LastGossipDecay", s.lastGossipDecayTime);
        tag.setInteger("RestocksToday", s.numberOfRestocksToday);
        tag.setByte("FoodLevel", (byte) s.foodLevel);
        net.minecraft.nbt.NBTTagList inv = new net.minecraft.nbt.NBTTagList();
        for (ItemStack st : s.inventory) {
            if (st != null) {
                inv.appendTag(st.writeToNBT(new NBTTagCompound()));
            }
        }
        tag.setTag("Inventory", inv);
        tag.setTag("Brain", brain(v).save());
        // Without the saved bed a villager loaded asleep left its bed occupied for good
        int[] bed = sleepingPos(v);
        if (bed != null) {
            tag.setIntArray("sleeping_pos", bed);
        } else {
            tag.removeTag("sleeping_pos");
        }
    }

    private static String plain(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    /** Reads the save; old villagers are upgraded, other mods' left alone. */
    public static void read(EntityVillager v, NBTTagCompound tag) {
        State s = state(v);
        s.loaded = true;
        s.initialized = true;
        if (tag.hasKey("VillagerData", 10)) {
            NBTTagCompound d = tag.getCompoundTag("VillagerData");
            int profession = Trades.profession(plain(d.getString("profession")));
            set(v, packed(Trades.type(plain(d.getString("type"))), Math.max(profession, 0),
                Math.max(1, d.hasKey("level") ? d.getInteger("level") : 1), true, false));
            s.offers = tag.hasKey("Offers", 10) ? MerchantOffers.load(tag.getCompoundTag("Offers")) : null;
            s.xp = tag.getInteger("Xp");
        } else if (tag.getBoolean("VillagerDataFinalized")) {
            set(v, packed(Trades.type("plains"), NONE, 1, true, false));
            s.offers = tag.hasKey("Offers", 10) ? MerchantOffers.load(tag.getCompoundTag("Offers")) : null;
            s.xp = tag.getInteger("Xp");
        } else if (v.getProfession() >= 5) {
            setForeign(v);
            return;
        } else {
            // VillagerDataFix (no career in 1.7.10: its first) and VillagerRebuildLevelAndXpFix
            String[] old = { "farmer", "librarian", "cleric", "armorer", "butcher" };
            s.offers = tag.hasKey("Offers", 10) ? MerchantOffers.load(tag.getCompoundTag("Offers")) : null;
            int count = s.offers == null ? 0 : s.offers.size();
            int level = MathHelper.clamp_int(count / 2, 1, 5);
            set(v, packed(Trades.type("plains"), Trades.profession(old[Math.max(0, v.getProfession())]), level, true,
                false));
            int[] oldXp = { 0, 10, 50, 100, 150 };
            s.xp = tag.hasKey("Xp") ? tag.getInteger("Xp") : oldXp[level - 1];
        }
        if (tag.hasKey("Gossips", 9)) {
            s.gossips.load(tag.getTagList("Gossips", 10));
        }
        s.lastRestockGameTime = tag.getLong("LastRestock");
        s.lastGossipDecayTime = tag.getLong("LastGossipDecay");
        s.numberOfRestocksToday = tag.getInteger("RestocksToday");
        s.foodLevel = tag.getByte("FoodLevel");
        java.util.Arrays.fill(s.inventory, null);
        net.minecraft.nbt.NBTTagList inv = tag.getTagList("Inventory", 10);
        for (int i = 0; i < inv.tagCount() && i < s.inventory.length; i++) {
            s.inventory[i] = ItemStack.loadItemStackFromNBT(inv.getCompoundTagAt(i));
        }
        // readAdditionalSaveData: its brain made of its saved memories, then refreshed
        s.brain = null;
        brain(v).load(tag.getCompoundTag("Brain"));
        // Back asleep where it slept
        int[] bed = tag.getIntArray("sleeping_pos");
        net.minecraft.entity.DataWatcher w = v.getDataWatcher();
        if (bed.length == 3) {
            w.updateObject(SLEEP_X, bed[0]);
            w.updateObject(SLEEP_Y, bed[1]);
            w.updateObject(SLEEP_Z, bed[2]);
            EntityHoglin.resize(v, 0.2F, 0.2F);
        } else if (isSleeping(v)) {
            w.updateObject(SLEEP_Y, Integer.MIN_VALUE);
            resize(v, v.isChild());
        }
    }

    // ------------------------------------------------------------------ zombie villagers

    /** The data of a villager for its zombie (Zombie.convertVillagerToZombieVillager). */
    public static void toZombie(EntityVillager v, EntityZombieVillager z) {
        z.setVillagerData(type(v), profession(v), level(v));
        z.setVillagerDataFinalized(finalized(v));
        z.setGossips(state(v).gossips.copy());
        z.setTradeOffers(getOffers(v).copy());
        z.setVillagerXp(state(v).xp);
    }

    /** The data a cured zombie villager gives its villager (ZombieVillager.finishConversion). */
    public static void fromZombie(EntityVillager v, int type, int profession, int level, boolean finalized,
        Gossips gossips, MerchantOffers offers, int xp) {
        State s = state(v);
        s.initialized = true;
        s.loaded = true;
        set(v, packed(type, profession, level, finalized, false));
        v.setProfession(vanillaProfession(profession, 0));
        if (gossips != null) {
            s.gossips.putAll(gossips);
        }
        s.offers = offers == null ? null : offers.copy();
        s.xp = xp;
    }
}
