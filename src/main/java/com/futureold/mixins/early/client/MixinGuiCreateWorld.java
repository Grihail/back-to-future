package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.storage.WorldInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.WorldDifficulty;
import com.futureold.client.WorldTypeMenu;
import com.futureold.client.menu.CreateWorld26;
import com.futureold.client.menu.CreateWorldHost;
import com.futureold.client.menu.Screen26Host;
import com.futureold.worldgen.platform.WorldTypes26;

/**
 * The world type with 26.3's generator ({@link WorldTypes26}) chosen when the screen opens, and the world type button
 * opens a drop-down list of the types ({@link WorldTypeMenu}) in place of cycling them; while the list is open it
 * takes the clicks and is drawn after the screen. The new world's own difficulty (com.futureold.WorldDifficulty: by
 * default normal, as 26.4's WorldCreationUiState, a recreated world's its own) goes with its WorldSettings. And 26.4's screen over it
 * (client/menu/CreateWorld26, from the end of initGui, before Forge's InitGuiEvent.Post): the buttons stay 1.7.10's
 * (and the fields point at their 26.4 copies), "more world options" is the World tab; input through
 * MixinGuiScreenMenu26 (clicks from here, through GuiScreen's), keys from 1.7.10's keyTyped first. With 1.7.10's
 * interface (ModConfig.modernInterface false) none of 26.4's.
 */
@Mixin(GuiCreateWorld.class)
public abstract class MixinGuiCreateWorld extends GuiScreen implements CreateWorldHost {

    @Shadow
    private GuiScreen field_146332_f;

    @Shadow
    private GuiTextField field_146333_g;

    @Shadow
    private GuiTextField field_146335_h;

    @Shadow
    private String field_146336_i;

    @Shadow
    private String field_146342_r;

    @Shadow
    private boolean field_146341_s;

    @Shadow
    private boolean field_146340_t;

    @Shadow
    private boolean field_146338_v;

    @Shadow
    private boolean field_146337_w;

    @Shadow
    private boolean field_146344_y;

    @Shadow
    private GuiButton field_146343_z;

    @Shadow
    private GuiButton field_146324_A;

    @Shadow
    private GuiButton field_146325_B;

    @Shadow
    private GuiButton field_146326_C;

    @Shadow
    private GuiButton field_146320_D;

    @Shadow
    private GuiButton field_146321_E;

    @Shadow
    private GuiButton field_146322_F;

    @Shadow
    private int field_146331_K;

    @Shadow
    public String field_146334_a;

    @Shadow
    private void func_146319_h() {}

    @Shadow
    private void func_146316_a(boolean moreOptions) {}

    @Unique
    private final WorldTypeMenu futureold$menu = new WorldTypeMenu();

    @Unique
    private EnumDifficulty futureold$difficulty;

    @Unique
    private CreateWorld26 futureold$create;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$firstType(GuiScreen parent, CallbackInfo ci) {
        if (WorldTypes26.first() != null) {
            field_146331_K = WorldTypes26.first()
                .getWorldTypeID();
        }
        this.futureold$difficulty = EnumDifficulty.NORMAL;
    }

