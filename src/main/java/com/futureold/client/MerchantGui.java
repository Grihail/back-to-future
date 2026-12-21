package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.entity.Villagers;
import com.futureold.network.SignNet;
import com.futureold.trade.ClientMerchant;
import com.futureold.trade.ContainerMerchant;
import com.futureold.trade.MerchantOffer;
import com.futureold.trade.MerchantOffers;

/** Villager trading screen: scrolling offer list, discounts, level and experience bar. */
public final class MerchantGui extends GuiContainer {

    private static final ResourceLocation VILLAGER_LOCATION = WorkstationGuis.texture("gui/container/villager");
    private static final ResourceLocation OUT_OF_STOCK = WorkstationGuis.texture("gui/villager/out_of_stock");
    private static final ResourceLocation BAR_BACKGROUND = WorkstationGuis
        .texture("gui/villager/experience_bar_background");
    private static final ResourceLocation BAR_CURRENT = WorkstationGuis.texture("gui/villager/experience_bar_current");
    private static final ResourceLocation BAR_RESULT = WorkstationGuis.texture("gui/villager/experience_bar_result");
    private static final ResourceLocation SCROLLER = WorkstationGuis.texture("gui/villager/scroller");
    private static final ResourceLocation SCROLLER_DISABLED = WorkstationGuis.texture("gui/villager/scroller_disabled");
    private static final ResourceLocation ARROW_OUT_OF_STOCK = WorkstationGuis
        .texture("gui/villager/trade_arrow_out_of_stock");
    private static final ResourceLocation ARROW = WorkstationGuis.texture("gui/villager/trade_arrow");
    private static final ResourceLocation DISCOUNT = WorkstationGuis.texture("gui/villager/discount_strikethrough");
    private static final int NUMBER_OF_OFFER_BUTTONS = 7;

    private final ContainerMerchant menu;
    private final String title;
    private final String inventoryTitle;
    private int shopItem;
    private int scrollOff;
    private boolean isDragging;

    private MerchantGui(ContainerMerchant menu, String title, String inventoryTitle) {
        super(menu);
        this.menu = menu;
        this.title = title;
        this.inventoryTitle = inventoryTitle;
        this.xSize = 276;
        this.ySize = 166;
    }

    /** The screen of a merchant (its name or profession's for the title). */
    static MerchantGui open(EntityPlayer player, Entity merchant) {
        return new MerchantGui(
            new ContainerMerchant(player.inventory, new ClientMerchant(player)),
            merchant.getCommandSenderName(),
            I18n.format(player.inventory.getInventoryName()));
    }

    /** handleMerchantOffers. */
    static void offers(SignNet.MerchantOffersMsg m) {
        EntityPlayer p = Minecraft.getMinecraft().thePlayer;
        if (p != null && p.openContainer instanceof ContainerMerchant && p.openContainer.windowId == m.windowId) {
            ContainerMerchant menu = (ContainerMerchant) p.openContainer;
            menu.setOffers(m.offers);
            menu.setXp(m.xp);
            menu.setMerchantLevel(m.level);
            menu.setShowProgressBar(m.showProgress);
            menu.setCanRestock(m.canRestock);
        }
    }

    private final class TradeOfferButton extends GuiButton {

        final int index;

