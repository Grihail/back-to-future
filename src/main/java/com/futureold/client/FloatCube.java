package com.futureold.client;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.Tessellator;

/** Model cube with fractional sizes and per-axis deformation, as 26.3's ModelPart.Cube. */
public class FloatCube extends ModelBox {

    private final TexturedQuad[] quads = new TexturedQuad[6];

    public FloatCube(ModelRenderer part, float u, float v, float x, float y, float z, float w, float h, float d,
        float gx, float gy, float gz, boolean mirror) {
        super(part, 0, 0, x, y, z, 0, 0, 0, 0.0F);
        float x2 = x + w + gx;
        float y2 = y + h + gy;
        float z2 = z + d + gz;
        x -= gx;
        y -= gy;
        z -= gz;
        if (mirror) {
            float t = x2;
            x2 = x;
            x = t;
        }
        PositionTextureVertex v7 = new PositionTextureVertex(x, y, z, 0.0F, 0.0F);
        PositionTextureVertex v0 = new PositionTextureVertex(x2, y, z, 0.0F, 8.0F);
        PositionTextureVertex v1 = new PositionTextureVertex(x2, y2, z, 8.0F, 8.0F);
        PositionTextureVertex v2 = new PositionTextureVertex(x, y2, z, 8.0F, 0.0F);
        PositionTextureVertex v3 = new PositionTextureVertex(x, y, z2, 0.0F, 0.0F);
        PositionTextureVertex v4 = new PositionTextureVertex(x2, y, z2, 0.0F, 8.0F);
        PositionTextureVertex v5 = new PositionTextureVertex(x2, y2, z2, 8.0F, 8.0F);
        PositionTextureVertex v6 = new PositionTextureVertex(x, y2, z2, 8.0F, 0.0F);
        float tw = part.textureWidth;
        float th = part.textureHeight;
        this.quads[0] = quad(new PositionTextureVertex[] { v4, v0, v1, v5 }, u + d + w, v + d, u + d + w + d, v + d + h, tw, th);
        this.quads[1] = quad(new PositionTextureVertex[] { v7, v3, v6, v2 }, u, v + d, u + d, v + d + h, tw, th);
        this.quads[2] = quad(new PositionTextureVertex[] { v4, v3, v7, v0 }, u + d, v, u + d + w, v + d, tw, th);
        this.quads[3] = quad(new PositionTextureVertex[] { v1, v2, v6, v5 }, u + d + w, v + d, u + d + w + w, v, tw, th);
        this.quads[4] = quad(new PositionTextureVertex[] { v0, v7, v2, v1 }, u + d, v + d, u + d + w, v + d + h, tw, th);
        this.quads[5] = quad(new PositionTextureVertex[] { v3, v4, v5, v6 }, u + d + w + d, v + d, u + d + w + d + w, v + d + h, tw, th);
        if (mirror) {
            for (TexturedQuad q : this.quads) {
                q.flipFace();
            }
        }
    }

    /** TexturedQuad's texture placing, with fractions. */
    private static TexturedQuad quad(PositionTextureVertex[] vs, float u1, float v1, float u2, float v2, float tw,
        float th) {
        TexturedQuad q = new TexturedQuad(vs);
        q.vertexPositions[0] = vs[0].setTexturePosition(u2 / tw, v1 / th);
        q.vertexPositions[1] = vs[1].setTexturePosition(u1 / tw, v1 / th);
        q.vertexPositions[2] = vs[2].setTexturePosition(u1 / tw, v2 / th);
        q.vertexPositions[3] = vs[3].setTexturePosition(u2 / tw, v2 / th);
        return q;
    }

    @Override
    public void render(Tessellator t, float scale) {
        for (TexturedQuad q : this.quads) {
            q.draw(t, scale);
        }
    }

    /** A cube of these on a part (CubeListBuilder.texOffs(u, v).addBox(..., CubeDeformation(gx, gy, gz))). */
    public static void add(ModelRenderer part, float u, float v, float x, float y, float z, float w, float h, float d,
        float gx, float gy, float gz, boolean mirror) {
        part.cubeList.add(new FloatCube(part, u, v, x, y, z, w, h, d, gx, gy, gz, mirror));
    }
}
