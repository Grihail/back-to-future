package com.futureold.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;

/**
 * 26.4's slider (AbstractSliderButton, OptionInstance's slider) in place of 1.7.10's GuiOptionSlider of the same option
 * and id: widget/slider (highlighted while focused from the keyboard without changing the value), its handle
 * widget/slider_handle (highlighted under the mouse, or while the keyboard changes the value) 8 wide, the label as a
 * button's; a click or a drag sets the value from the mouse (4 in from each side), the click sounds on release;
 * Enter or Space switches the arrows between moving the focus and changing the value (a step of a pixel), which a
 * focus by the mouse or Tab starts with. The value is the game setting's, as 1.7.10's slider sets it; a slider of
 * something else (the sound levels) takes its value and label from its subclass, which applies the value (apply). The
 * cursor over it is AbstractWidget.handleCursor's (Cursors26).
 */
public class Slider26 extends GuiOptionSlider {

    /** null for a slider not of a game setting (the subclass's apply sets the value). */
    private final GameSettings.Options option;
    /** The value, normalized (0 to 1). */
    protected float value;
    private boolean dragging;
    private boolean focused;
    private boolean canChangeValue;
    private boolean hovered;
    /** In a list (List26): the rows' top and bottom, outside which it is neither drawn nor clicked. */
    public int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;

    public Slider26(GuiOptionSlider b, GameSettings.Options option, int x, int y, int width) {
        super(b.id, x, y, option);
        this.width = width;
        this.enabled = b.enabled;
        this.visible = b.visible;
        this.option = option;
        Minecraft mc = Minecraft.getMinecraft();
        this.value = option.normalizeValue(mc.gameSettings.getOptionFloatValue(option));
        this.displayString = mc.gameSettings.getKeyBinding(option);
    }

    /**
     * A slider not of a game setting: its normalized value and label; apply sets them. (GuiOptionSlider needs an
     * option: any float one, whose value it reads and nothing else.)
     */
    protected Slider26(int id, int x, int y, int width, float value, String label) {
        super(id, x, y, GameSettings.Options.SENSITIVITY);
        this.width = width;
        this.option = null;
        this.value = value;
        this.displayString = label;
    }

    void setFocused(boolean focused, boolean byArrow) {
        if (focused && !this.focused) {
            this.canChangeValue = !byArrow;
        }
        if (!focused) {
            this.canChangeValue = false;
        }
        this.focused = focused;
    }

    /** keyPressed while focused: true when taken. */
    boolean key(int keyCode) {
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER || keyCode == Keyboard.KEY_SPACE) {
            this.canChangeValue = !this.canChangeValue;
            return true;
        }
        if (this.canChangeValue && (keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT)) {
            this.setValue(this.value + (keyCode == Keyboard.KEY_LEFT ? -1.0F : 1.0F) / (this.width - 8));
            return true;
        }
        return false;
    }

    private void setValue(float v) {
        this.apply(Math.max(0.0F, Math.min(1.0F, v)));
    }

    /** applyValue and updateMessage: the normalized value v (0 to 1) set, value and the label after it. */
    protected void apply(float v) {
        Minecraft mc = Minecraft.getMinecraft();
        float f = this.option.denormalizeValue(v);
        mc.gameSettings.setOptionFloatValue(this.option, f);
        this.value = this.option.normalizeValue(f);
        this.displayString = mc.gameSettings.getKeyBinding(this.option);
    }

    private void fromMouse(int mouseX) {
        this.setValue((float) (mouseX - (this.xPosition + 4)) / (float) (this.width - 8));
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible || this.yPosition >= this.clipBottom || this.yPosition + this.height <= this.clipTop) {
            return;
        }
        boolean clip = this.yPosition < this.clipTop || this.yPosition + this.height > this.clipBottom;
        if (clip) {
            Menu26.clip(this.clipTop, this.clipBottom);
        }
        this.drawClipped(mc, mouseX, mouseY);
        if (clip) {
            Menu26.unclip();
        }
    }

    private void drawClipped(Minecraft mc, int mouseX, int mouseY) {
        this.hovered = mouseY >= this.clipTop && mouseY < this.clipBottom
            && mouseX >= this.xPosition
            && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
        this.field_146123_n = this.hovered;
        Cursors26.widget(this.hovered, this.enabled);
        if (this.dragging) {
            this.fromMouse(mouseX);
        }
        boolean keyboard = Menu26.keyboard;
        ResourceLocation track = this.enabled && this.focused && !this.canChangeValue && keyboard
            ? Menu26.SLIDER_HIGHLIGHTED
            : Menu26.SLIDER;
        ResourceLocation handle = !this.enabled || !this.hovered && (!this.canChangeValue || !keyboard)
            ? Menu26.SLIDER_HANDLE
            : Menu26.SLIDER_HANDLE_HIGHLIGHTED;
        Menu26.nineSlice(track, 200, 20, 1, this.xPosition, this.yPosition, this.width, this.height, 1.0F);
        Menu26.nineSlice(
            handle,
            8,
            20,
            2,
            2,
            2,
            3,
            this.xPosition + (int) (this.value * (this.width - 8)),
            this.yPosition,
            8,
            this.height,
            1.0F,
            false);
        Menu26.scrollingText(
            mc.fontRenderer,
            this.displayString,
            this.xPosition + 2,
            this.xPosition + this.width - 2,
            this.yPosition,
            this.yPosition + this.height,
            this.enabled ? 0xFFFFFF : 0xA0A0A0,
            1.0F);
    }

    @Override
    protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {}

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (this.enabled && this.visible
            && mouseY >= this.clipTop
            && mouseY < this.clipBottom
            && mouseX >= this.xPosition
            && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height) {
            this.dragging = true;
            this.fromMouse(mouseX);
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY) {
        if (this.dragging) {
            this.dragging = false;
            Minecraft.getMinecraft()
                .getSoundHandler()
                .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
        }
    }

    /** No sound on the press: 26.4's slider sounds on release. */
    @Override
    public void func_146113_a(SoundHandler soundHandler) {}
}
