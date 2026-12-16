package gregtech.api.mui;

import gregtech.api.GTValues;
import gregtech.api.util.Mods;

import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.transfer.RecipeTransferErrorInternal;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GregTechGuiScreenTransferTest {

    private static final String TRANSFER_HANDLER_INTERNAL =
            "com/cleanroommc/modularui/integration/recipeviewer/RecipeViewerRecipeTransferHandler";
    private static final String TRANSFER_HANDLER_NAME = TRANSFER_HANDLER_INTERNAL.replace('/', '.');
    private static final String TRANSFER_DESC =
            "(Lmezz/jei/api/gui/IRecipeLayout;ZZ)Lmezz/jei/api/recipe/transfer/IRecipeTransferError;";
    private static final String OPTIONAL_INTERFACE = "Lnet/minecraftforge/fml/common/Optional$Interface;";
    private static final String OPTIONAL_METHOD = "Lnet/minecraftforge/fml/common/Optional$Method;";

    @Test
    void screenImplementsOptionalTransferHandlerAndReturnsInternalError() throws Exception {
        Path root = Paths.get(GTValues.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ClassNode screen = new ClassNode();
        new ClassReader(Files.readAllBytes(root.resolve("gregtech/api/mui/GregTechGuiScreen.class")))
                .accept(screen, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

        assertTrue(screen.interfaces.contains(TRANSFER_HANDLER_INTERNAL));
        AnnotationNode optionalIface = findAnnotation(screen.visibleAnnotations, OPTIONAL_INTERFACE);
        assertNotNull(optionalIface);
        assertEquals(Mods.Names.JUST_ENOUGH_ITEMS, annotationValue(optionalIface, "modid"));
        assertEquals(TRANSFER_HANDLER_NAME, annotationValue(optionalIface, "iface"));

        MethodNode transfer = screen.methods.stream()
                .filter(m -> "transferRecipe".equals(m.name) && TRANSFER_DESC.equals(m.desc))
                .findFirst().orElse(null);
        assertNotNull(transfer);
        AnnotationNode optionalMethod = findAnnotation(transfer.visibleAnnotations, OPTIONAL_METHOD);
        assertNotNull(optionalMethod);
        assertEquals(Mods.Names.JUST_ENOUGH_ITEMS, annotationValue(optionalMethod, "modid"));

        List<AbstractInsnNode> ops = realInsns(transfer);
        assertEquals(2, ops.size());
        assertEquals(Opcodes.GETSTATIC, ops.get(0).getOpcode());
        FieldInsnNode field = (FieldInsnNode) ops.get(0);
        assertEquals("mezz/jei/transfer/RecipeTransferErrorInternal", field.owner);
        assertEquals("INSTANCE", field.name);
        assertEquals(Opcodes.ARETURN, ops.get(1).getOpcode());
    }

    @Test
    void internalErrorSingletonReportsInternalType() {
        assertNotNull(RecipeTransferErrorInternal.INSTANCE);
        assertEquals(IRecipeTransferError.Type.INTERNAL, RecipeTransferErrorInternal.INSTANCE.getType());
    }

    private static AnnotationNode findAnnotation(List<AnnotationNode> annotations, String desc) {
        if (annotations == null) return null;
        for (AnnotationNode node : annotations) {
            if (desc.equals(node.desc)) return node;
        }
        return null;
    }

    private static Object annotationValue(AnnotationNode annotation, String key) {
        if (annotation.values == null) return null;
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (key.equals(annotation.values.get(i))) return annotation.values.get(i + 1);
        }
        return null;
    }

    private static List<AbstractInsnNode> realInsns(MethodNode method) {
        List<AbstractInsnNode> ops = new ArrayList<>();
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() >= 0) ops.add(insn);
        }
        return ops;
    }
}
