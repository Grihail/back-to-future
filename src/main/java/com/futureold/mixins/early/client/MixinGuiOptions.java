package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.world.EnumDifficulty;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Button26;
import com.futureold.client.menu.Controls26;
import com.futureold.client.menu.Options26;
import com.futureold.client.menu.Screen26Host;
import com.futureold.network.SignNet;

/** 26.4 options screen over 1.7.10's; the difficulty button always edits the current world's difficulty. */
@Mixin(GuiOptions.class)
public abstract class MixinGuiOptions extends GuiScreen {

    @Shadow
    @Final
    private GuiScreen field_146441_g;

    @Unique
    private Options26 futureold$options;

    @Unique
    private boolean futureold$ownWorld() {
        return this.mc.theWorld != null && this.mc.isIntegratedServerRunning();
    }

    /** The difficulty button's label, whether it is active and its tooltip. */
    @Unique
    private void futureold$difficultyButton(GuiButton b) {
        String tooltip;
        if (this.mc.theWorld == null) {
            b.displayString = I18n.format("options.difficulty");
            b.enabled = false;
            tooltip = I18n.format("futureold.options.difficulty.world");
        } else if (this.mc.theWorld.getWorldInfo().isHardcoreModeEnabled()) {
            b.displayString = I18n.format("options.difficulty") + ": " + I18n.format("options.difficulty.hardcore");
            b.enabled = false;
            tooltip = null;
        } else {
            EnumDifficulty d = this.mc.theWorld.difficultySetting;
            boolean own = this.futureold$ownWorld();
            b.displayString = I18n.format(own ? "options.difficulty" : "options.difficulty.online") + ": "
                + I18n.format(d.getDifficultyResourceKey());
            boolean locked = own && com.futureold.WorldDifficulty.locked(
                this.mc.getIntegratedServer().worldServers[0].getWorldInfo());
            b.enabled = own && !locked;
            tooltip = I18n.format(
                locked ? "options.worldOptions.difficulty.disabled.locked.tooltip"
                    : d.getDifficultyResourceKey() + ".info");
        }
        if (b instanceof Button26) {
            ((Button26) b).tooltip = tooltip;
        }
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        int difficulty = GameSettings.Options.DIFFICULTY.returnEnumOrdinal();
        if (ModConfig.modernInterface) {
            this.futureold$options = new Options26((GuiOptions) (Object) this, this.field_146441_g);
            ((Screen26Host) this).futureold$setScreen26(this.futureold$options);
            this.futureold$options.init((List<GuiButton>) this.buttonList, this.width, this.height);
        }
        for (Object o : this.buttonList) {
            GuiButton b = (GuiButton) o;
            if (b.id == difficulty) {
                this.futureold$difficultyButton(b);
            }
        }
    }

    /** Difficulty button cycles the world's difficulty; Controls opens 26.4's controls screen. */
    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$difficulty(GuiButton button, CallbackInfo ci) {
        if (button.id == 100 && this.futureold$options != null && button.enabled) {
            ci.cancel();
            this.mc.gameSettings.saveOptions();
            this.mc.displayGuiScreen(Controls26.create(this));
            return;
        }
        if (!button.enabled || button.id != GameSettings.Options.DIFFICULTY.returnEnumOrdinal()) {
            return;
        }
        ci.cancel();
        if (this.futureold$ownWorld() && !this.mc.theWorld.getWorldInfo()
            .isHardcoreModeEnabled()
            && !com.futureold.WorldDifficulty.locked(this.mc.getIntegratedServer().worldServers[0].getWorldInfo())) {
            EnumDifficulty next = EnumDifficulty
                .getDifficultyEnum((this.mc.theWorld.difficultySetting.getDifficultyId() + 1) & 3);
            this.mc.theWorld.difficultySetting = next;
            SignNet.setDifficulty(next);
        }
        this.futureold$difficultyButton(button);
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (this.futureold$options == null) {
            return;
        }
        ci.cancel();
        this.futureold$options.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$options.drawAfter(mouseX, mouseY);
    }
}