    @Inject(method = "initGui", at = @At("HEAD"))
    private void futureold$closeMenu(CallbackInfo ci) {
        futureold$menu.close();
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        this.futureold$create = new CreateWorld26((GuiCreateWorld) (Object) this);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$create);
        List<GuiButton> buttons = (List<GuiButton>) this.buttonList;
        this.futureold$create.init(buttons, this.width, this.height, this.field_146333_g, this.field_146335_h);
        for (GuiButton b : buttons) {
            switch (b.id) {
                case 2:
                    this.field_146343_z = b;
                    break;
                case 3:
                    this.field_146324_A = b;
                    break;
                case 4:
                    this.field_146325_B = b;
                    break;
                case 5:
                    this.field_146320_D = b;
                    break;
                case 6:
                    this.field_146321_E = b;
                    break;
                case 7:
                    this.field_146326_C = b;
                    break;
                case 8:
                    this.field_146322_F = b;
                    break;
                default:
                    break;
            }
        }
        this.field_146333_g = this.futureold$create.name;
        this.field_146335_h = this.futureold$create.seed;
        this.func_146316_a(this.field_146344_y);
        this.func_146319_h();
    }

    @Inject(method = "func_146319_h", at = @At("TAIL"))
    private void futureold$labels26(CallbackInfo ci) {
        if (this.futureold$create != null) {
            this.futureold$create.refresh();
        }
    }

    @Inject(method = "func_146316_a", at = @At("TAIL"))
    private void futureold$tab26(boolean moreOptions, CallbackInfo ci) {
        if (this.futureold$create != null) {
            this.futureold$create.showTab();
        }
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$openMenu(GuiButton button, CallbackInfo ci) {
        if (button.enabled && button == field_146320_D) {
            futureold$menu.open(button, height, fontRendererObj);
            ci.cancel();
        } else if (button.id == CreateWorld26.DIFFICULTY && this.futureold$create != null) {
            ci.cancel();
            if (button.enabled) {
                this.futureold$create.cycleDifficulty();
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void futureold$pick(int mx, int my, int mouseButton, CallbackInfo ci) {
        if (!futureold$menu.isOpen()) {
            if (this.futureold$create != null) {
                // the text boxes are 26.4's to click (MixinGuiScreenMenu26 → CreateWorld26)
                ci.cancel();
                super.mouseClicked(mx, my, mouseButton);
            }
            return;
        }
        ci.cancel();
        if (mouseButton != 0) {
            futureold$menu.close();
            return;
        }
        int id = futureold$menu.click(mx, my);
        if (id >= 0 && id != field_146331_K) {
            // as 1.7.10's cycling does on each step
            field_146331_K = id;
            field_146334_a = "";
            func_146319_h();
            func_146316_a(field_146344_y);
        }
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void futureold$escape(char c, int key, CallbackInfo ci) {
        if (futureold$menu.isOpen() && key == 1) {
            futureold$menu.close();
            ci.cancel();
        } else if (this.futureold$create != null && this.futureold$create.key(c, key)) {
            ci.cancel();
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mx, int my, float partialTicks, CallbackInfo ci) {
        if (this.futureold$create == null) {
            return;
        }
        ci.cancel();
        this.futureold$create.draw(mx, my);
        super.drawScreen(mx, my, partialTicks);
        if (!field_146320_D.visible) {
            futureold$menu.close();
        }
        if (futureold$menu.isOpen()) {
            futureold$menu.draw(mc, mx, my, field_146331_K);
        } else {
            this.futureold$create.drawAfter(mx, my);
        }
    }

    @Inject(method = "drawScreen", at = @At("RETURN"))
    private void futureold$drawMenu(int mx, int my, float partialTicks, CallbackInfo ci) {
        if (!field_146320_D.visible) {
            futureold$menu.close();
        }
        futureold$menu.draw(mc, mx, my, field_146331_K);
    }

    @Inject(method = "func_146318_a", at = @At("TAIL"))
    private void futureold$recreate(WorldInfo info, CallbackInfo ci) {
        EnumDifficulty own = WorldDifficulty.of(info);
        if (own != null) {
            this.futureold$difficulty = own;
        }
    }

    @ModifyArg(
        method = "actionPerformed",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;launchIntegratedServer(Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/world/WorldSettings;)V"),
        index = 2)
    private WorldSettings futureold$withDifficulty(WorldSettings settings) {
        WorldDifficulty.set(settings, this.field_146337_w ? EnumDifficulty.HARD : this.futureold$difficulty);
        return settings;
    }

    @Override
    public String futureold$gameMode() {
        return this.field_146342_r;
    }

    @Override
    public boolean futureold$hardcore() {
        return this.field_146337_w;
    }

    @Override
    public boolean futureold$structures() {
        return this.field_146341_s;
    }

    @Override
    public boolean futureold$bonusChest() {
        return this.field_146338_v;
    }

    @Override
    public boolean futureold$commands() {
        return this.field_146340_t;
    }

    @Override
    public int futureold$worldType() {
        return this.field_146331_K;
    }

    @Override
    public String futureold$folder() {
        return this.field_146336_i;
    }

    @Override
    public EnumDifficulty futureold$difficulty() {
        return this.futureold$difficulty;
    }

    @Override
    public void futureold$setDifficulty(EnumDifficulty difficulty) {
        this.futureold$difficulty = difficulty;
    }

    @Override
    public boolean futureold$moreOptions() {
        return this.field_146344_y;
    }

    @Override
    public void futureold$showMoreOptions(boolean more) {
        this.func_146316_a(more);
    }

    @Override
    public GuiScreen futureold$parent() {
        return this.field_146332_f;
    }
}
