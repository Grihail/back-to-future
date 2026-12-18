package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.WorldSelect26;
import com.futureold.client.menu.WorldSelectHost;

/**
 * 26.4's world list over 1.7.10's (client/menu/WorldSelect26): its saves, buttons and actions stay, the list, the
 * search box and the buttons' places are 26.4's (from the end of initGui, before Forge's InitGuiEvent.Post), and
 * drawScreen draws 26.4's in place of 1.7.10's GuiSlot (which, not drawn, takes no input). Input —
 * MixinGuiScreenWorldSelect. With 1.7.10's interface (ModConfig.modernInterface false) none of it.
 */
@Mixin(GuiSelectWorld.class)
public abstract class MixinGuiSelectWorld extends GuiScreen implements WorldSelectHost {

    @Shadow
    protected GuiScreen field_146632_a;

    @Shadow
    private int field_146640_r;

    @Shadow
    private List<?> field_146639_s;

    @Shadow
    private GuiButton field_146642_y;

    @Shadow
    private GuiButton field_146641_z;

    @Shadow
    private GuiButton field_146630_A;

    @Shadow
    private GuiButton field_146631_B;

    @Unique
    private WorldSelect26 futureold$select;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$list26(CallbackInfo ci) {
        if (!ModConfig.modernInterface || this.field_146639_s == null) {
            return; // 1.7.10's interface; or the level list failed: 1.7.10 shows its error screen
        }
        if (this.futureold$select == null) {
            this.futureold$select = new WorldSelect26((GuiSelectWorld) (Object) this);
        }
        List<GuiButton> buttons = (List<GuiButton>) this.buttonList;
        this.futureold$select.init(buttons, this.field_146639_s, this.width, this.height);
        for (GuiButton b : buttons) {
            switch (b.id) {
                case 1:
                    this.field_146641_z = b;
                    break;
                case 2:
                    this.field_146642_y = b;
                    break;
                case 6:
                    this.field_146630_A = b;
                    break;
                case 7:
                    this.field_146631_B = b;
                    break;
                default:
                    break;
            }
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (this.futureold$select == null) {
            return;
        }
        ci.cancel();
        this.futureold$select.draw(mouseX, mouseY);
        if (this.mc.currentScreen != (Object) this) {
            return; // opened Create New World instead
        }
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$select.drawTooltips(mouseX, mouseY);
    }

    @Override
    public WorldSelect26 futureold$worldSelect() {
        return this.futureold$select;
    }

    @Override
    public void futureold$setSelected(int index) {
        this.field_146640_r = index;
    }

    @Override
    public GuiScreen futureold$parent() {
        return this.field_146632_a;
    }

    @Override
    public void futureold$press(GuiButton press) {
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
            MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.ActionPerformedEvent.Post(this, event.button, this.buttonList));
        }
    }
}
