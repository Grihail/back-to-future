package com.futureold.client.anim;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

/** A model part: pose, cubes and named children, posed as 26.3's translateAndRotate. */
public class ModelPart {

    public float x;
    public float y;
    public float z;
    public float xRot;
    public float yRot;
    public float zRot;
    public float xScale = 1.0F;
    public float yScale = 1.0F;
    public float zScale = 1.0F;
    public boolean visible = true;
    /** skipDraw: its own cubes not drawn, its children still are (not part of the pose). */
    public boolean skipDraw;
    private final float[] initial = new float[6];
    private final ModelRenderer cubes;
    private final Map<String, ModelPart> children = new LinkedHashMap<>();

    public ModelPart(ModelBase model) {
        this.cubes = new ModelRenderer(model);
        model.boxList.remove(this.cubes);
        this.cubes.setTextureSize(model.textureWidth, model.textureHeight);
    }

    /** CubeListBuilder.texOffs(u, v).addBox: a cube. */
    public ModelPart box(int u, int v, float x, float y, float z, int w, int h, int d) {
        this.cubes.setTextureOffset(u, v)
            .addBox(x, y, z, w, h, d);
        return this;
    }

    /** CubeListBuilder.mirror().addBox(...).mirror(false): a cube with its texture mirrored. */
    public ModelPart boxMirrored(int u, int v, float x, float y, float z, int w, int h, int d) {
        this.cubes.mirror = true;
        this.cubes.setTextureOffset(u, v)
            .addBox(x, y, z, w, h, d);
        this.cubes.mirror = false;
        return this;
    }

    /** A mirrored cube grown by the deformation on each side. */
    public ModelPart boxMirrored(int u, int v, float x, float y, float z, int w, int h, int d, float inflate) {
        this.cubes.mirror = true;
        this.cubes.setTextureOffset(u, v)
            .addBox(x, y, z, w, h, d, inflate);
        this.cubes.mirror = false;
        return this;
    }

    /** A cube grown by the deformation on each side (CubeDeformation). */
    public ModelPart box(int u, int v, float x, float y, float z, int w, int h, int d, float inflate) {
        this.cubes.setTextureOffset(u, v)
            .addBox(x, y, z, w, h, d, inflate);
        return this;
    }

    /** PartPose.offsetAndRotation: the layer's pose, which resetPose comes back to. */
    public ModelPart pose(float x, float y, float z, float xRot, float yRot, float zRot) {
        this.initial[0] = x;
        this.initial[1] = y;
        this.initial[2] = z;
        this.initial[3] = xRot;
        this.initial[4] = yRot;
        this.initial[5] = zRot;
        resetPose();
        return this;
    }

    public ModelPart pose(float x, float y, float z) {
        return pose(x, y, z, 0.0F, 0.0F, 0.0F);
    }

    /** PartDefinition.addOrReplaceChild. */
    public ModelPart child(String name, ModelPart part) {
        this.children.put(name, part);
        return part;
    }

    public ModelPart getChild(String name) {
        ModelPart p = this.children.get(name);
        if (p == null) {
            throw new java.util.NoSuchElementException("Can't find part " + name);
        }
        return p;
    }

    /** createPartLookup: this one as "root" and all below it by name (the first of a name). */
    public Map<String, ModelPart> partLookup() {
        Map<String, ModelPart> parts = new java.util.HashMap<>();
        parts.put("root", this);
        addAllChildren(parts);
        return parts;
    }

    private void addAllChildren(Map<String, ModelPart> out) {
        for (Map.Entry<String, ModelPart> e : this.children.entrySet()) {
            out.putIfAbsent(e.getKey(), e.getValue());
        }
        for (ModelPart child : this.children.values()) {
            child.addAllChildren(out);
        }
    }

    /** resetPose on it and all below it (EntityModel.setupAnim's start). */
    public void resetPoseAll() {
        resetPose();
        for (ModelPart child : this.children.values()) {
            child.resetPoseAll();
        }
    }

    public void resetPose() {
        this.x = this.initial[0];
        this.y = this.initial[1];
        this.z = this.initial[2];
        this.xRot = this.initial[3];
        this.yRot = this.initial[4];
        this.zRot = this.initial[5];
        this.xScale = 1.0F;
        this.yScale = 1.0F;
        this.zScale = 1.0F;
    }

    public void offsetPos(org.lwjgl.util.vector.Vector3f v) {
        this.x += v.x;
        this.y += v.y;
        this.z += v.z;
    }

    public void offsetRotation(org.lwjgl.util.vector.Vector3f v) {
        this.xRot += v.x;
        this.yRot += v.y;
        this.zRot += v.z;
    }

    public void offsetScale(org.lwjgl.util.vector.Vector3f v) {
        this.xScale += v.x;
        this.yScale += v.y;
        this.zScale += v.z;
    }

    /** ModelPart.translateAndRotate: its pose onto the GL matrix (for what is drawn at it: a held item, a block). */
    public void translateAndRotate(float scale) {
        GL11.glTranslatef(this.x * scale, this.y * scale, this.z * scale);
        if (this.zRot != 0.0F) {
            GL11.glRotatef(this.zRot * (180.0F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
        }
        if (this.yRot != 0.0F) {
            GL11.glRotatef(this.yRot * (180.0F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
        }
        if (this.xRot != 0.0F) {
            GL11.glRotatef(this.xRot * (180.0F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
        }
        if (this.xScale != 1.0F || this.yScale != 1.0F || this.zScale != 1.0F) {
            GL11.glScalef(this.xScale, this.yScale, this.zScale);
        }
    }

    /** ModelPart.render: its pose, its cubes, its children. */
    public void render(float scale) {
        if (!this.visible) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(this.x * scale, this.y * scale, this.z * scale);
        if (this.zRot != 0.0F) {
            GL11.glRotatef(this.zRot * (180.0F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
        }
        if (this.yRot != 0.0F) {
            GL11.glRotatef(this.yRot * (180.0F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
        }
        if (this.xRot != 0.0F) {
            GL11.glRotatef(this.xRot * (180.0F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
        }
        if (this.xScale != 1.0F || this.yScale != 1.0F || this.zScale != 1.0F) {
            GL11.glScalef(this.xScale, this.yScale, this.zScale);
        }
        Tessellator t = Tessellator.instance;
        for (Object o : this.skipDraw ? java.util.Collections.emptyList() : this.cubes.cubeList) {
            ModelBox box = (ModelBox) o;
            if (isFlat(box)) {
                renderFlat(box, t, scale);
            } else {
                box.render(t, scale);
            }
        }
        for (ModelPart child : this.children.values()) {
            child.render(scale);
        }
        GL11.glPopMatrix();
    }

    /** A cube of no thickness on some axis (a leg, a gill, a fin): its two big faces lie on one plane. */
    private static boolean isFlat(ModelBox box) {
        return box.posX1 == box.posX2 || box.posY1 == box.posY2 || box.posZ1 == box.posZ2;
    }

    /** Draws a flat cube with back faces culled so its two sides don't z-fight. */
    private static void renderFlat(ModelBox box, Tessellator t, float scale) {
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        if (!cull) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
        box.render(t, scale);
        if (!cull) {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }
    }
}
