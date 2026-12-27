package gregtech.integration.jei.basic;

import gregtech.api.mui.GTGuiTextures;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@ExtendWith(HeadlessRecipeTestExtension.class)
class BasicJeiTextureTest {

    @Test
    void textureLocationsResolveToTheOriginalSlotAndArrowImages() throws IOException {
        ResourceLocation slot = GTGuiTextures.SLOT.getLocation();
        ResourceLocation fluid = GTGuiTextures.FLUID_SLOT.getLocation();
        ResourceLocation arrow = GTGuiTextures.PROGRESS_BAR_ARROW.getLocation();
        assertEquals("gregtech:textures/gui/base/slot.png", slot.toString());
        assertEquals("gregtech:textures/gui/base/fluid_slot.png", fluid.toString());
        assertEquals("gregtech:textures/gui/progress_bar/progress_bar_arrow.png", arrow.toString());
        assertImageSize(slot, 18, 18);
        assertImageSize(fluid, 18, 18);
        assertImageSize(arrow, 20, 40);
    }

    @Test
    void categoriesUseFullSlotsAndTheFilledArrowFrame() throws IOException {
        List<String> slot = Collections.singletonList("SLOT");
        List<String> slotAndArrow = Arrays.asList("SLOT", "PROGRESS_BAR_ARROW");
        assertEquals(slotAndArrow, checkDrawables("CoolantCategory"));
        assertEquals(slotAndArrow, checkDrawables("FissionFuelCategory"));
        assertEquals(slot, checkDrawables("ModeratorCategory"));
        assertEquals(slot, checkDrawables("GTFluidVeinCategory"));
        assertEquals(slot, checkDrawables("GTOreCategory"));
        assertEquals(slot, checkDrawables("MaterialTreeCategory"));
        assertEquals(Arrays.asList("SLOT", "FLUID_SLOT"), checkDrawables("OreByProductCategory"));
    }

    private static void assertImageSize(ResourceLocation location, int width, int height) throws IOException {
        String path = "/assets/" + location.getNamespace() + "/" + location.getPath();
        try (InputStream stream = BasicJeiTextureTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, path);
            assertEquals(width, image.getWidth(), path);
            assertEquals(height, image.getHeight(), path);
        }
    }

    private static List<String> checkDrawables(String category) throws IOException {
        ClassNode type = new ClassNode();
        try (InputStream stream = BasicJeiTextureTest.class.getResourceAsStream(category + ".class")) {
            assertNotNull(stream, category);
            new ClassReader(stream).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        List<String> textures = new ArrayList<>();
        for (MethodNode method : type.methods) {
            if (!"<init>".equals(method.name)) continue;
            for (AbstractInsnNode node : method.instructions.toArray()) {
                if (node.getOpcode() != Opcodes.GETSTATIC) continue;
                FieldInsnNode field = (FieldInsnNode) node;
                if (!"gregtech/api/mui/GTGuiTextures".equals(field.owner)) continue;
                textures.add(field.name);
                AbstractInsnNode crop = assertCall(field.getNext(), "getLocation");
                if ("PROGRESS_BAR_ARROW".equals(field.name)) {
                    AbstractInsnNode size = assertCall(crop, "drawableBuilder", 0, 20, 20, 20);
                    assertCall(size, "setTextureSize", 20, 40);
                } else {
                    AbstractInsnNode size = assertCall(crop, "drawableBuilder", 0, 0, 18, 18);
                    assertCall(size, "setTextureSize", 18, 18);
                }
            }
        }
        return textures;
    }

    private static AbstractInsnNode assertCall(AbstractInsnNode node, String name, int... arguments) {
        for (int value : arguments) {
            if (node instanceof IntInsnNode) {
                assertEquals(value, ((IntInsnNode) node).operand, name);
            } else {
                assertEquals(Opcodes.ICONST_0 + value, node.getOpcode(), name);
            }
            node = node.getNext();
        }
        assertEquals(name, ((MethodInsnNode) node).name);
        return node.getNext();
    }
}
