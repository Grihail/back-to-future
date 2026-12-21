package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityBee;

/** Bee buzz: louder and higher the faster it flies, switches to the angry buzz when angry. */
public final class BeeSound extends MovingSound {

    /** SoundManager.queueTickingSound: the sounds to start on the next client tick. */
    private static final java.util.List<BeeSound> QUEUE = new java.util.ArrayList<>();

    /** Bees farther away stop their loop so a big farm doesn't use up every sound channel. */
    private static final double NEAR = 16.0D, FAR = 20.0D;

    /** The sound of each bee, while it plays. */
    private static final java.util.Map<EntityBee, BeeSound> LIVE = new java.util.WeakHashMap<>();

    private static void play(BeeSound s) {
        LIVE.put(s.bee, s);
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(s);
    }

    /** Starts the queued sounds and the sounds of bees that came near (ClientTickEvent). */
    public static final class Queue {

        private int ticks;

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onTick(cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent event) {
            if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.END) {
                return;
            }
            if (!QUEUE.isEmpty()) {
                java.util.List<BeeSound> now = new java.util.ArrayList<>(QUEUE);
                QUEUE.clear();
                for (BeeSound s : now) {
                    play(s);
                }
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.theWorld == null || mc.thePlayer == null || ++this.ticks % 10 != 0) {
                return;
            }
            for (Object o : mc.theWorld.loadedEntityList) {
                if (!(o instanceof EntityBee)) {
                    continue;
                }
                EntityBee bee = (EntityBee) o;
                BeeSound s = LIVE.get(bee);
                if (!bee.isDead && (s == null || s.isDonePlaying())
                    && mc.thePlayer.getDistanceSqToEntity(bee) < NEAR * NEAR) {
                    play(new BeeSound(bee, bee.isAngry()));
                }
            }
        }
    }

    private final EntityBee bee;
    private final boolean aggressive;
    private boolean hasSwitched;

    BeeSound(EntityBee bee, boolean aggressive) {
        super(new ResourceLocation(FutureOld.MOD_ID, aggressive ? "entity.bee.loop_aggressive" : "entity.bee.loop"));
        this.bee = bee;
        this.aggressive = aggressive;
        this.xPosF = (float) bee.posX;
        this.yPosF = (float) bee.posY;
        this.zPosF = (float) bee.posZ;
        this.repeat = true;
        this.field_147665_h = 0;
        // canStartSilent: 1.7.10 does not start a sound at no volume
        this.volume = 1.0E-4F;
    }

    @Override
    public void update() {
        boolean shouldSwitch = this.aggressive != this.bee.isAngry();
        if (shouldSwitch && !this.donePlaying) {
            // queueTickingSound: started after the sounds' update, not while it goes through them
            QUEUE.add(new BeeSound(this.bee, !this.aggressive));
            this.hasSwitched = true;
        }
        net.minecraft.entity.player.EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        boolean far = player == null || player.getDistanceSqToEntity(this.bee) > FAR * FAR;
        if (!this.bee.isDead && !this.hasSwitched && !far) {
            this.xPosF = (float) this.bee.posX;
            this.yPosF = (float) this.bee.posY;
            this.zPosF = (float) this.bee.posZ;
            float speed = MathHelper
                .sqrt_double(this.bee.motionX * this.bee.motionX + this.bee.motionZ * this.bee.motionZ);
            if (speed >= 0.01F) {
                float min = this.bee.isChild() ? 1.1F : 0.7F;
                float max = this.bee.isChild() ? 1.5F : 1.1F;
                float t = MathHelper.clamp_float(speed, min, max);
                this.field_147663_c = min + t * (max - min);
                this.volume = MathHelper.clamp_float(speed, 0.0F, 0.5F) * 1.2F;
            } else {
                this.field_147663_c = 0.0F;
                this.volume = 1.0E-4F;
            }
        } else {
            this.donePlaying = true;
        }
    }
}
