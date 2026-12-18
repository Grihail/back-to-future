package com.futureold.client.menu;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;

import com.futureold.client.ElytraControls;

/**
 * 26.4's ControlsScreen (an OptionsSubScreen, from the options' Controls..., MixinGuiOptions): Mouse Settings... and
 * Key Binds... (1.7.10's controls screen, GuiControls, which is 26.4's KeyBindsScreen: KeyBinds26), then its switches —
 * of which 1.7.10 has none (sneak and sprint toggles, auto-jump...): only the mod's Elytra Controls
 * (client/ElytraControls), not 26.4's. And 26.4's MouseSettingsScreen (Mouse): 1.7.10's sensitivity and inverted
 * mouse where 26.4 has its sensitivity and Invert Mouse Y, then its touchscreen (26.4 has none).
 */
public final class Controls26 extends OptionsSub26 {

    private Button26 mouse, keys, elytra;

    public Controls26(GuiScreen screen, GuiScreen parent) {
        super(screen, parent, "controls.title");
    }

    public static GuiScreen create(GuiScreen parent) {
        return new GuiScreen26(s -> new Controls26(s, parent));
    }

    @Override
    protected void addOptions() {
        this.mouse = this.button(I18n.format("options.mouse_settings"));
        this.keys = this.button(I18n.format("controls.keybinds"));
        this.addSmall(this.mouse, this.keys);
        this.elytra = this.button(ElytraControls.caption());
        this.elytra.tooltip = ElytraControls.tooltip();
        this.addSmall(this.elytra, null);
    }

    @Override
    public void action(GuiButton button) {
        if (button == this.mouse) {
            this.mc.displayGuiScreen(new GuiScreen26(s -> new Mouse(s, this.screen)));
        } else if (button == this.keys) {
            this.mc.displayGuiScreen(new GuiControls(this.screen, this.mc.gameSettings));
        } else if (button == this.elytra) {
            ElytraControls.toggle();
            this.elytra.displayString = ElytraControls.caption();
            this.elytra.tooltip = ElytraControls.tooltip();
        } else {
            super.action(button);
        }
    }

    /** 26.4's MouseSettingsScreen with 1.7.10's mouse options. */
    public static final class Mouse extends OptionsSub26 {

        public Mouse(GuiScreen screen, GuiScreen parent) {
            super(screen, parent, "options.mouse_settings.title");
        }

        @Override
        protected void addOptions() {
            this.addSmall(this.slider(GameSettings.Options.SENSITIVITY), this.option(GameSettings.Options.INVERT_MOUSE));
            this.addSmall(this.option(GameSettings.Options.TOUCHSCREEN), null);
        }

        @Override
        public void action(GuiButton button) {
            if (!this.toggle(button)) {
                super.action(button);
            }
        }
    }
}
