package gregtech.client.renderer.fx;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.vec.Vector3;

@SideOnly(Side.CLIENT)
public class LaserBeamRenderer {

    /**
     * Render the Laser Beam.
     *
     * @param texture         body texture id.
     * @param headTexture     head texture id. wont render the head texture if -1.
     * @param direction       direction and length vector of laser beam.
     * @param cameraDirection Vector from the eye to the origin position of the laser.
     *                        <p>
     *                        if NULL, a 3D laser rendering will be simulated by two quads (perpendicular to each other)
     *                        </p>
     *                        <p>
     *                        else render normal vertical quad.
     *                        </p>
     * @param beamHeight      beam width.
     * @param headWidth       head width.
     * @param alpha           alpha.
     * @param offset          offset of the UV texture.
     */
    public static void renderRawBeam(int texture, int headTexture, Vector3 direction, Vector3 cameraDirection,
                                     double beamHeight, double headWidth, float alpha, double offset) {
        double length = direction.mag();
        if (!(length > 0) || !Double.isFinite(length)) return;
        if (texture != -1) {
            GlStateManager.bindTexture(texture);
        }

        double start = Math.min(headWidth, length * headWidth);
        double distance = length - start;

        GlStateManager.pushMatrix();
        try {
            GlStateManager.rotate(beamYaw(direction.x, direction.z), 0, 1, 0);
            GlStateManager.rotate(beamPitch(direction.x, direction.y, direction.z), 0, 0, 1);
            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder bufferbuilder = tessellator.getBuffer();
            if (cameraDirection != null) {
                GlStateManager.rotate(cameraRoll(direction, cameraDirection, length), 1, 0, 0);
                GlStateManager.glNormal3f(0.0F, 0.0F, 1);
                bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                bufferbuilder.pos(distance, -beamHeight, 0).tex(offset + distance, 0).color(1.0f, 1.0f, 1.0f, alpha)
                        .endVertex();
                bufferbuilder.pos(start, -beamHeight, 0).tex(offset, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                bufferbuilder.pos(start, beamHeight, 0).tex(offset, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                bufferbuilder.pos(distance, beamHeight, 0).tex(offset + distance, 1).color(1.0f, 1.0f, 1.0f, alpha)
                        .endVertex();
                tessellator.draw();
                if (headTexture != -1) { // head
                    GlStateManager.bindTexture(headTexture);
                    GlStateManager.glNormal3f(0.0F, 0.0F, 1);
                    bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                    bufferbuilder.pos(start, -beamHeight, 0).tex(1, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(0, -beamHeight, 0).tex(0, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(0, beamHeight, 0).tex(0, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(start, beamHeight, 0).tex(1, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    tessellator.draw();
                    GlStateManager.glNormal3f(0.0F, 0.0F, 1);
                    bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                    bufferbuilder.pos(distance + start, -beamHeight, 0).tex(0, 0).color(1.0f, 1.0f, 1.0f, alpha)
                            .endVertex();
                    bufferbuilder.pos(distance, -beamHeight, 0).tex(1, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(distance, beamHeight, 0).tex(1, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(distance + start, beamHeight, 0).tex(0, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    tessellator.draw();
                }
            } else {
                for (int i = 0; i < 2; ++i) {
                    GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                    GlStateManager.glNormal3f(0.0F, 0.0F, 1);
                    bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                    bufferbuilder.pos(distance, -beamHeight, 0).tex(offset + distance, 0).color(1.0f, 1.0f, 1.0f, alpha)
                            .endVertex();
                    bufferbuilder.pos(start, -beamHeight, 0).tex(offset, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(start, beamHeight, 0).tex(offset, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                    bufferbuilder.pos(distance, beamHeight, 0).tex(offset + distance, 1).color(1.0f, 1.0f, 1.0f, alpha)
                            .endVertex();
                    tessellator.draw();
                }

                if (headTexture != -1) { // head
                    GlStateManager.bindTexture(headTexture);
                    for (int i = 0; i < 2; ++i) {
                        GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                        GlStateManager.glNormal3f(0.0F, 0.0F, 1);
                        bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                        bufferbuilder.pos(start, -beamHeight, 0).tex(1, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                        bufferbuilder.pos(0, -beamHeight, 0).tex(0, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                        bufferbuilder.pos(0, beamHeight, 0).tex(0, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                        bufferbuilder.pos(start, beamHeight, 0).tex(1, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                        tessellator.draw();
                    }
                    for (int i = 0; i < 2; ++i) { // tail
                        GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                        GlStateManager.glNormal3f(0.0F, 0.0F, 1);
                        bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                        bufferbuilder.pos(distance + start, -beamHeight, 0).tex(0, 0).color(1.0f, 1.0f, 1.0f, alpha)
                                .endVertex();
                        bufferbuilder.pos(distance, -beamHeight, 0).tex(1, 0).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                        bufferbuilder.pos(distance, beamHeight, 0).tex(1, 1).color(1.0f, 1.0f, 1.0f, alpha).endVertex();
                        bufferbuilder.pos(distance + start, beamHeight, 0).tex(0, 1).color(1.0f, 1.0f, 1.0f, alpha)
                                .endVertex();
                        tessellator.draw();
                    }
                }
            }
        } finally {
            GlStateManager.popMatrix();
        }
    }

    static float beamYaw(double x, double z) {
        return x == 0 && z == 0 ? 0 : (float) Math.toDegrees(Math.atan2(-z, x));
    }

    static float beamPitch(double x, double y, double z) {
        return (float) Math.toDegrees(Math.atan2(y, Math.hypot(x, z)));
    }

    static float cameraRoll(Vector3 direction, Vector3 camera, double length) {
        double horizontal = Math.hypot(direction.x, direction.z);
        double normalX = horizontal == 0 ? 0 : -direction.z / horizontal;
        double normalZ = horizontal == 0 ? 1 : direction.x / horizontal;
        double sine = (direction.x * normalZ * camera.y +
                direction.y * (normalX * camera.z - normalZ * camera.x) -
                direction.z * normalX * camera.y) / length;
        double cosine = -normalX * camera.x - normalZ * camera.z;
        if (sine == 0 && cosine == 0) return 0;
        return (float) Math.toDegrees(Math.atan2(sine, cosine));
    }
}
