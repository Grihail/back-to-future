package com.futureold.trade;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;

/** Merchant offer with costs, result, uses, demand and price multiplier, saved with 26.3 keys. */
public final class MerchantOffer {

    private final ItemCost baseCostA;
    private final ItemCost costB;
    private final ItemStack result;
    private int uses;
    private final int maxUses;
    private final boolean rewardExp;
    private int specialPriceDiff;
    private int demand;
    private final float priceMultiplier;
    private final int xp;

    private MerchantOffer(ItemCost baseCostA, ItemCost costB, ItemStack result, int uses, int maxUses,
        boolean rewardExp, int specialPriceDiff, int demand, float priceMultiplier, int xp) {
        this.baseCostA = baseCostA;
        this.costB = costB;
        this.result = result;
        this.uses = uses;
        this.maxUses = maxUses;
        this.rewardExp = rewardExp;
        this.specialPriceDiff = specialPriceDiff;
        this.demand = demand;
        this.priceMultiplier = priceMultiplier;
        this.xp = xp;
    }

    public MerchantOffer(ItemCost baseCostA, ItemCost costB, ItemStack result, int maxUses, int xp,
        float priceMultiplier) {
        this(baseCostA, costB, result, 0, maxUses, true, 0, 0, priceMultiplier, xp);
    }

    /** The cost as the merchant set it (before demand and special prices). */
    public ItemStack getBaseCostA() {
        return this.baseCostA.itemStack();
    }

    /** The first cost now (getModifiedCostCount). */
    public ItemStack getCostA() {
        ItemStack s = this.baseCostA.itemStack();
        s.stackSize = getModifiedCostCount(this.baseCostA);
        return s;
    }

    private int getModifiedCostCount(ItemCost cost) {
        int basePrice = cost.count();
        int demandDiff = Math.max(0, MathHelper.floor_float(basePrice * this.demand * this.priceMultiplier));
        return MathHelper.clamp_int(basePrice + demandDiff + this.specialPriceDiff, 1, cost.itemStack()
            .getMaxStackSize());
    }

    /** The second cost, or null. */
    public ItemStack getCostB() {
        return this.costB == null ? null : this.costB.itemStack();
    }

    public ItemCost getItemCostA() {
        return this.baseCostA;
    }

    public ItemCost getItemCostB() {
        return this.costB;
    }

    public ItemStack getResult() {
        return this.result;
    }

    /** At a restock: the demand grows by the uses and shrinks by what was left. */
    public void updateDemand() {
        this.demand = this.demand + this.uses - (this.maxUses - this.uses);
    }

    public ItemStack assemble() {
        return this.result.copy();
    }

    public int getUses() {
        return this.uses;
    }

    public void resetUses() {
        this.uses = 0;
    }

    public int getMaxUses() {
        return this.maxUses;
    }

    public void increaseUses() {
        this.uses++;
    }

    public int getDemand() {
        return this.demand;
    }

    public void addToSpecialPriceDiff(int add) {
        this.specialPriceDiff += add;
    }

    public void resetSpecialPriceDiff() {
        this.specialPriceDiff = 0;
    }

    public int getSpecialPriceDiff() {
        return this.specialPriceDiff;
    }

    public void setSpecialPriceDiff(int value) {
        this.specialPriceDiff = value;
    }

    public float getPriceMultiplier() {
        return this.priceMultiplier;
    }

    public int getXp() {
        return this.xp;
    }

    public boolean isOutOfStock() {
        return this.uses >= this.maxUses;
    }

    public void setToOutOfStock() {
        this.uses = this.maxUses;
    }

    public boolean needsRestock() {
        return this.uses > 0;
    }

    public boolean shouldRewardExp() {
        return this.rewardExp;
    }

    /** The payment slots' items pay for it. */
    public boolean satisfiedBy(ItemStack buyA, ItemStack buyB) {
        if (!this.baseCostA.test(buyA) || buyA.stackSize < getModifiedCostCount(this.baseCostA)) {
            return false;
        }
        return this.costB == null ? buyB == null
            : this.costB.test(buyB) && buyB.stackSize >= this.costB.count();
    }

