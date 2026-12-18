package com.futureold.client.menu;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.GameSettings.Options;

/**
 * 26.4's ChatOptionsScreen (an OptionsSubScreen) over 1.7.10's chat settings (ScreenChatOptions,
 * MixinScreenChatOptions): its options in 26.4's order, of those 1.7.10 has (no narrator, command suggestions, chat
 * delay, focus on chat, hidden messages...), and then Cape, which 26.4 has in its Skin Customization (1.7.10 has none).
 * 1.7.10's own buttons go; other mods' stay (OptionsSub26 takes them into the list).
 */
public final class ChatOptions26 extends OptionsSub26 {

    public ChatOptions26(GuiScreen screen, GuiScreen parent) {
        super(screen, parent, "options.chat.title");
    }

    @Override
    public void init(List<GuiButton> buttons, int width, int height) {
        buttons.removeIf(b -> {
            Class<?> c = b.getClass();
            return c == GuiOptionButton.class || c == GuiOptionSlider.class || c == GuiButton.class && b.id == 200;
        });
        super.init(buttons, width, height);
    }

    @Override
    protected boolean adoptsOthers() {
        return true;
    }

    @Override
    protected void addOptions() {
        this.addSmall(this.option(Options.CHAT_VISIBILITY), this.option(Options.CHAT_COLOR));
        this.addSmall(this.option(Options.CHAT_LINKS), this.option(Options.CHAT_LINKS_PROMPT));
        this.addSmall(this.slider(Options.CHAT_OPACITY), this.slider(Options.CHAT_SCALE));
        this.addSmall(this.slider(Options.CHAT_WIDTH), this.slider(Options.CHAT_HEIGHT_FOCUSED));
        this.addSmall(this.slider(Options.CHAT_HEIGHT_UNFOCUSED), this.option(Options.SHOW_CAPE));
    }

    @Override
    public void action(GuiButton button) {
        if (!this.toggle(button)) {
            super.action(button);
        }
    }
}
