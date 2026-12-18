package com.futureold.mixins.early.client;

import java.io.IOException;
import java.io.InputStream;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.Fonts26;

/** Text in 26.4's font (client/Fonts26). */
@Mixin(FontRenderer.class)
public abstract class MixinFontRenderer26 implements Fonts26.Canvas {

    @Shadow
    @Final
    protected ResourceLocation locationFontTexture;
    @Shadow
    protected byte[] glyphWidth;
    @Shadow
    private int[] colorCode;
    @Shadow
    protected float posX;
    @Shadow
    protected float posY;
    /** In 1.7.10's names "blue" is the green and "green" the blue. */
    @Shadow
    private float red;
    @Shadow
    private float blue;
    @Shadow
    private float green;
    @Shadow
    private float alpha;

    @Shadow(remap = false)
    protected abstract void bindTexture(ResourceLocation location);

    @Shadow(remap = false)
    protected abstract void setColor(float r, float g, float b, float a);

    @Shadow
    private void readGlyphSizes() {}

    @Override
    public void futureold$bind(ResourceLocation texture) {
        bindTexture(texture);
    }

    @Override
    public void futureold$color(float r, float g, float b, float a) {
        setColor(r, g, b, a);
    }

    @Override
    public int futureold$colorCode(int index) {
        return this.colorCode[index];
    }

    @Override
    public int futureold$columns(char c) {
        return this.glyphWidth[c] & 255;
    }

    @Inject(method = "renderStringAtPos", at = @At("HEAD"), cancellable = true)
    private void futureold$draw(String text, boolean shadow, CallbackInfo ci) {
        FontRenderer self = (FontRenderer) (Object) this;
        if (Fonts26.draws(self, this.locationFontTexture)) {
            this.posX = Fonts26
                .draw(self, text, shadow, this.posX, this.posY, this.red, this.blue, this.green, this.alpha);
            ci.cancel();
        }
    }

    @Inject(method = "getCharWidth", at = @At("HEAD"), cancellable = true)
    private void futureold$width(char c, CallbackInfoReturnable<Integer> cir) {
        int width = Fonts26.width((FontRenderer) (Object) this, this.locationFontTexture, c);
        if (width >= 0) {
            cir.setReturnValue(width);
        }
    }

    /** 1.7.10 reads the sizes once, when the game starts: a resource pack's came only then. */
    @Inject(method = "onResourceManagerReload", at = @At("RETURN"))
    private void futureold$reload(IResourceManager resources, CallbackInfo ci) {
        Fonts26.reset((FontRenderer) (Object) this);
        if (resources != null) {
            readGlyphSizes();
        }
    }

    @Redirect(
        method = "readGlyphSizes",
        at = @At(value = "INVOKE", target = "Ljava/io/InputStream;read([B)I", remap = false),
        require = 0)
    private int futureold$readFully(InputStream in, byte[] to) throws IOException {
        return Fonts26.readFully(in, to);
    }

    @ModifyVariable(method = "bindTexture", at = @At("HEAD"), argsOnly = true, remap = false)
    private ResourceLocation futureold$japanese(ResourceLocation texture) {
        return Fonts26.page(texture);
    }
}
