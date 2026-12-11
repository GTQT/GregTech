package gregtech.client.renderer.godforge;

import static gregtech.api.GTValues.MODID;

import java.nio.FloatBuffer;

import gregtech.api.util.GTLog;
import gregtech.client.renderer.godforge.util.SphereVBOCache;
import gregtech.client.renderer.godforge.util.StructureVBO;
import gregtech.client.renderer.godforge.util.TextureUpdateRequester;
import gregtech.common.blocks.BlockGodforgeCasing;
import gregtech.common.blocks.BlockGodforgeGlass;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.metatileentities.multi.electric.godforge.ForgeOfGodsStructureString;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;

@SideOnly(Side.CLIENT)
public class GodforgeStarRenderer extends TileEntitySpecialRenderer<GodforgeRenderTileEntity> {

    private static final ResourceLocation STAR_LAYER_0 = new ResourceLocation(MODID, "textures/godforge/starlayer0.png");
    private static final ResourceLocation STAR_LAYER_1 = new ResourceLocation(MODID, "textures/godforge/starlayer1.png");
    private static final ResourceLocation STAR_LAYER_2 = new ResourceLocation(MODID, "textures/godforge/starlayer2.png");
    private static final ResourceLocation BEAM_TEXTURE = new ResourceLocation(MODID, "textures/godforge/spacelayer.png");

    private static final int MAX_SEGMENTS = 10;
    private static final int BEAM_SEGMENT_QUADS = 16;

    private static boolean initialized = false;
    private static boolean failedInit = false;
    private static long lastFailedInitLogTime = 0;
    private static long lastInvalidOwnerLogTime = 0;
    private static long lastRenderEntryLogTime = 0;
    private static long lastBeamDataLogTime = 0;

    private static int starProgram = -1;
    private static int u_StarColor = -1, u_StarModelMatrix = -1, u_StarGamma = -1, u_StarTexture = -1;

    private static int beamProgram = -1;
    private static int a_VertexID = -1;
    private static int u_BeamModelMatrix = -1;
    private static int u_CameraPosition = -1, u_SegmentArray = -1, u_SegmentQuads = -1;
    private static int u_BeamIntensity = -1, u_BeamColor = -1, u_BeamTime = -1, u_BeamTexture = -1;
    private static int beamVboID = -1;

    private static int fadeBypassProgram = -1;

    private final FloatBuffer softBeamSegmentBuffer = BufferUtils.createFloatBuffer(MAX_SEGMENTS * 3);
    private final FloatBuffer intenseBeamSegmentBuffer = BufferUtils.createFloatBuffer(MAX_SEGMENTS * 3);
    private final FloatBuffer matrixBuffer = BufferUtils.createFloatBuffer(16);
    private final float[] modelMatrixValues = new float[16];
    private final float[] transformMatrixValues = new float[16];
    private final float[] multiplyMatrixValues = new float[16];

    private StructureVBO ringOne, ringTwo, ringThree;

    private float cachedRadius = -1f;
    private int cachedRingCount = -1;

