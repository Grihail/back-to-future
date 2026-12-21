package com.futureold.trade;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** Something that trades: villagers, the wandering trader, or the client copy. */
public interface Merchant {

    EntityPlayer getTradingPlayer();

    void setTradingPlayer(EntityPlayer player);

    /** Its offers (made on first use on the server). */
    MerchantOffers getOffers();

    /** The client's offers from the server. */
    void overrideOffers(MerchantOffers offers);

    /** A trade made: its uses, the merchant's experience and reward (AbstractVillager.notifyTrade). */
    void notifyTrade(MerchantOffer offer);

    /** The result slot changed: its yes or no (AbstractVillager.notifyTradeUpdated). */
    void notifyTradeUpdated(ItemStack stack);

    int getVillagerXp();

    void overrideXp(int xp);

    boolean showProgressBar();

    boolean canRestock();

    /** The sound of a trade taken by shift-click (getNotifyTradeSound). */
    String getNotifyTradeSound();

    boolean isClientSide();

    /** The player may go on trading (AbstractVillager.stillValid: its player, alive, within reach and 4 more). */
    boolean stillValid(EntityPlayer player);
}
