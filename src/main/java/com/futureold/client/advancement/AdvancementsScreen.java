package com.futureold.client.advancement;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.futureold.advancement.Advancement;
import com.futureold.advancement.Progress;

/** Advancements screen with tabs and a scrollable tree. */
public final class AdvancementsScreen extends GuiScreen implements ClientAdvancements.Listener {

    private static final int HEADER = 33;
    private final GuiScreen lastScreen;
    private int leftPos;
    private int topPos;
    private final Map<Advancement, AdvancementTab> tabs = new LinkedHashMap<>();
    private AdvancementTab selectedTab;
    private boolean isScrolling;

    public AdvancementsScreen(GuiScreen lastScreen) {
        this.lastScreen = lastScreen;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        this.tabs.clear();
        this.selectedTab = null;
        ClientAdvancements.setListener(this);
        if (this.selectedTab == null && !this.tabs.isEmpty()) {
            ClientAdvancements.setSelectedTab(
                this.tabs.values()
                    .iterator()
                    .next()
                    .getRootAdvancement());
        } else {
            ClientAdvancements.setSelectedTab(this.selectedTab == null ? null : this.selectedTab.getRootAdvancement());
        }
        this.leftPos = (this.width - 252) / 2;
        this.topPos = (this.height - 140) / 2;
        this.buttonList.clear();
        this.buttonList
            .add(new GuiButton(0, this.width / 2 - 100, this.height - HEADER + (HEADER - 20) / 2, I18n.format("gui.done")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            onClose();
        }
    }

    private void onClose() {
        this.mc.displayGuiScreen(this.lastScreen);
        if (this.lastScreen == null) {
            this.mc.setIngameFocus();
        }
    }

    @Override
    public void onGuiClosed() {
        ClientAdvancements.setListener(null);
    }

    @Override
    public void updateScreen() {
        if (this.selectedTab != null) {
            int mouseX = Mouse.getX() * this.width / this.mc.displayWidth;
            int mouseY = this.height - Mouse.getY() * this.height / this.mc.displayHeight - 1;
            this.selectedTab.tick(mouseX - this.leftPos - 9, mouseY - this.topPos - 18);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) {
            for (AdvancementTab tab : this.tabs.values()) {
                if (tab.isMouseOver(this.leftPos, this.topPos, mouseX, mouseY)) {
                    ClientAdvancements.setSelectedTab(tab.getRootAdvancement());
                    break;
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE || key == ClientAdvancementEvents.KEY.getKeyCode()) {
            onClose();
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && this.selectedTab != null) {
            this.selectedTab.scroll(0.0, Integer.signum(wheel) * 16.0);
        }
        if (Mouse.getEventButton() == 0 && !Mouse.getEventButtonState()) {
            this.isScrolling = false;
        } else if (Mouse.getEventButton() == -1 && Mouse.isButtonDown(0)) {
            // mouseDragged
            double dx = Mouse.getEventDX() * (double) this.width / this.mc.displayWidth;
            double dy = -Mouse.getEventDY() * (double) this.height / this.mc.displayHeight;
            if (!this.isScrolling) {
                this.isScrolling = true;
            } else if (this.selectedTab != null) {
                this.selectedTab.scroll(dx, dy);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        String title = I18n.format("gui.advancements");
        this.fontRendererObj
            .drawStringWithShadow(title, (this.width - this.fontRendererObj.getStringWidth(title)) / 2, (HEADER - 9) / 2, 0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        renderInside();
        renderWindow();
        renderTooltips(mouseX, mouseY);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private void renderInside() {
        AdvancementTab tab = this.selectedTab;
        if (tab == null) {
            GuiDraw.fill(this.leftPos + 9, this.topPos + 18, this.leftPos + 9 + 234, this.topPos + 18 + 113, 0xFF000000);
            int midX = this.leftPos + 9 + 117;
            drawCenteredString(
                this.fontRendererObj,
                I18n.format("advancements.empty"),
                midX,
                this.topPos + 18 + 56 - 9 / 2,
                0xFFFFFF);
            drawCenteredString(
                this.fontRendererObj,
                I18n.format("advancements.sad_label"),
                midX,
                this.topPos + 18 + 113 - 9,
                0xFFFFFF);
        } else {
            tab.renderContents(this.leftPos + 9, this.topPos + 18);
        }
    }

    private void renderWindow() {
        GuiDraw.blit("window", this.leftPos, this.topPos, 0, 0, 252, 140, 256, 256);
        if (this.tabs.size() > 1) {
            for (AdvancementTab tab : this.tabs.values()) {
                tab.renderTab(this.leftPos, this.topPos, tab == this.selectedTab);
            }
            for (AdvancementTab tab : this.tabs.values()) {
                tab.renderIcon(this.leftPos, this.topPos);
            }
        }
        this.fontRendererObj.drawString(
            this.selectedTab != null ? this.selectedTab.title : I18n.format("gui.advancements"),
            this.leftPos + 8,
            this.topPos + 6,
            0x404040);
    }

    private void renderTooltips(int mouseX, int mouseY) {
        if (this.selectedTab != null) {
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            this.selectedTab.renderTooltips(this.leftPos, this.topPos);
        }
        if (this.tabs.size() > 1) {
            for (AdvancementTab tab : this.tabs.values()) {
                if (tab.isMouseOver(this.leftPos, this.topPos, mouseX, mouseY)) {
                    drawHoveringText(Collections.singletonList(tab.title), mouseX, mouseY, this.fontRendererObj);
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                }
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onAdvancementsUpdated() {
        Map<Advancement, AdvancementTab> oldTabs = new LinkedHashMap<>(this.tabs);
        this.tabs.clear();
        for (Advancement root : ClientAdvancements.roots()) {
            AdvancementTab tab = AdvancementTab.create(this, this.tabs.size(), root);
            if (tab != null) {
                AdvancementTab old = oldTabs.get(root);
                if (old != null) {
                    tab.copyPosition(old);
                }
                this.tabs.put(root, tab);
            }
        }
        for (Advancement task : ClientAdvancements.tasks()) {
            AdvancementTab tab = this.tabs.get(task.root());
            if (tab != null) {
                tab.addAdvancement(task);
            }
        }
        for (Map.Entry<Advancement, Progress> e : ClientAdvancements.progress()
            .entrySet()) {
            AdvancementTab tab = this.tabs.get(
                e.getKey()
                    .root());
            AdvancementWidget widget = tab == null ? null : tab.getWidget(e.getKey());
            if (widget != null) {
                widget.setProgress(e.getValue());
            }
        }
        if (this.selectedTab != null) {
            this.selectedTab = this.tabs.get(this.selectedTab.getRootAdvancement());
        }
        if (this.selectedTab == null && !this.tabs.isEmpty()) {
            this.selectedTab = this.tabs.values()
                .iterator()
                .next();
            ClientAdvancements.setSelectedTab(this.selectedTab.getRootAdvancement());
        }
    }

    @Override
    public void onSelectedTabChanged(Advancement root) {
        this.selectedTab = root == null ? null : this.tabs.get(root);
    }

    @Override
    public void onAdvancementsCleared() {
        this.tabs.clear();
        this.selectedTab = null;
    }
}
