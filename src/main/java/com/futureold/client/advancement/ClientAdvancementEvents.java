package com.futureold.client.advancement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

/** Advancements replace achievements: L key, pause menu button, cleanup on leaving. */
public final class ClientAdvancementEvents {

    /** 26.3's keyAdvancements. */
    public static final KeyBinding KEY = new KeyBinding("key.advancements", Keyboard.KEY_L, "key.categories.misc");

    private ClientAdvancementEvents() {}

    public static void register() {
        ClientRegistry.registerKeyBinding(KEY);
        ClientAdvancementEvents events = new ClientAdvancementEvents();
        MinecraftForge.EVENT_BUS.register(events);
        FMLCommonHandler.instance()
            .bus()
            .register(events);
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        while (KEY.isPressed()) {
            if (mc.currentScreen == null && mc.thePlayer != null) {
                mc.displayGuiScreen(new AdvancementsScreen(null));
            }
        }
    }

    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiIngameMenu) {
            for (Object o : event.buttonList) {
                GuiButton b = (GuiButton) o;
                if (b.id == 5) {
                    b.displayString = I18n.format("gui.advancements");
                }
            }
        }
    }

    @SubscribeEvent
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiIngameMenu && event.button.id == 5) {
            Minecraft.getMinecraft()
                .displayGuiScreen(new AdvancementsScreen(event.gui));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft()
            .func_152344_a(ClientAdvancements::clear);
    }
}