    private void init() {
        try {
            starProgram = createShaderProgram("star.vert", "star.frag");
            u_StarColor = GL20.glGetUniformLocation(starProgram, "u_Color");
            u_StarGamma = GL20.glGetUniformLocation(starProgram, "u_Gamma");
            u_StarModelMatrix = GL20.glGetUniformLocation(starProgram, "u_ModelMatrix");
            u_StarTexture = GL20.glGetUniformLocation(starProgram, "u_Texture");
        } catch (Exception e) {
            GTLog.logger.warn("[FOG] GodforgeStarRenderer: star shader initialization failed", e);
            failedInit = true;
            return;
        }

        GL20.glUseProgram(starProgram);
        GL20.glUniform1i(u_StarTexture, 0);
        GL20.glUseProgram(0);

        try {
            beamProgram = createShaderProgram("gorgebeam.vert", "gorgebeam.frag");

            u_BeamModelMatrix = GL20.glGetUniformLocation(beamProgram, "u_ModelMatrix");
            u_CameraPosition = GL20.glGetUniformLocation(beamProgram, "u_CameraPosition");
            u_SegmentQuads = GL20.glGetUniformLocation(beamProgram, "u_SegmentQuads");
            u_SegmentArray = GL20.glGetUniformLocation(beamProgram, "u_SegmentArray");
            u_BeamColor = GL20.glGetUniformLocation(beamProgram, "u_Color");
            u_BeamIntensity = GL20.glGetUniformLocation(beamProgram, "u_Intensity");
            u_BeamTime = GL20.glGetUniformLocation(beamProgram, "u_Time");
            u_BeamTexture = GL20.glGetUniformLocation(beamProgram, "u_Texture");

            a_VertexID = GL20.glGetAttribLocation(beamProgram, "a_VertexID");
        } catch (Exception e) {
            GTLog.logger.warn("[FOG] GodforgeStarRenderer: beam shader initialization failed", e);
            failedInit = true;
            return;
        }

        GL20.glUseProgram(beamProgram);
        GL20.glUniform1f(u_SegmentQuads, (float) BEAM_SEGMENT_QUADS);
        GL20.glUniform1i(u_BeamTexture, 0);

        FloatBuffer buffer = BufferUtils.createFloatBuffer(MAX_SEGMENTS * BEAM_SEGMENT_QUADS * 6 * 3);

        for (int i = 0; i < MAX_SEGMENTS; i++) {
            for (int j = 0; j < BEAM_SEGMENT_QUADS; j++) {
                for (int v = 0; v < 6; v++) {
                    int segID = i * BEAM_SEGMENT_QUADS * 6;
                    int quadID = j * 6;
                    int vertID = segID + quadID + v;
                    buffer.put(vertID);
                    buffer.put(0);
                    buffer.put(0);
                }
            }
        }

        buffer.flip();
        beamVboID = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, beamVboID);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(a_VertexID, 1, GL11.GL_FLOAT, false, 3 * Float.BYTES, 0);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, 0, 0);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL20.glUseProgram(0);

        initialized = true;
    }

    private void initRings() {
        ringOne = createRingVBO(ForgeOfGodsStructureString.FIRST_RING);
        ringOne.build();

        ringTwo = createRingVBO(ForgeOfGodsStructureString.SECOND_RING);
        ringTwo.build();

        ringThree = createRingVBO(ForgeOfGodsStructureString.THIRD_RING);
        ringThree.build();

        try {
            fadeBypassProgram = createShaderProgram("fadebypass.vert", "fadebypass.frag");
        } catch (Exception e) {
            GTLog.logger.warn("[FOG] GodforgeStarRenderer: ring fade shader initialization failed", e);
            failedInit = true;
            return;
        }

        TextureUpdateRequester textureUpdater = ringOne.getTextureUpdateRequestor();
        textureUpdater.requestUpdate();
    }

    private static StructureVBO createRingVBO(String[][] structure) {
        return new StructureVBO()
                .addMapping('H', MetaBlocks.GODFORGE_GLASS, 0)
                .addMapping('B', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.SINGULARITY_REINFORCED_STELLAR_SHIELDING_CASING.ordinal())
                .addMapping('C', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.CELESTIAL_MATTER_GUIDANCE_CASING.ordinal())
                .addMapping('D', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.BOUNDLESS_GRAVITATIONALLY_SEVERED_STRUCTURE_CASING.ordinal())
                .addMapping('E', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.TRANSCENDENTALLY_AMPLIFIED_MAGNETIC_CONFINEMENT_CASING.ordinal())
                .addMapping('G', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.REMOTE_GRAVITON_FLOW_MODULATOR.ordinal())
                .addMapping('K', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.CENTRAL_GRAVITON_FLOW_MODULATOR.ordinal())
                .addMapping('I', MetaBlocks.GODFORGE_CASING,
                        BlockGodforgeCasing.CasingType.MEDIAL_GRAVITON_FLOW_MODULATOR.ordinal())
                .assignStructure(structure);
    }

    private static int createShaderProgram(String vertName, String fragName) {
        int vertShader = compileShader(GL20.GL_VERTEX_SHADER, vertName);
        int fragShader = compileShader(GL20.GL_FRAGMENT_SHADER, fragName);

        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertShader);
        GL20.glAttachShader(program, fragShader);
        GL20.glLinkProgram(program);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(program, 1024);
            throw new RuntimeException("Shader link error: " + log);
        }

        GL20.glDeleteShader(vertShader);
        GL20.glDeleteShader(fragShader);

        return program;
    }

    private static int compileShader(int type, String name) {
        int shader = GL20.glCreateShader(type);
        String source = readShaderSource(name);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader, 1024);
            throw new RuntimeException("Shader compile error (" + name + "): " + log);
        }

        return shader;
    }

    private static String readShaderSource(String name) {
        try {
            ResourceLocation location = new ResourceLocation(MODID, "shaders/" + name);
            java.io.InputStream stream = Minecraft.getMinecraft()
                    .getResourceManager()
                    .getResource(location)
                    .getInputStream();
            java.util.Scanner scanner = new java.util.Scanner(stream, "UTF-8");
            String source = scanner.useDelimiter("\\A").next();
            scanner.close();
            return source;
        } catch (Exception e) {
            throw new RuntimeException("Failed to read shader: " + name, e);
        }
    }

    public void renderStarLayer(float r, float g, float b, float a, ResourceLocation texture, float scale,
                                float translateX, float translateY, float translateZ,
                                float rotX, float rotY, float rotZ, float degrees) {
        GL11.glPushMatrix();
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        GL11.glPushAttrib(GL11.GL_POLYGON_BIT);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            bindTexture(texture);

            GL20.glUseProgram(starProgram);

            setTranslationMatrix(modelMatrixValues, translateX, translateY, translateZ);
            multiplyRightRotation(modelMatrixValues, degrees, rotX, rotY, rotZ);
            multiplyRightScale(modelMatrixValues, scale);
            uploadModelMatrix(modelMatrixValues);
            GL20.glUniformMatrix4(u_StarModelMatrix, false, matrixBuffer);
            GL20.glUniform4f(u_StarColor, r, g, b, a);

            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glCullFace(GL11.GL_FRONT);
            SphereVBOCache.getOrCreate(128, 128).render();

        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopClientAttrib();
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    public void renderStarOpaquePass(GodforgeRenderTileEntity tile, double x, double y, double z, float timer) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);

            GL20.glUseProgram(starProgram);
            GL20.glUniform1f(u_StarGamma, tile.getGamma());

            timer *= tile.getRotationSpeed();

            renderStarLayer(
                    tile.getColorR(), tile.getColorG(), tile.getColorB(), 1f,
                    STAR_LAYER_0,
                    tile.getStarRadius(),
                    (float) x + 0.5f, (float) y + 0.5f, (float) z + 0.5f,
                    0, 1, 1,
                    130 + (timer) % 360000);
        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
        }
    }

    public void renderStarTransparentPass(GodforgeRenderTileEntity tile, double x, double y, double z, float timer) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            GL20.glUseProgram(starProgram);
            GL20.glUniform1f(u_StarGamma, tile.getGamma());

            timer *= tile.getRotationSpeed();

            renderStarLayer(
                    tile.getColorR(), tile.getColorG(), tile.getColorB(), 0.4f,
                    STAR_LAYER_1,
                    tile.getStarRadius() * 1.02f,
                    (float) x + 0.5f, (float) y + 0.5f, (float) z + 0.5f,
                    1, 1, 0,
                    -49 + (timer) % 360000);

            renderStarLayer(
                    tile.getColorR(), tile.getColorG(), tile.getColorB(), 0.2f,
                    STAR_LAYER_2,
                    tile.getStarRadius() * 1.04f,
                    (float) x + 0.5f, (float) y + 0.5f, (float) z + 0.5f,
                    1, 0, 1,
                    67 + (timer) % 360000);
        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
        }
    }

    public void bufferSoftBeam(GodforgeRenderTileEntity tile) {
        float angle = tile.getStartAngle();
        float radius = tile.getStarRadius() * 1.1f;
        float startx = -radius * (float) Math.cos(angle);
        float starty = radius * (float) Math.sin(angle);

        softBeamSegmentBuffer.clear();

        softBeamSegmentBuffer.put(starty);
        softBeamSegmentBuffer.put(startx);
        softBeamSegmentBuffer.put(0);

        for (int i = tile.getRingCount() - 1; i >= 0; i--) {
            softBeamSegmentBuffer.put(tile.getLenRadius(i));
            softBeamSegmentBuffer.put(tile.getLensDistance(i));
            softBeamSegmentBuffer.put(1f);
        }

        softBeamSegmentBuffer.put(GodforgeRenderTileEntity.BACK_PLATE_RADIUS);
        softBeamSegmentBuffer.put(GodforgeRenderTileEntity.BACK_PLATE_DISTANCE);
        softBeamSegmentBuffer.put(-.05f);

        softBeamSegmentBuffer.rewind();
    }

    public void bufferIntenseBeam(GodforgeRenderTileEntity tile) {
        float angle = tile.getStartAngle();
        float radius = tile.getStarRadius() * 1.05f;
        float startx = -radius * (float) Math.cos(angle);
        float starty = radius * (float) Math.sin(angle);

        int firstLens = tile.getRingCount() - 1;

        float nextx = tile.getLensDistance(firstLens);
        float nexty = tile.getLenRadius(firstLens) * .75f;

        float backx = Math.max(-radius, (nextx + radius) / 2);
        float backy = GodforgeRenderTileEntity.interpolate(startx, nextx, starty, nexty, backx);

        intenseBeamSegmentBuffer.clear();

        intenseBeamSegmentBuffer.put(backy);
        intenseBeamSegmentBuffer.put(backx);
        intenseBeamSegmentBuffer.put(0);

        float transparency = .2f;
        for (int i = tile.getRingCount() - 1; i >= 0; i--) {
            intenseBeamSegmentBuffer.put(tile.getLenRadius(i) / 2);
            intenseBeamSegmentBuffer.put(tile.getLensDistance(i));
            intenseBeamSegmentBuffer.put(transparency);
            transparency += .3f;
        }

        float currx = tile.getLensDistance(0);
        float curry = tile.getLenRadius(0) / 2;
        float lastx = GodforgeRenderTileEntity.BACK_PLATE_DISTANCE;
        float lasty = Math.min(tile.getLenRadius(firstLens), GodforgeRenderTileEntity.BACK_PLATE_RADIUS);

        float midx = lastx + 8f;
        float midy = GodforgeRenderTileEntity.interpolate(currx, lastx, curry, lasty, midx);

        intenseBeamSegmentBuffer.put(midy);
        intenseBeamSegmentBuffer.put(midx);
        intenseBeamSegmentBuffer.put(transparency);

        intenseBeamSegmentBuffer.put(lasty);
        intenseBeamSegmentBuffer.put(lastx);
        intenseBeamSegmentBuffer.put(0f);

        intenseBeamSegmentBuffer.rewind();
    }

    public void renderBeamSegment(GodforgeRenderTileEntity tile, double x, double y, double z, float timer,
                                  boolean needsBeamUpdate) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int previousBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        boolean vertexAttributeEnabled = false;
        try {
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            bindTexture(BEAM_TEXTURE);

            GL20.glUseProgram(beamProgram);

            if (needsBeamUpdate) {
                bufferSoftBeam(tile);
                bufferIntenseBeam(tile);
            }
            float[] cameraLocal = getBeamLocalCamera(tile, x, y, z);
            logBeamData(tile, x, y, z, timer, needsBeamUpdate, cameraLocal);

            setTranslationMatrix(modelMatrixValues, (float) x + 0.5f, (float) y + 0.5f, (float) z + 0.5f);
            multiplyRightRotation(modelMatrixValues, tile.getRotAngle(), tile.getRotAxisX(), tile.getRotAxisY(),
                    tile.getRotAxisZ());
            multiplyRightRotation(modelMatrixValues, 90f, 0f, 1f, 0f);
            uploadModelMatrix(modelMatrixValues);
            GL20.glUniformMatrix4(u_BeamModelMatrix, false, matrixBuffer);

            GL20.glUniform3f(u_CameraPosition, cameraLocal[0], cameraLocal[1], cameraLocal[2]);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, beamVboID);
            GL20.glVertexAttribPointer(a_VertexID, 1, GL11.GL_FLOAT, false, 3 * Float.BYTES, 0);
            GL11.glVertexPointer(3, GL11.GL_FLOAT, 0, 0);
            GL20.glEnableVertexAttribArray(a_VertexID);
            vertexAttributeEnabled = true;
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);

            GL20.glUniform3f(u_BeamColor, tile.getColorR(), tile.getColorG(), tile.getColorB());
            GL20.glUniform1f(u_BeamIntensity, 2);
            GL20.glUniform1f(u_BeamTime, timer);
            softBeamSegmentBuffer.rewind();
            GL20.glUniform3(u_SegmentArray, softBeamSegmentBuffer);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, getSoftBeamVertexCount(tile));

            GL20.glUniform3f(u_BeamColor, 1, 1, 1);
            GL20.glUniform1f(u_BeamIntensity, 4);
            intenseBeamSegmentBuffer.rewind();
            GL20.glUniform3(u_SegmentArray, intenseBeamSegmentBuffer);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, getIntenseBeamVertexCount(tile));
        } finally {
            if (vertexAttributeEnabled) GL20.glDisableVertexAttribArray(a_VertexID);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
            GL20.glUseProgram(previousProgram);
            GL11.glPopClientAttrib();
            GL11.glPopAttrib();
        }
    }

    private void logBeamData(GodforgeRenderTileEntity tile, double x, double y, double z, float timer,
                             boolean needsBeamUpdate, float[] cameraLocal) {
        long now = System.currentTimeMillis();
        if (now - lastBeamDataLogTime < 5000) return;
        lastBeamDataLogTime = now;

        GTLog.logger.info("[FOG] GodforgeStarRenderer beam data: tile={}, owner={}, renderOffset=({}, {}, {}), " +
                        "timer={}, needsBeamUpdate={}, radius={}, rings={}, startAngle={}, lens0Distance={}, " +
                        "lens0Radius={}, rotAngle={}, rotAxis=({}, {}, {}), color=({}, {}, {}), gamma={}, " +
                        "beamProgram={}, beamVbo={}, attribVertexID={}, uniforms(model={}, camera={}, segments={}, " +
                        "quads={}, color={}, intensity={}, time={}, texture={}), drawVertices(soft={}, intense={}), " +
                        "cameraLocal=({}, {}, {}), softSegments={}, intenseSegments={}",
                tile.getPos(), tile.getOwnerPosForDebug(), x, y, z,
                timer, needsBeamUpdate, tile.getStarRadius(), tile.getRingCount(), tile.getStartAngle(),
                tile.getLensDistance(0), tile.getLenRadius(0),
                tile.getRotAngle(), tile.getRotAxisX(), tile.getRotAxisY(), tile.getRotAxisZ(),
                tile.getColorR(), tile.getColorG(), tile.getColorB(), tile.getGamma(),
                beamProgram, beamVboID, a_VertexID, u_BeamModelMatrix, u_CameraPosition, u_SegmentArray,
                u_SegmentQuads, u_BeamColor, u_BeamIntensity, u_BeamTime, u_BeamTexture,
                getSoftBeamVertexCount(tile), getIntenseBeamVertexCount(tile),
                cameraLocal[0], cameraLocal[1], cameraLocal[2],
                dumpSegments(softBeamSegmentBuffer, tile.getRingCount() + 2),
                dumpSegments(intenseBeamSegmentBuffer, tile.getRingCount() + 3));
    }

    private static int getSoftBeamVertexCount(GodforgeRenderTileEntity tile) {
        return (tile.getRingCount() + 1) * BEAM_SEGMENT_QUADS * 6;
    }

    private static int getIntenseBeamVertexCount(GodforgeRenderTileEntity tile) {
        return (tile.getRingCount() + 2) * BEAM_SEGMENT_QUADS * 6;
    }

    private void uploadModelMatrix(float[] matrix) {
        matrixBuffer.clear();
        matrixBuffer.put(matrix);
        matrixBuffer.flip();
    }

    private void setTranslationMatrix(float[] matrix, float x, float y, float z) {
        setIdentityMatrix(matrix);
        matrix[12] = x;
        matrix[13] = y;
        matrix[14] = z;
    }

    private void multiplyRightScale(float[] matrix, float scale) {
        matrix[0] *= scale;
        matrix[1] *= scale;
        matrix[2] *= scale;
        matrix[4] *= scale;
        matrix[5] *= scale;
        matrix[6] *= scale;
        matrix[8] *= scale;
        matrix[9] *= scale;
        matrix[10] *= scale;
    }

    private void multiplyRightRotation(float[] matrix, float degrees, float axisX, float axisY, float axisZ) {
        float axisLengthSq = axisX * axisX + axisY * axisY + axisZ * axisZ;
        if (axisLengthSq < 1.0e-6f || degrees == 0f) return;

        float invAxisLength = (float) (1.0 / Math.sqrt(axisLengthSq));
        float x = axisX * invAxisLength;
        float y = axisY * invAxisLength;
        float z = axisZ * invAxisLength;
        float radians = (float) Math.toRadians(degrees);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        float oneMinusCos = 1.0f - cos;

        transformMatrixValues[0] = cos + x * x * oneMinusCos;
        transformMatrixValues[1] = y * x * oneMinusCos + z * sin;
        transformMatrixValues[2] = z * x * oneMinusCos - y * sin;
        transformMatrixValues[3] = 0f;
        transformMatrixValues[4] = x * y * oneMinusCos - z * sin;
        transformMatrixValues[5] = cos + y * y * oneMinusCos;
        transformMatrixValues[6] = z * y * oneMinusCos + x * sin;
        transformMatrixValues[7] = 0f;
        transformMatrixValues[8] = x * z * oneMinusCos + y * sin;
        transformMatrixValues[9] = y * z * oneMinusCos - x * sin;
        transformMatrixValues[10] = cos + z * z * oneMinusCos;
        transformMatrixValues[11] = 0f;
        transformMatrixValues[12] = 0f;
        transformMatrixValues[13] = 0f;
        transformMatrixValues[14] = 0f;
        transformMatrixValues[15] = 1f;

        multiplyMatrices(matrix, transformMatrixValues, multiplyMatrixValues);
        System.arraycopy(multiplyMatrixValues, 0, matrix, 0, matrix.length);
    }

    private static void setIdentityMatrix(float[] matrix) {
        for (int i = 0; i < matrix.length; i++) {
            matrix[i] = 0f;
        }
        matrix[0] = 1f;
        matrix[5] = 1f;
        matrix[10] = 1f;
        matrix[15] = 1f;
    }

    private static void multiplyMatrices(float[] left, float[] right, float[] result) {
        for (int column = 0; column < 4; column++) {
            int columnOffset = column * 4;
            for (int row = 0; row < 4; row++) {
                result[columnOffset + row] =
                        left[row] * right[columnOffset] +
                        left[4 + row] * right[columnOffset + 1] +
                        left[8 + row] * right[columnOffset + 2] +
                        left[12 + row] * right[columnOffset + 3];
            }
        }
    }

    private static float[] getBeamLocalCamera(GodforgeRenderTileEntity tile, double x, double y, double z) {
        float[] camera = new float[] {
                (float) -(x + 0.5),
                (float) -(y + 0.5),
                (float) -(z + 0.5)
        };
        rotateVector(camera, -tile.getRotAngle(), tile.getRotAxisX(), tile.getRotAxisY(), tile.getRotAxisZ());
        rotateVector(camera, -90f, 0f, 1f, 0f);
        return camera;
    }

    private static void rotateVector(float[] vector, float degrees, float axisX, float axisY, float axisZ) {
        float axisLengthSq = axisX * axisX + axisY * axisY + axisZ * axisZ;
        if (axisLengthSq < 1.0e-6f || degrees == 0f) return;

        float invAxisLength = (float) (1.0 / Math.sqrt(axisLengthSq));
        float xAxis = axisX * invAxisLength;
        float yAxis = axisY * invAxisLength;
        float zAxis = axisZ * invAxisLength;
        float radians = (float) Math.toRadians(degrees);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        float oneMinusCos = 1.0f - cos;

        float x = vector[0];
        float y = vector[1];
        float z = vector[2];
        float dot = xAxis * x + yAxis * y + zAxis * z;

        vector[0] = x * cos + (yAxis * z - zAxis * y) * sin + xAxis * dot * oneMinusCos;
        vector[1] = y * cos + (zAxis * x - xAxis * z) * sin + yAxis * dot * oneMinusCos;
        vector[2] = z * cos + (xAxis * y - yAxis * x) * sin + zAxis * dot * oneMinusCos;
    }

    private static String dumpSegments(FloatBuffer buffer, int segmentCount) {
        FloatBuffer copy = buffer.asReadOnlyBuffer();
        copy.rewind();
        int count = Math.min(segmentCount, MAX_SEGMENTS);
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < count && copy.remaining() >= 3; i++) {
            if (i > 0) builder.append(", ");
            builder.append('(')
                    .append(copy.get()).append(", ")
                    .append(copy.get()).append(", ")
                    .append(copy.get()).append(')');
        }
        builder.append(']');
        return builder.toString();
    }

    private void renderRings(GodforgeRenderTileEntity tile, double x, double y, double z, float timer) {
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GL20.glUseProgram(fadeBypassProgram);
            renderRing(ringOne, tile, x, y, z, timer / 6 * 7, 0);
            if (tile.getRingCount() > 1) renderRing(ringTwo, tile, x, y, z, -timer / 4 * 5, 0);
            if (tile.getRingCount() > 2) renderRing(ringThree, tile, x, y, z, timer * 3, 0.5);
        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
        }
    }

    private static void renderRing(StructureVBO ring, GodforgeRenderTileEntity tile,
                                   double x, double y, double z, float angle, double offset) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x + 0.5, y + 0.5, z + 0.5);
            GL11.glRotatef(tile.getRotAngle(), tile.getRotAxisX(), tile.getRotAxisY(), tile.getRotAxisZ());
            GL11.glRotatef(angle, 1, 0, 0);
            GL11.glTranslated(offset, -1, 0);
            ring.render();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public void render(GodforgeRenderTileEntity tile, double x, double y, double z, float partialTicks,
                       int destroyStage, float alpha) {
        if (failedInit) {
            lastFailedInitLogTime = logThrottled(
                    "[FOG] GodforgeStarRenderer: render skipped because initialization previously failed",
                    lastFailedInitLogTime);
            return;
        }
        if (tile.getRingCount() < 1) {
            GTLog.logger.warn("[FOG] GodforgeStarRenderer: render skipped at {} because ringCount={}",
                    tile.getPos(), tile.getRingCount());
            return;
        }
        if (!tile.hasValidOwner()) {
            lastInvalidOwnerLogTime = logThrottled("[FOG] GodforgeStarRenderer: render skipped at " + tile.getPos() +
                    " because owner is invalid. owner=" + tile.getOwnerPosForDebug(), lastInvalidOwnerLogTime);
            return;
        }

        if (!initialized) {
            GTLog.logger.info("[FOG] GodforgeStarRenderer: initializing renderer at {}, owner={}, radius={}, rings={}",
                    tile.getPos(), tile.getOwnerPosForDebug(), tile.getStarRadius(), tile.getRingCount());
            init();
            if (!initialized) {
                GTLog.logger.warn("[FOG] GodforgeStarRenderer: initialization did not complete at {}", tile.getPos());
                failedInit = true;
                return;
            }
            try {
                initRings();
            } catch (Exception e) {
                GTLog.logger.warn("[FOG] GodforgeStarRenderer: ring VBO initialization failed at {}", tile.getPos(), e);
                failedInit = true;
                return;
            }
            GTLog.logger.info("[FOG] GodforgeStarRenderer: initialization complete");
        }

        lastRenderEntryLogTime = logThrottled("[FOG] GodforgeStarRenderer: rendering at " + tile.getPos() +
                ", owner=" + tile.getOwnerPosForDebug() +
                ", radius=" + tile.getStarRadius() +
                ", rings=" + tile.getRingCount(), lastRenderEntryLogTime);

        tile.incrementColors();

        boolean needsBeamUpdate = false;
        if (tile.getStarRadius() != this.cachedRadius || tile.getRingCount() != this.cachedRingCount) {
            needsBeamUpdate = true;
            this.cachedRadius = tile.getStarRadius();
            this.cachedRingCount = tile.getRingCount();
        }

        float timer = net.minecraft.client.Minecraft.getMinecraft().player != null
                ? net.minecraft.client.Minecraft.getMinecraft().player.ticksExisted + partialTicks
                : partialTicks;

        int previousMatrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        int previousTextureUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        try {
            renderStarOpaquePass(tile, x, y, z, timer);
            renderRings(tile, x, y, z, timer);
            renderStarTransparentPass(tile, x, y, z, timer);
            renderBeamSegment(tile, x, y, z, timer, needsBeamUpdate);
        } finally {
            GlStateManager.bindTexture(previousTexture);
            GlStateManager.setActiveTexture(previousTextureUnit);
            GL11.glMatrixMode(previousMatrixMode);
        }
    }

    @Override
    public boolean isGlobalRenderer(GodforgeRenderTileEntity tile) {
        return true;
    }

    private static long logThrottled(String message, long lastLogTime) {
        long now = System.currentTimeMillis();
        if (now - lastLogTime >= 5000) {
            GTLog.logger.info(message);
            return now;
        }
        return lastLogTime;
    }
}
