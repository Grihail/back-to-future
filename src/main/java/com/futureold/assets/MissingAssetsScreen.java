package com.futureold.assets;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Which of Minecraft 26.4's files are missing, how to give the mod the client jar by hand, and a retry. */
@SideOnly(Side.CLIENT)
final class MissingAssetsScreen extends GuiScreen {

    private final GuiScreen next;
    private GuiButton retry;
    private boolean working;

    MissingAssetsScreen(GuiScreen next) {
        this.next = next;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        buttonList.clear();
        int y = Math.min(height - 28, height / 2 + 60);
        retry = new GuiButton(0, width / 2 - 154, y, 150, 20, I18n.format("futureold.assets.retry"));
        buttonList.add(retry);
        buttonList.add(new GuiButton(1, width / 2 + 4, y, 150, 20, I18n.format("futureold.assets.continue")));
    }

    @Override
    public void updateScreen() {
        retry.enabled = !working;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0 && !working) {
            working = true;
            RemoteAssets.retry(this);
        } else if (button.id == 1) {
            mc.displayGuiScreen(next);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == 1) {
            mc.displayGuiScreen(next);
        }
    }

    /** The retry ended (the game's thread). */
    void retried() {
        working = false;
        if (RemoteAssets.missing() == 0 && mc.currentScreen == this) {
            mc.displayGuiScreen(next);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int wrap = Math.min(width - 40, 360);
        List<String> lines = new ArrayList<>();
        lines.addAll(
            fontRendererObj.listFormattedStringToWidth(
                I18n.format("futureold.assets.missing", RemoteAssets.missing()),
                wrap));
        lines.add("");
        if (RemoteAssets.noJar()) {
            lines.addAll(fontRendererObj.listFormattedStringToWidth(I18n.format("futureold.assets.launch"), wrap));
        }
        lines.addAll(fontRendererObj.listFormattedStringToWidth(I18n.format("futureold.assets.drop"), wrap));
        File drop = RemoteAssets.drop();
        int pathAt = lines.size();
        if (drop != null) {
            lines.addAll(fontRendererObj.listFormattedStringToWidth(drop.getAbsolutePath(), wrap));
        }
        int y = Math.max(10, height / 2 + 50 - lines.size() * 10 - 24);
        drawCenteredString(fontRendererObj, I18n.format("futureold.assets.title"), width / 2, y, 0xFFFFFF);
        y += 20;
        for (int i = 0; i < lines.size(); i++) {
            drawCenteredString(fontRendererObj, lines.get(i), width / 2, y, i >= pathAt ? 0xFFFF55 : 0xBBBBBB);
            y += 10;
        }
        if (working) {
            String status = RemoteAssets.status();
            drawCenteredString(
                fontRendererObj,
                I18n.format("futureold.assets.working") + (status == null ? "" : " " + status),
                width / 2,
                y + 4,
                0x808080);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
