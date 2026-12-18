package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.TitleScreen26;

/**
 * 26.4's title screen over 1.7.10's (client/menu/TitleScreen26): the buttons are made 26.4's at 26.4's places at the
 * end of initGui (before Forge's InitGuiEvent.Post, so the buttons other mods add stay theirs), and drawScreen draws
 * 26.4's panorama, logo and splash in place of 1.7.10's; the buttons, Forge's main menu text and 1.7.10's notice of an
 * old OpenGL stay. Keys move 26.4's keyboard focus over the buttons (1.7.10's screen takes no keys). With 1.7.10's
 * interface (ModConfig.modernInterface false) none of it.
 */
@Mixin(GuiMainMenu.class)
public abstract class MixinGuiMainMenu extends GuiScreen {

    @Shadow
    private GuiButton buttonResetDemo;

    @Shadow
    private String field_92025_p;

    @Shadow
    private String field_146972_A;

    @Shadow
    private int field_92024_r;

    @Shadow
    private int field_92022_t;

    @Shadow
    private int field_92021_u;

    @Shadow
    private int field_92020_v;

    @Shadow
    private int field_92019_w;

    @Unique
    private final TitleScreen26 futureold$title = new TitleScreen26();

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$buttons26(CallbackInfo ci) {
        // ModConfig.realmsButton over Hodgepodge's disableRealmsButton (which hides it before this): shown or hidden,
        // and Forge's Mods beside it or alone in its row
        for (Object o : this.buttonList) {
            GuiButton b = (GuiButton) o;
            if (b.getClass() == GuiButton.class && b.id == 14) {
                b.visible = ModConfig.realmsButton;
            }
        }
        for (Object o : this.buttonList) {
            GuiButton b = (GuiButton) o;
            if (b.getClass() == GuiButton.class && b.id == 6) {
                b.xPosition = ModConfig.realmsButton ? this.width / 2 + 2 : this.width / 2 - 100;
                b.width = ModConfig.realmsButton ? 98 : 200;
            }
        }
        if (!ModConfig.modernInterface) {
            return;
        }
        GuiButton resetDemo = futureold$title
            .init((List<GuiButton>) this.buttonList, this.width, this.height, this.mc.isDemo());
        if (resetDemo != null) {
            this.buttonResetDemo = resetDemo;
        }
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        ci.cancel();
        List<GuiButton> buttons = (List<GuiButton>) this.buttonList;
        futureold$title.drawBackground(buttons, this.width, this.height, mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        futureold$title.drawForeground(this.fontRendererObj, this.width, this.height);
        ForgeHooksClient.renderMainMenu((GuiMainMenu) (Object) this, this.fontRendererObj, this.width, this.height);
        if (this.field_92025_p != null && this.field_92025_p.length() > 0) {
            drawRect(
                this.field_92022_t - 2,
                this.field_92021_u - 2,
                this.field_92020_v + 2,
                this.field_92019_w - 1,
                1428160512);
            this.drawString(this.fontRendererObj, this.field_92025_p, this.field_92022_t, this.field_92021_u, -1);
            this.drawString(
                this.fontRendererObj,
                this.field_146972_A,
                (this.width - this.field_92024_r) / 2,
                buttons.get(0).yPosition - 12,
                -1);
        }
        futureold$title.drawTooltips(buttons, this.fontRendererObj, mouseX, mouseY, this.width, this.height);
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void futureold$click26(int mouseX, int mouseY, int button, CallbackInfo ci) {
        if (ModConfig.modernInterface) {
            futureold$title.mouseClicked((List<GuiButton>) this.buttonList, mouseX, mouseY, button);
        }
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "keyTyped", at = @At("HEAD"))
    private void futureold$keys26(char typed, int keyCode, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        GuiButton press = futureold$title.key((List<GuiButton>) this.buttonList, keyCode, this.width, this.height);
        if (press != null) {
            // as GuiScreen.mouseClicked presses one, with Forge's events
            GuiScreenEvent.ActionPerformedEvent.Pre event = new GuiScreenEvent.ActionPerformedEvent.Pre(
                this,
                press,
                this.buttonList);
            if (MinecraftForge.EVENT_BUS.post(event)) {
                return;
            }
            event.button.func_146113_a(this.mc.getSoundHandler());
            this.actionPerformed(event.button);
            if (this.equals(this.mc.currentScreen)) {
                MinecraftForge.EVENT_BUS
                    .post(new GuiScreenEvent.ActionPerformedEvent.Post(this, event.button, this.buttonList));
            }
        }
    }
}