        TradeOfferButton(int id, int x, int y, int index) {
            super(id, x, y, 88, 20, "");
            this.index = index;
            this.visible = false;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        int xo = (this.width - this.xSize) / 2;
        int yo = (this.height - this.ySize) / 2;
        int buttonY = yo + 16 + 2;
        this.buttonList.clear();
        for (int i = 0; i < NUMBER_OF_OFFER_BUTTONS; i++) {
            this.buttonList.add(new TradeOfferButton(i, xo + 5, buttonY, i));
            buttonY += 20;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button instanceof TradeOfferButton) {
            this.shopItem = ((TradeOfferButton) button).index + this.scrollOff;
            this.menu.setSelectionHint(this.shopItem);
            this.menu.tryMoveItems(this.shopItem);
            SignNet.selectTrade(this.shopItem);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        int level = this.menu.getTraderLevel();
        String t;
        if (level > 0 && level <= 5 && this.menu.showProgressBar()) {
            t = I18n.format("futureold.merchant.title", this.title, I18n.format("futureold.merchant.level." + level));
        } else {
            t = this.title;
        }
        this.fontRendererObj
            .drawString(t, 49 + this.xSize / 2 - this.fontRendererObj.getStringWidth(t) / 2, 6, 0x404040);
        this.fontRendererObj.drawString(this.inventoryTitle, 107, this.ySize - 94, 0x404040);
        String trades = I18n.format("futureold.merchant.trades");
        this.fontRendererObj.drawString(trades, 5 - this.fontRendererObj.getStringWidth(trades) / 2 + 48, 6, 0x404040);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int xo = (this.width - this.xSize) / 2;
        int yo = (this.height - this.ySize) / 2;
        this.mc.getTextureManager()
            .bindTexture(VILLAGER_LOCATION);
        Gui.func_146110_a(xo, yo, 0, 0, this.xSize, this.ySize, 512.0F, 256.0F);
        MerchantOffers offers = this.menu.getOffers();
        if (!offers.isEmpty() && this.shopItem >= 0 && this.shopItem < offers.size()
            && offers.get(this.shopItem)
                .isOutOfStock()) {
            WorkstationGuis.sprite(this.mc, OUT_OF_STOCK, this.guiLeft + 83 + 99, this.guiTop + 35, 28, 21);
        }
    }

    private void progressBar(int xo, int yo) {
        int level = this.menu.getTraderLevel();
        int xp = this.menu.getTraderXp();
        if (level >= 5) {
            return;
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        WorkstationGuis.sprite(this.mc, BAR_BACKGROUND, xo + 136, yo + 16, 102, 5);
        int minXp = Villagers.minXp(level);
        if (xp >= minXp && Villagers.canLevelUp(level)) {
            float multiplier = 102.0F / (Villagers.maxXp(level) - minXp);
            int w = Math.min(MathHelper.floor_float(multiplier * (xp - minXp)), 102);
            this.mc.getTextureManager()
                .bindTexture(BAR_CURRENT);
            Gui.func_146110_a(xo + 136, yo + 16, 0, 0, w, 5, 102.0F, 5.0F);
            int futureXp = this.menu.getFutureTraderXp();
            if (futureXp > 0) {
                int fw = Math.min(MathHelper.floor_float(futureXp * multiplier), 102 - w);
                this.mc.getTextureManager()
                    .bindTexture(BAR_RESULT);
                Gui.func_146110_a(xo + 136 + w, yo + 16, w, 0, fw, 5, 102.0F, 5.0F);
            }
        }
    }

    private void scroller(int xo, int yo, MerchantOffers offers) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int steps = offers.size() + 1 - NUMBER_OF_OFFER_BUTTONS;
        if (steps > 1) {
            int leftOver = 139 - (27 + (steps - 1) * 139 / steps);
            int stepHeight = 1 + leftOver / steps + 139 / steps;
            int scrollerYOff = Math.min(113, this.scrollOff * stepHeight);
            if (this.scrollOff == steps - 1) {
                scrollerYOff = 113;
            }
            WorkstationGuis.sprite(this.mc, SCROLLER, xo + 94, yo + 18 + scrollerYOff, 6, 27);
        } else {
            WorkstationGuis.sprite(this.mc, SCROLLER_DISABLED, xo + 94, yo + 18, 6, 27);
        }
    }

    private boolean canScroll(int n) {
        return n > NUMBER_OF_OFFER_BUTTONS;
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        MerchantOffers offers = this.menu.getOffers();
        for (Object o : this.buttonList) {
            if (o instanceof TradeOfferButton) {
                ((TradeOfferButton) o).visible = ((TradeOfferButton) o).index < offers.size();
            }
        }
        super.drawScreen(mx, my, partial);
        if (offers.isEmpty()) {
            return;
        }
        int xo = (this.width - this.xSize) / 2;
        int yo = (this.height - this.ySize) / 2;
        int offerY = yo + 16 + 1;
        int sellItem1X = xo + 5 + 5;
        GL11.glDisable(GL11.GL_LIGHTING);
        scroller(xo, yo, offers);
        int index = 0;
        for (MerchantOffer offer : offers) {
            if (canScroll(offers.size())
                && (index < this.scrollOff || index >= NUMBER_OF_OFFER_BUTTONS + this.scrollOff)) {
                index++;
                continue;
            }
            ItemStack baseCostA = offer.getBaseCostA();
            ItemStack costA = offer.getCostA();
            ItemStack costB = offer.getCostB();
            ItemStack result = offer.getResult();
            int y = offerY + 2;
            costA(costA, baseCostA, sellItem1X, y);
            if (costB != null) {
                item(costB, xo + 5 + 35, y, null);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            WorkstationGuis.sprite(this.mc, offer.isOutOfStock() ? ARROW_OUT_OF_STOCK : ARROW, xo + 5 + 35 + 20, y + 3,
                10, 9);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            item(result, xo + 5 + 68, y, null);
            offerY += 20;
            index++;
        }
        MerchantOffer selected = offers.get(Math.max(0, Math.min(this.shopItem, offers.size() - 1)));
        if (this.menu.showProgressBar()) {
            progressBar(xo, yo);
        }
        if (selected.isOutOfStock() && func_146978_c(186, 35, 22, 21, mx, my) && this.menu.canRestock()) {
            drawCreativeTabHoveringText(I18n.format("futureold.merchant.deprecated"), mx, my);
        }
        for (Object o : this.buttonList) {
            TradeOfferButton b = (TradeOfferButton) o;
            if (b.visible && mx >= b.xPosition && my >= b.yPosition && mx < b.xPosition + b.width
                && my < b.yPosition + b.height && offers.size() > b.index + this.scrollOff) {
                MerchantOffer offer = offers.get(b.index + this.scrollOff);
                ItemStack tip = null;
                if (mx < b.xPosition + 20) {
                    tip = offer.getCostA();
                } else if (mx < b.xPosition + 50 && mx > b.xPosition + 30) {
                    tip = offer.getCostB();
                } else if (mx > b.xPosition + 65) {
                    tip = offer.getResult();
                }
                if (tip != null) {
                    renderToolTip(tip, mx, my);
                }
            }
        }
        GL11.glEnable(GL11.GL_LIGHTING);
    }

    /** extractAndDecorateCostA: a discount shows the old count, the new one and a strike through. */
    private void costA(ItemStack costA, ItemStack baseCostA, int x, int y) {
        if (baseCostA.stackSize == costA.stackSize) {
            item(costA, x, y, null);
        } else {
            itemOnly(costA, x, y);
            overlay(baseCostA, x, y, baseCostA.stackSize == 1 ? "1" : null);
            overlay(costA, x + 14, y, costA.stackSize == 1 ? "1" : null);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.zLevel = 300.0F;
            WorkstationGuis.sprite(this.mc, DISCOUNT, x + 7, y + 12, 9, 2);
            this.zLevel = 0.0F;
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
    }

    private void itemOnly(ItemStack s, int x, int y) {
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        itemRender.zLevel = 100.0F;
        itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), s, x, y);
        itemRender.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
    }

    private void overlay(ItemStack s, int x, int y, String text) {
        itemRender.zLevel = 100.0F;
        itemRender.renderItemOverlayIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), s, x, y, text);
        itemRender.zLevel = 0.0F;
        GL11.glDisable(GL11.GL_LIGHTING);
    }