    /** Takes its price from the payment (the stacks shrink; the caller empties those left at 0). */
    public boolean take(ItemStack buyA, ItemStack buyB) {
        if (!satisfiedBy(buyA, buyB)) {
            return false;
        }
        buyA.stackSize -= getCostA().stackSize;
        ItemStack b = getCostB();
        if (b != null) {
            buyB.stackSize -= b.stackSize;
        }
        return true;
    }

    public MerchantOffer copy() {
        return new MerchantOffer(this.baseCostA, this.costB, this.result.copy(), this.uses, this.maxUses,
            this.rewardExp, this.specialPriceDiff, this.demand, this.priceMultiplier, this.xp);
    }

    // ------------------------------------------------------------------ save

    public NBTTagCompound save() {
        NBTTagCompound t = new NBTTagCompound();
        t.setTag("buy", this.baseCostA.save());
        if (this.costB != null) {
            t.setTag("buyB", this.costB.save());
        }
        t.setTag("sell", this.result.writeToNBT(new NBTTagCompound()));
        t.setInteger("uses", this.uses);
        t.setInteger("maxUses", this.maxUses);
        t.setBoolean("rewardExp", this.rewardExp);
        t.setInteger("specialPrice", this.specialPriceDiff);
        t.setInteger("demand", this.demand);
        t.setFloat("priceMultiplier", this.priceMultiplier);
        t.setInteger("xp", this.xp);
        return t;
    }

    /** An offer saved (26.3's codec, its defaults; 1.7.10's MerchantRecipe too), or null if its items are gone. */
    public static MerchantOffer load(NBTTagCompound t) {
        ItemCost a = ItemCost.load(t.getCompoundTag("buy"));
        ItemStack sell = ItemStack.loadItemStackFromNBT(t.getCompoundTag("sell"));
        if (a == null || sell == null) {
            return null;
        }
        ItemCost b = t.hasKey("buyB", 10) ? ItemCost.load(t.getCompoundTag("buyB")) : null;
        return new MerchantOffer(a, b, sell, t.getInteger("uses"), t.hasKey("maxUses") ? t.getInteger("maxUses") : 4,
            !t.hasKey("rewardExp") || t.getBoolean("rewardExp"), t.getInteger("specialPrice"), t.getInteger("demand"),
            t.getFloat("priceMultiplier"), t.hasKey("xp") ? t.getInteger("xp") : 1);
    }

    // ------------------------------------------------------------------ network (writeToStream, createFromStream)

    public void write(ByteBuf buf) {
        ByteBufUtils.writeItemStack(buf, this.baseCostA.itemStack());
        ByteBufUtils.writeItemStack(buf, this.result);
        buf.writeBoolean(this.costB != null);
        if (this.costB != null) {
            ByteBufUtils.writeItemStack(buf, this.costB.itemStack());
        }
        buf.writeBoolean(isOutOfStock());
        buf.writeInt(this.uses);
        buf.writeInt(this.maxUses);
        buf.writeInt(this.xp);
        buf.writeInt(this.specialPriceDiff);
        buf.writeFloat(this.priceMultiplier);
        buf.writeInt(this.demand);
    }

    public static MerchantOffer read(ByteBuf buf) {
        ItemCost buy = ItemCost.of(ByteBufUtils.readItemStack(buf));
        ItemStack sell = ByteBufUtils.readItemStack(buf);
        ItemCost buyB = buf.readBoolean() ? ItemCost.of(ByteBufUtils.readItemStack(buf)) : null;
        boolean exhausted = buf.readBoolean();
        int uses = buf.readInt();
        int maxUses = buf.readInt();
        int xp = buf.readInt();
        int special = buf.readInt();
        float multiplier = buf.readFloat();
        int demand = buf.readInt();
        MerchantOffer offer = new MerchantOffer(buy, buyB, sell, uses, maxUses, true, special, demand, multiplier,
            xp);
        if (exhausted) {
            offer.setToOutOfStock();
        }
        return offer;
    }
}
