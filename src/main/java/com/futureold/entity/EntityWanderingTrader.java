package com.futureold.entity;

import java.util.function.Predicate;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.INpc;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.trade.Merchant;
import com.futureold.trade.MerchantOffer;
import com.futureold.trade.MerchantOffers;
import com.futureold.trade.TradeStats;
import com.futureold.trade.Trades;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Wandering trader: drinks invisibility or milk, flees monsters, trades and despawns after a while. */
public class EntityWanderingTrader extends EntityAgeable implements AiMob, Merchant, INpc {

    /** DATA_UNHAPPY_COUNTER. */
    private static final int UNHAPPY = 16;
    /** Drinking (the hand's item in use): its ticks left on the server, shown by its watcher. */
    private static final int USING = 17;
    private static final int DRINK_DURATION = 32;

    protected final MobAi ai;
    private MerchantOffers offers;
    private EntityPlayer tradingPlayer;
    private int despawnDelay;
    private int[] wanderTarget;
    private int useTicks;
    private String finishUsingSound;

    public EntityWanderingTrader(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // AbstractVillager: fire beside a path costs 16, fire is not walked into
        this.ai.setPathfindingMalus(com.futureold.entity.ai.PathType.FIRE_IN_NEIGHBOR, 16.0F);
        this.ai.setPathfindingMalus(com.futureold.entity.ai.PathType.FIRE, -1.0F);
        registerGoals();
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityWanderingTrader.class, "wandering_trader", 67, mod, 160, 3, true);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(UNHAPPY, 0);
        this.dataWatcher.addObject(USING, (byte) 0);
    }

    /** EntityTypes: eyes at 1.62. */
    @Override
    public float getEyeHeight() {
        return 1.62F;
    }

    private void registerGoals() {
        MobAi ai = this.ai;
        ai.goalSelector.addGoal(0, new Goals.Float(ai));
        ai.goalSelector.addGoal(
            0,
            new UseItem(
                new ItemStack(Items.potionitem, 1, 8206),
                "entity.wandering_trader.disappeared",
                e -> isDarkOutside() && !e.isInvisible()));
        ai.goalSelector.addGoal(
            0,
            new UseItem(
                new ItemStack(Items.milk_bucket),
                "entity.wandering_trader.reappeared",
                e -> isBrightOutside() && e.isInvisible()));
        ai.goalSelector.addGoal(1, new TradeWithPlayer());
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityZombie.class, 8.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityModZombie.class, 8.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityEvoker.class, 12.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityVindicator.class, 8.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityVex.class, 8.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityPillager.class, 15.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.AvoidEntity(ai, EntityZoglin.class, 10.0F, 0.5D, 0.5D));
        ai.goalSelector.addGoal(1, new Goals.Panic(ai, 0.5D));
        ai.goalSelector.addGoal(1, new LookAtTradingPlayer());
        ai.goalSelector.addGoal(2, new WanderToPosition(2.0D, 0.35D));
        ai.goalSelector.addGoal(4, new Goals.MoveTowardsRestriction(ai, 0.35D));
        ai.goalSelector.addGoal(8, new Goals.WaterAvoidingRandomStroll(ai, 0.35D, 0.001F));
        ai.goalSelector.addGoal(9, new Interact(3.0F, 1.0F));
        ai.goalSelector.addGoal(10, new Goals.LookAtPlayer(ai, net.minecraft.entity.EntityLiving.class, 8.0F, 0.02F));
    }

    /** Level.isBrightOutside: a world with a sky, darkened under 4. */
    private boolean isBrightOutside() {
        return !this.worldObj.provider.hasNoSky && this.worldObj.skylightSubtracted < 4;
    }

    private boolean isDarkOutside() {
        return !this.worldObj.provider.hasNoSky && !isBrightOutside();
    }

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(this::customServerAiStep);
        this.isJumping = this.ai.jumping;
    }

    /** customServerAiStep: trading stops with no offers. */
    private void customServerAiStep() {
        if ((this.offers == null || this.offers.isEmpty()) && isTrading()) {
            setTradingPlayer(null);
        }
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    /** Never a baby (its Age read as no less than 0); AbstractVillager has no breeding. */
    @Override
    public EntityAgeable createChild(EntityAgeable partner) {
        return null;
    }

    @Override
    public void setGrowingAge(int age) {
        super.setGrowingAge(Math.max(0, age));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            int unhappy = this.dataWatcher.getWatchableObjectInt(UNHAPPY);
            if (unhappy > 0) {
                this.dataWatcher.updateObject(UNHAPPY, unhappy - 1);
            }
        }
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote) {
            updateUsingItem();
            // maybeDespawn: not while trading
            if (this.despawnDelay > 0 && !isTrading() && --this.despawnDelay == 0) {
                setDead();
            }
        }
    }

    public int getUnhappyCounter() {
        return this.dataWatcher.getWatchableObjectInt(UNHAPPY);
    }

    /** AbstractVillager.canBeLeashed: false. */
    @Override
    public boolean allowLeashing() {
        return false;
    }

    /** removeWhenFarAway: false. */
    @Override
    protected boolean canDespawn() {
        return false;
    }

    public void setDespawnDelay(int despawnDelay) {
        this.despawnDelay = despawnDelay;
    }

    public int getDespawnDelay() {
        return this.despawnDelay;
    }

    public void setWanderTarget(int x, int y, int z) {
        this.wanderTarget = new int[] { x, y, z };
    }

    // ------------------------------------------------------------------ drinking (UseItemGoal)

    public boolean isUsingItem() {
        return this.dataWatcher.getWatchableObjectByte(USING) != 0;
    }

    private void startUsingItem(ItemStack stack) {
        setCurrentItemOrArmor(0, stack);
        this.useTicks = DRINK_DURATION;
        this.dataWatcher.updateObject(USING, (byte) 1);
    }

    /** Drinking sound every 4 ticks, then the potion's effect or milk's clearing. */
    private void updateUsingItem() {
        if (!isUsingItem()) {
            return;
        }
        ItemStack held = getHeldItem();
        if (held == null) {
            this.dataWatcher.updateObject(USING, (byte) 0);
            return;
        }
        if (this.useTicks % 4 == 0) {
            playSound(
                FutureOld.MOD_ID
                    + (held.getItem() == Items.milk_bucket ? ":entity.wandering_trader.drink_milk"
                        : ":entity.wandering_trader.drink_potion"),
                0.5F,
                this.rand.nextFloat() * 0.1F + 0.9F);
        }
        if (--this.useTicks <= 0) {
            if (held.getItem() == Items.milk_bucket) {
                clearActivePotions();
            } else {
                for (Object o : Items.potionitem.getEffects(held)) {
                    addPotionEffect(new PotionEffect((PotionEffect) o));
                }
            }
            this.dataWatcher.updateObject(USING, (byte) 0);
        }
    }

    /** UseItemGoal: holds and drinks the item while the test passes, the sound after. */
    private final class UseItem extends Goal {

        private final ItemStack item;
        private final String sound;
        private final Predicate<EntityWanderingTrader> canUseSelector;

        UseItem(ItemStack item, String sound, Predicate<EntityWanderingTrader> canUseSelector) {
            this.item = item;
            this.sound = sound;
            this.canUseSelector = canUseSelector;
        }

        @Override
        public boolean canUse() {
            return this.canUseSelector.test(EntityWanderingTrader.this);
        }

        @Override
        public boolean canContinueToUse() {
            return isUsingItem();
        }

        @Override
        public void start() {
            startUsingItem(this.item.copy());
        }

        @Override
        public void stop() {
            setCurrentItemOrArmor(0, null);
            playSound(FutureOld.MOD_ID + ":" + this.sound, 1.0F, getRNG().nextFloat() * 0.2F + 0.9F);
        }
    }

    // ------------------------------------------------------------------ goals of trading and wandering

    /** TradeWithPlayerGoal: stands still while trading on the ground, not lately hurt, within 4 of the player. */
    private final class TradeWithPlayer extends Goal {

        TradeWithPlayer() {
            setFlags(JUMP | MOVE);
        }

        @Override
        public boolean canUse() {
            EntityWanderingTrader m = EntityWanderingTrader.this;
            if (!m.isEntityAlive() || m.isInWater() || !m.onGround || m.hurtTime > 0) {
                return false;
            }
            EntityPlayer p = m.tradingPlayer;
            return p != null && m.getDistanceSqToEntity(p) <= 16.0D;
        }

        @Override
        public void start() {
            EntityWanderingTrader.this.ai.navigation.stop();
        }

        @Override
        public void stop() {
            setTradingPlayer(null);
        }
    }

    /** LookAtTradingPlayerGoal: looks at its trading player. */
    private final class LookAtTradingPlayer extends Goal {

        LookAtTradingPlayer() {
            setFlags(LOOK);
        }

        @Override
        public boolean canUse() {
            return isTrading();
        }

        @Override
        public boolean canContinueToUse() {
            EntityPlayer p = EntityWanderingTrader.this.tradingPlayer;
            return p != null && p.isEntityAlive() && getDistanceSqToEntity(p) <= 64.0D;
        }

        @Override
        public void tick() {
            EntityPlayer p = EntityWanderingTrader.this.tradingPlayer;
            if (p != null) {
                EntityWanderingTrader.this.ai.lookControl.setLookAt(p.posX, p.posY + p.getEyeHeight(), p.posZ);
            }
        }
    }

    /** InteractGoal: LookAtPlayerGoal at players that also holds it still (LOOK and MOVE). */
    private final class Interact extends Goals.LookAtPlayer {

        Interact(float lookDistance, float probability) {
            super(EntityWanderingTrader.this.ai, lookDistance, probability);
            setFlags(LOOK | MOVE);
        }
    }

    /** WanderToPositionGoal: toward its wander target, 10 at a time, until within the stop distance. */
    private final class WanderToPosition extends Goal {

        private final double stopDistance;
        private final double speedModifier;

        WanderToPosition(double stopDistance, double speedModifier) {
            this.stopDistance = stopDistance;
            this.speedModifier = speedModifier;
            setFlags(MOVE);
        }

        @Override
        public void stop() {
            EntityWanderingTrader.this.wanderTarget = null;
            EntityWanderingTrader.this.ai.navigation.stop();
        }

        @Override
        public boolean canUse() {
            int[] w = EntityWanderingTrader.this.wanderTarget;
            return w != null && tooFar(w, this.stopDistance);
        }

        @Override
        public void tick() {
            int[] w = EntityWanderingTrader.this.wanderTarget;
            if (w != null && EntityWanderingTrader.this.ai.navigation.isDone()) {
                if (tooFar(w, 10.0D)) {
                    double dx = w[0] - posX;
                    double dy = w[1] - posY;
                    double dz = w[2] - posZ;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    EntityWanderingTrader.this.ai.navigation.moveTo(
                        posX + dx / len * 10.0D,
                        posY + dy / len * 10.0D,
                        posZ + dz / len * 10.0D,
                        this.speedModifier);
                } else {
                    EntityWanderingTrader.this.ai.navigation.moveTo(w[0], w[1], w[2], this.speedModifier);
                }
            }
        }

        /** !closerToCenterThan. */
        private boolean tooFar(int[] w, double d) {
            double dx = w[0] + 0.5D - posX;
            double dy = w[1] + 0.5D - posY;
            double dz = w[2] + 0.5D - posZ;
            return dx * dx + dy * dy + dz * dz >= d * d;
        }
    }

    // ------------------------------------------------------------------ trading

    /** mobInteract: trades (a spawn egg and a named name tag do theirs). */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && (held.getItem() == Items.spawn_egg
            || held.getItem() instanceof com.futureold.item.ItemModSpawnEgg
            || held.getItem() == Items.name_tag && held.hasDisplayName())) {
            return super.interact(player);
        }
        if (!isEntityAlive() || isTrading() || isChild()) {
            return super.interact(player);
        }
        TradeStats.talked(player);
        if (!this.worldObj.isRemote) {
            if (getOffers().isEmpty()) {
                return true;
            }
            setTradingPlayer(player);
            Villagers.openTradingScreen(this, player, 1, 0, false, false);
        }
        return true;
    }

    public boolean isTrading() {
        return this.tradingPlayer != null;
    }

    @Override
    public EntityPlayer getTradingPlayer() {
        return this.tradingPlayer;
    }

    @Override
    public void setTradingPlayer(EntityPlayer player) {
        this.tradingPlayer = player;
    }

    /** updateTrades: 2 buying, 2 uncommon, 5 common. */
    @Override
    public MerchantOffers getOffers() {
        if (this.offers == null) {
            this.offers = new MerchantOffers();
            Trades.addOffersFromTradeSet(this.rand, null, this.offers, "wandering_trader/buying", this);
            Trades.addOffersFromTradeSet(this.rand, null, this.offers, "wandering_trader/uncommon", this);
            Trades.addOffersFromTradeSet(this.rand, null, this.offers, "wandering_trader/common", this);
        }
        return this.offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    /** notifyTrade, rewardTradeXp: 3 to 6 experience. */
    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        this.livingSoundTime = -getTalkInterval();
        if (offer.shouldRewardExp()) {
            int popXp = 3 + this.rand.nextInt(4);
            this.worldObj.spawnEntityInWorld(new EntityXPOrb(this.worldObj, this.posX, this.posY + 0.5D, this.posZ,
                popXp));
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
        Villagers.notifyTradeUpdated(this, stack, "entity.wandering_trader.yes", "entity.wandering_trader.no");
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public boolean canRestock() {
        return false;
    }

    @Override
    public String getNotifyTradeSound() {
        return FutureOld.MOD_ID + ":entity.wandering_trader.yes";
    }

    @Override
    public boolean isClientSide() {
        return this.worldObj.isRemote;
    }

    @Override
    public boolean stillValid(EntityPlayer player) {
        return Villagers.stillValid(this, this.tradingPlayer, player);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        setTradingPlayer(null);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + (isTrading() ? ":entity.wandering_trader.trade" : ":entity.wandering_trader.ambient");
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.wandering_trader.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.wandering_trader.death";
    }

    // ------------------------------------------------------------------ save

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (this.offers != null) {
            tag.setTag("Offers", this.offers.save());
        }
        tag.setInteger("DespawnDelay", this.despawnDelay);
        if (this.wanderTarget != null) {
            tag.setIntArray("wander_target", this.wanderTarget);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.offers = tag.hasKey("Offers", 10) ? MerchantOffers.load(tag.getCompoundTag("Offers")) : null;
        this.despawnDelay = tag.getInteger("DespawnDelay");
        int[] w = tag.getIntArray("wander_target");
        this.wanderTarget = w.length == 3 ? w : null;
        setGrowingAge(Math.max(0, getGrowingAge()));
    }
}
