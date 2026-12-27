package gregtech.common.covers;

import gregtech.api.mui.GTGuiTextures;
import gregtech.testutil.HeadlessRecipeTestExtension;

import com.cleanroommc.modularui.drawable.UITexture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith(HeadlessRecipeTestExtension.class)
class DigitalInterfaceTextureTest {

    @Test
    void proxyIndicatorsUseFullImagesAtTheirNativeAspectRatios() throws IOException {
        UITexture on = GTGuiTextures.COVER_INTERFACE_MACHINE_ON_PROXY;
        UITexture off = GTGuiTextures.COVER_INTERFACE_MACHINE_OFF_PROXY;
        assertEquals("gregtech:textures/blocks/cover/cover_interface_machine_on_proxy.png",
                on.getLocation().toString());
        assertEquals("gregtech:textures/blocks/cover/cover_interface_machine_off_proxy.png",
                off.getLocation().toString());
        BufferedImage enabled = readFullImage(on);
        BufferedImage disabled = readFullImage(off);
        assertEquals(14, enabled.getWidth());
        assertEquals(3, enabled.getHeight());
        assertEquals(14, disabled.getWidth());
        assertEquals(5, disabled.getHeight());
    }

    @Test
    void coverPassesBothProxyQuadsAtTheOriginalDepth() throws IOException {
        ClassNode cover = new ClassNode();
        try (InputStream stream = getClass().getResourceAsStream("CoverDigitalInterface.class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(cover, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        Map<String, float[]> quads = proxyQuads(cover);
        assertEquals(2, quads.size());
        assertArrayEquals(new float[] { -7f / 16, 1f / 16, 14f / 16, 3f / 16, 0.002f },
                quads.get("COVER_INTERFACE_MACHINE_ON_PROXY"));
        assertArrayEquals(new float[] { -7f / 16, -1f / 16, 14f / 16, 5f / 16, 0.002f },
                quads.get("COVER_INTERFACE_MACHINE_OFF_PROXY"));
    }

    private static BufferedImage readFullImage(UITexture texture) throws IOException {
        assertEquals(0f, texture.u0);
        assertEquals(0f, texture.v0);
        assertEquals(1f, texture.u1);
        assertEquals(1f, texture.v1);
        String path = "/assets/gregtech/" + texture.getLocation().getPath();
        try (InputStream stream = DigitalInterfaceTextureTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, path);
            return image;
        }
    }

    private static Map<String, float[]> proxyQuads(ClassNode cover) {
        Map<String, float[]> quads = new HashMap<>();
        for (MethodNode method : cover.methods) {
            for (AbstractInsnNode node : method.instructions.toArray()) {
                if (node.getOpcode() != Opcodes.INVOKESTATIC) continue;
                MethodInsnNode call = (MethodInsnNode) node;
                if (!"gregtech/client/utils/RenderUtil".equals(call.owner) || !"renderUITexture".equals(call.name)) {
                    continue;
                }
                float[] quad = new float[5];
                AbstractInsnNode argument = call.getPrevious();
                for (int i = quad.length - 1; i >= 0; i--) {
                    quad[i] = (Float) ((LdcInsnNode) argument).cst;
                    argument = argument.getPrevious();
                }
                FieldInsnNode texture = (FieldInsnNode) argument;
                assertEquals("gregtech/api/mui/GTGuiTextures", texture.owner);
                assertNull(quads.put(texture.name, quad), texture.name);
            }
        }
        return quads;
    }
}