    private void item(ItemStack s, int x, int y, String text) {
        itemOnly(s, x, y);
        overlay(s, x, y, text);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        int n = this.menu.getOffers()
            .size();
        if (wheel != 0 && canScroll(n)) {
            this.scrollOff = MathHelper.clamp_int(this.scrollOff - Integer.signum(wheel), 0, n - NUMBER_OF_OFFER_BUTTONS);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        int xo = (this.width - this.xSize) / 2;
        int yo = (this.height - this.ySize) / 2;
        if (canScroll(this.menu.getOffers()
            .size()) && mx > xo + 94 && mx < xo + 94 + 6 && my > yo + 18 && my <= yo + 18 + 139 + 1) {
            this.isDragging = true;
        }
        super.mouseClicked(mx, my, button);
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        int n = this.menu.getOffers()
            .size();
        if (this.isDragging) {
            int top = this.guiTop + 18;
            int bottom = top + 139;
            int maxScrollOff = n - NUMBER_OF_OFFER_BUTTONS;
            float scrolling = (my - top - 13.5F) / (bottom - top - 27.0F);
            scrolling = scrolling * maxScrollOff + 0.5F;
            this.scrollOff = MathHelper.clamp_int((int) scrolling, 0, maxScrollOff);
            return;
        }
        super.mouseClickMove(mx, my, button, time);
    }

    @Override
    protected void mouseMovedOrUp(int mx, int my, int button) {
        if (button != -1) {
            this.isDragging = false;
        }
        super.mouseMovedOrUp(mx, my, button);
    }
}
