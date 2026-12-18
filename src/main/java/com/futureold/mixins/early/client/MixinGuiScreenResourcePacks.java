package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.resources.I18n;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Button26;
import com.futureold.client.menu.Packs26;
import com.futureold.client.menu.Screen26Host;

/**
 * 1.7.10's resource packs screen as 26.4's (client/menu/Packs26, from the end of initGui): its two lists stay the
 * model, Open Pack Folder (2) and Done (1) stay its own, made Button26 in 26.4's footer; Done with nothing changed
 * only goes back (26.4 reloads the resources only for a change). Drawing and clicks are 26.4's (1.7.10's lists are
 * not drawn).
 */
@Mixin(GuiScreenResourcePacks.class)
public abstract class MixinGuiScreenResourcePacks extends GuiScreen {

    @Shadow
    private GuiScreen field_146965_f;

    @Shadow
    private List<?> field_146966_g;

    @Shadow
    private List<?> field_146969_h;

    @Unique
    private Packs26 futureold$packs;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            this.futureold$packs = null;
            return;
        }
        List<GuiButton> buttons = this.buttonList;
        Button26 folder = null, done = null;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            if (b.id == 2 && folder == null) {
                folder = Button26.of(b, this.width / 2 - 154, this.height - 27, 150);
                folder.tooltip = I18n.format("pack.folderInfo");
                buttons.set(i, folder);
            } else if (b.id == 1 && done == null) {
                done = Button26.of(b, this.width / 2 + 4, this.height - 27, 150);
                buttons.set(i, done);
            }
        }
        if (folder == null || done == null) {
            return;
        }
        this.futureold$packs = new Packs26(
            (GuiScreenResourcePacks) (Object) this,
            this.field_146966_g,
            this.field_146969_h);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$packs);
        this.futureold$packs.init(buttons, this.width, this.height, folder, done);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$done(GuiButton button, CallbackInfo ci) {
        if (this.futureold$packs != null && button.id == 1 && button.enabled && !this.futureold$packs.changed()) {
            ci.cancel();
            this.mc.displayGuiScreen(this.field_146965_f);
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (this.futureold$packs == null) {
            return;
        }
        ci.cancel();
        this.futureold$packs.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$packs.drawAfter(mouseX, mouseY);
    }

    /** 26.4's clicks (the search box, the lists, the focus, then the buttons), not 1.7.10's lists. */
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void futureold$click26(int x, int y, int button, CallbackInfo ci) {
        if (this.futureold$packs != null) {
            ci.cancel();
            super.mouseClicked(x, y, button);
        }
    }
}
