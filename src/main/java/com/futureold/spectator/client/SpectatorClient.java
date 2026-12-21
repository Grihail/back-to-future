package com.futureold.spectator.client;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import org.lwjgl.input.Keyboard;

import com.futureold.network.SignNet;
import com.futureold.spectator.GameModeChoice;
import com.futureold.spectator.Spectators;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

/** Spectator on the client: flight, speed on the mouse wheel, no hand or bars, game mode keys. */
public final class SpectatorClient {

    private static final float BASE_FLY_SPEED = 0.05F;
    private static final float[] SPEED_LEVELS = { 0.25F, 0.5F, 1.0F, 2.0F, 3.0F, 4.0F, 6.0F, 8.0F, 12.0F, 16.0F };

    private boolean wasSpectator;
    private int speedLevel = 2;
    private GameModeChoice lastMode;
    private GameModeChoice previousMode;
    /** The debug screen's state before F3 went down: 1.7.10 toggles it at once, before F4 can follow. */
    private boolean debugBeforeF3;
    /** The toggle is held back for the frame being drawn. */
    private boolean debugHeldBack;
    private boolean debugPending;

    // ------------------------------------------------------------------ its flight

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!event.side.isClient() || event.player != mc.thePlayer) {
            return;
        }
        EntityPlayer player = event.player;
        Spectators.clientPlayer = player;
        trackGameMode(player);

        // the controller only knows 1.7.10's modes, so use Adventure and restore the real mode after
        if (Spectators.clientApplyGameType && mc.playerController != null) {
            Spectators.clientApplyGameType = false;
            mc.playerController.setGameType(
                Spectators.clientSpectator ? WorldSettings.GameType.ADVENTURE
                    : WorldSettings.GameType.getByID(Spectators.clientGameType));
        }

        if (Spectators.clientSpectator) {
            // set at both ends of the tick, or landing and onGround would end the flight
            player.capabilities.allowFlying = true;
            player.capabilities.isFlying = true;
            player.noClip = true;
            player.fallDistance = 0.0F;
            player.onGround = false;
            player.setSprinting(false);
            if (event.phase == TickEvent.Phase.START) {
                move(mc, player);
            }
            this.wasSpectator = true;
        } else if (this.wasSpectator) {
            player.noClip = false;
            player.capabilities.setFlySpeed(BASE_FLY_SPEED);
            this.wasSpectator = false;
        }
    }

    /** Across by the fly speed (holding Shift, the usual one), up and down on top of vanilla's 0.15 a tick. */
    private void move(Minecraft mc, EntityPlayer player) {
        boolean inGame = mc.currentScreen == null;
        boolean sneak = inGame && mc.gameSettings.keyBindSneak.getIsKeyPressed();
        boolean jump = inGame && mc.gameSettings.keyBindJump.getIsKeyPressed();
        float multiplier = SPEED_LEVELS[this.speedLevel];
        player.capabilities.setFlySpeed(BASE_FLY_SPEED * (sneak ? 1.0F : multiplier));
        int direction = (jump ? 1 : 0) - (sneak ? 1 : 0);
        player.motionY += 0.15D * (multiplier - 1.0F) * direction;
    }

    /** The wheel changes the fly speed (26.3's MouseHandler.onScroll); no button reaches the other handlers. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onMouse(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!Spectators.clientSpectator || mc.currentScreen != null) {
            return;
        }
        if (event.dwheel != 0) {
            int level = this.speedLevel + (event.dwheel > 0 ? 1 : -1);
            this.speedLevel = Math.max(0, Math.min(SPEED_LEVELS.length - 1, level));
            mc.ingameGUI.func_110326_a(
                I18n.format("futureold.spectator.fly_speed", String.valueOf(SPEED_LEVELS[this.speedLevel])),
                false);
            event.setCanceled(true);
        } else if (event.button != -1) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ no target

    /** Clears the spectator's target at both ends of the tick and at each frame start. */
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase == TickEvent.Phase.START) {
            releaseDebugScreen(mc);
            if (!Keyboard.isKeyDown(Keyboard.KEY_F3)) {
                this.debugBeforeF3 = mc.gameSettings.showDebugInfo;
            }
        }
        if (Spectators.clientSpectator) {
            clearTarget(mc);
            if (mc.playerController != null) {
                mc.playerController.resetBlockRemoving();
            }
        }
    }

    /** The first event of a frame after aiming, before anything of the world is drawn. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onFrameStart(EntityViewRenderEvent.FogColors event) {
        if (Spectators.clientSpectator) {
            clearTarget(Minecraft.getMinecraft());
        }
    }

    private static void clearTarget(Minecraft mc) {
        mc.objectMouseOver = null;
        mc.pointedEntity = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBlockHighlight(DrawBlockHighlightEvent event) {
        if (Spectators.clientSpectator) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ no sound of its own in water

    /** Other mods play the sounds of water past the event of an entity's sound. */
    private static final String[] WATER_SOUNDS = { "splash", "swim", "underwater", "bubble" };

    /** How far from its body a sound is still its own. */
    private static final double OWN_SOUND_RANGE = 2.0D;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlaySound(PlaySoundEvent17 event) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (!Spectators.clientSpectator || player == null || event.result == null || !isWaterSound(event.name)) {
            return;
        }
        ISound sound = event.result;
        if (sound.getAttenuationType() == ISound.AttenuationType.NONE || player.boundingBox
            .expand(OWN_SOUND_RANGE, OWN_SOUND_RANGE, OWN_SOUND_RANGE)
            .isVecInside(
                net.minecraft.util.Vec3
                    .createVectorHelper(sound.getXPosF(), sound.getYPosF(), sound.getZPosF()))) {
            event.result = null;
        }
    }

    private static boolean isWaterSound(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String part : WATER_SOUNDS) {
            if (lower.contains(part)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ the screen

    /** A spectator has no health, hunger, armor or hotbar. */
    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (!Spectators.clientSpectator) {
            return;
        }
        switch (event.type) {
            case HEALTH:
            case FOOD:
            case ARMOR:
            case AIR:
            case EXPERIENCE:
            case HOTBAR:
            case HEALTHMOUNT:
            case JUMPBAR:
                event.setCanceled(true);
                break;
            default:
                break;
        }
    }

    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        if (Spectators.clientSpectator) {
            event.setCanceled(true);
        }
    }

    /** Inside a block its texture does not cover the view. */
    @SubscribeEvent
    public void onBlockOverlay(RenderBlockOverlayEvent event) {
        if (Spectators.clientSpectator && event.overlayType == RenderBlockOverlayEvent.OverlayType.BLOCK) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ F3 + F4, F3 + N

    /** F3 toggles the debug screen on release if nothing else was pressed, like 26.3. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onOverlayStart(RenderGameOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.type == RenderGameOverlayEvent.ElementType.ALL && Keyboard.isKeyDown(Keyboard.KEY_F3)
            && mc.gameSettings.showDebugInfo != this.debugBeforeF3) {
            this.debugPending = mc.gameSettings.showDebugInfo;
            mc.gameSettings.showDebugInfo = this.debugBeforeF3;
            this.debugHeldBack = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onOverlayEnd(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.ALL) {
            releaseDebugScreen(Minecraft.getMinecraft());
        }
    }

    /** At the start of every tick too: a mod that cancels the overlay leaves the Post event out. */
    private void releaseDebugScreen(Minecraft mc) {
        if (this.debugHeldBack) {
            this.debugHeldBack = false;
            mc.gameSettings.showDebugInfo = this.debugPending;
        }
    }

    /** F3+F4 opens the game mode switcher; F3+N toggles spectator. Never in hardcore. */
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        int key = Keyboard.getEventKey();
        if (key != Keyboard.KEY_F4 && key != Keyboard.KEY_N || !Keyboard.getEventKeyState()
            || !Keyboard.isKeyDown(Keyboard.KEY_F3)
            || mc.currentScreen != null
            || mc.thePlayer == null) {
            return;
        }
        mc.gameSettings.showDebugInfo = this.debugBeforeF3;
        if (mc.theWorld.getWorldInfo()
            .isHardcoreModeEnabled()) {
            return;
        }
        GameModeChoice current = currentMode(mc.thePlayer);
        if (key == Keyboard.KEY_F4) {
            mc.displayGuiScreen(new GameModeSwitcher(current, this.previousMode));
        } else if (current != GameModeChoice.SPECTATOR) {
            SignNet.switchMode(GameModeChoice.SPECTATOR);
        } else {
            boolean known = this.previousMode != null && this.previousMode != GameModeChoice.SPECTATOR;
            SignNet.switchMode(known ? this.previousMode : GameModeChoice.CREATIVE);
        }
    }

    private static GameModeChoice currentMode(EntityPlayer player) {
        if (Spectators.clientSpectator) {
            return GameModeChoice.SPECTATOR;
        }
        if (player.capabilities.isCreativeMode) {
            return GameModeChoice.CREATIVE;
        }
        return player.capabilities.allowEdit ? GameModeChoice.SURVIVAL : GameModeChoice.ADVENTURE;
    }

    /** MultiPlayerGameMode.getPreviousPlayerMode: the switcher starts on it, so F3 + F4 goes between two modes. */
    private void trackGameMode(EntityPlayer player) {
        if (Spectators.clientApplyGameType) {
            return;
        }
        GameModeChoice mode = currentMode(player);
        if (mode != this.lastMode) {
            if (this.lastMode != null) {
                this.previousMode = this.lastMode;
            }
            this.lastMode = mode;
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Spectators.clientSpectator = false;
        Spectators.clientApplyGameType = false;
        Spectators.clientPlayer = null;
        this.wasSpectator = false;
        this.lastMode = null;
        this.previousMode = null;
    }
}
