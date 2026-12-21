package com.futureold.spectator.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.network.SignNet;
import com.futureold.spectator.GameModeChoice;

/** F3 + F4 game mode switcher: F4 cycles, releasing F3 or clicking picks. */
public final class GameModeSwitcher extends GuiScreen {

    private static final int WIDTH = 125;
    private static final int HEIGHT = 75;
    private static final int SLOT_SIZE = 26;
    private static final int SLOT_STEP = 31;

    private static final ResourceLocation PANEL = texture("container/gamemode_switcher");
    private static final ResourceLocation SLOT = texture("gamemode_switcher/slot");
    private static final ResourceLocation SELECTION = texture("gamemode_switcher/selection");

    private static final GameModeChoice[] MODES = GameModeChoice.values();

    private final ItemStack[] icons = { new ItemStack(Blocks.grass), new ItemStack(Items.iron_sword),
        new ItemStack(Items.map), new ItemStack(Items.ender_eye) };
    private final GameModeChoice current;
    private int selected;
    /** The mouse selects only once it has moved since the screen opened or since the last F4. */
    private boolean mouseSelects;
    private int firstMouseX = -1;
    private int firstMouseY;

    public GameModeSwitcher(GameModeChoice current, GameModeChoice previous) {
        this.current = current;
        if (previous != null) {
            this.selected = previous.ordinal();
        } else {
            this.selected = (current == GameModeChoice.CREATIVE ? GameModeChoice.SURVIVAL : GameModeChoice.CREATIVE)
                .ordinal();
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/gui/" + name + ".png");
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        if (!Keyboard.isKeyDown(Keyboard.KEY_F3)) {
            applyAndClose();
        }
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == Keyboard.KEY_F4) {
            this.selected = (this.selected + 1) % MODES.length;
            this.mouseSelects = false;
            this.firstMouseX = -1;
        } else if (key == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        int slot = slotAt(mouseX, mouseY);
        if (slot >= 0) {
            this.selected = slot;
            applyAndClose();
        }
    }

    private void applyAndClose() {
        GameModeChoice mode = MODES[this.selected];
        this.mc.displayGuiScreen(null);
        if (mode != this.current) {
            SignNet.switchMode(mode);
        }
    }

    private int left() {
        return this.width / 2 - 62;
    }

    private int top() {
        return this.height / 2 - 58;
    }

    private int slotAt(int mouseX, int mouseY) {
        int y = top() + 27;
        for (int i = 0; i < MODES.length; i++) {
            int x = left() + 3 + i * SLOT_STEP;
            if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (this.firstMouseX < 0) {
            this.firstMouseX = mouseX;
            this.firstMouseY = mouseY;
        }
        if (mouseX != this.firstMouseX || mouseY != this.firstMouseY) {
            this.mouseSelects = true;
        }
        if (this.mouseSelects) {
            int hovered = slotAt(mouseX, mouseY);
            if (hovered >= 0) {
                this.selected = hovered;
            }
        }
        int x = left(), y = top();
        blit(PANEL, x, y, WIDTH, HEIGHT, 128);
        drawCenteredString(
            this.fontRendererObj,
            I18n.format(MODES[this.selected].langKey()),
            this.width / 2,
            y + 7,
            0xFFFFFF);
        for (int i = 0; i < this.icons.length; i++) {
            drawSlot(x + 3 + i * SLOT_STEP, y + 27, i == this.selected, this.icons[i]);
        }
        String f4 = EnumChatFormatting.AQUA + I18n.format("debug.gamemodes.press_f4") + EnumChatFormatting.RESET;
        drawCenteredString(
            this.fontRendererObj,
            I18n.format("debug.gamemodes.select_next", f4),
            this.width / 2,
            y + 63,
            0xFFFFFF);
    }

    private void drawSlot(int x, int y, boolean isSelected, ItemStack icon) {
        blit(SLOT, x, y, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        // a block is drawn scaled up: without the normals scaled back its light is almost none
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), icon, x + 5, y + 5);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glDisable(GL11.GL_LIGHTING);
        if (isSelected) {
            blit(SELECTION, x, y, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE);
        }
    }

    /** The top left w by h of a square texture of this size. */
    private void blit(ResourceLocation texture, int x, int y, int w, int h, int size) {
        this.mc.getTextureManager()
            .bindTexture(texture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        double u = (double) w / size;
        double v = (double) h / size;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + h, this.zLevel, 0.0D, v);
        t.addVertexWithUV(x + w, y + h, this.zLevel, u, v);
        t.addVertexWithUV(x + w, y, this.zLevel, u, 0.0D);
        t.addVertexWithUV(x, y, this.zLevel, 0.0D, 0.0D);
        t.draw();
    }
}
