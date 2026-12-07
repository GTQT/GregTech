package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IQuantumController;
import gregtech.client.gui.QuantumStorageClientHelper;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorage.IndicatorState;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuantumStorageClientSafetyTest {

    @Test
    void resolveControllerPowerAndIndicatorHandlesDisconnectedUnloadedAndPoweredStates() {
        AtomicBoolean invokedWhenDisconnected = new AtomicBoolean(false);
        assertFalse(MetaTileEntityQuantumStorage.resolveControllerPowered(false, () -> {
            invokedWhenDisconnected.set(true);
            return null;
        }));
        assertEquals(IndicatorState.DISCONNECTED,
                MetaTileEntityQuantumStorage.resolveIndicatorState(false, () -> null));
        assertFalse(invokedWhenDisconnected.get());

        assertFalse(MetaTileEntityQuantumStorage.resolveControllerPowered(true, () -> null));
        assertEquals(IndicatorState.CONNECTED,
                MetaTileEntityQuantumStorage.resolveIndicatorState(true, () -> null));

        IQuantumController unpowered = Mockito.mock(IQuantumController.class);
        Mockito.when(unpowered.isPowered()).thenReturn(false);
        assertFalse(MetaTileEntityQuantumStorage.resolveControllerPowered(true, () -> unpowered));
        assertEquals(IndicatorState.CONNECTED,
                MetaTileEntityQuantumStorage.resolveIndicatorState(true, () -> unpowered));

        IQuantumController powered = Mockito.mock(IQuantumController.class);
        Mockito.when(powered.isPowered()).thenReturn(true);
        assertTrue(MetaTileEntityQuantumStorage.resolveControllerPowered(true, () -> powered));
        assertEquals(IndicatorState.POWERED,
                MetaTileEntityQuantumStorage.resolveIndicatorState(true, () -> powered));
    }

    @Test
    void shouldHighlightControllerRequiresNonNullControllerPosAndClientSide() {
        BlockPos controllerPos = new BlockPos(10, 64, -20);
        assertFalse(MetaTileEntityQuantumStorage.shouldHighlightController(null, false));
        assertFalse(MetaTileEntityQuantumStorage.shouldHighlightController(null, true));
        assertFalse(MetaTileEntityQuantumStorage.shouldHighlightController(controllerPos, false));
        assertTrue(MetaTileEntityQuantumStorage.shouldHighlightController(controllerPos, true));
    }

    @Test
    void clientRenderParticleAndTooltipMethodsCarrySideOnlyClientAnnotation() throws NoSuchMethodException {
        SideOnly helperSide = QuantumStorageClientHelper.class.getAnnotation(SideOnly.class);
        assertNotNull(helperSide);
        assertEquals(Side.CLIENT, helperSide.value());

        assertClientOnly(MetaTileEntityQuantumProxy.class, "getParticleTexture");
        assertClientOnly(MetaTileEntityQuantumProxy.class, "renderMetaTileEntity",
                CCRenderState.class, Matrix4.class, IVertexOperation[].class);

        assertClientOnly(MetaTileEntityQuantumExtender.class, "getParticleTexture");
        assertClientOnly(MetaTileEntityQuantumExtender.class, "renderMetaTileEntity",
                CCRenderState.class, Matrix4.class, IVertexOperation[].class);

        assertClientOnly(MetaTileEntityLockedSafe.class, "getParticleTexture");
        assertClientOnly(MetaTileEntityLockedSafe.class, "renderMetaTileEntity",
                CCRenderState.class, Matrix4.class, IVertexOperation[].class);
        assertClientOnly(MetaTileEntityLockedSafe.class, "renderMetaTileEntityFast",
                CCRenderState.class, Matrix4.class, float.class);

        assertClientOnly(MetaTileEntityQuantumStorage.class, "renderIndicatorOverlay",
                CCRenderState.class, Matrix4.class, IVertexOperation[].class);
        assertClientOnly(MetaTileEntityQuantumStorage.class, "addInformation",
                ItemStack.class, World.class, List.class, boolean.class);
    }

    @Test
    void quantumStorageCommonBytecodeContainsZeroDirectMinecraftClientOrHighlightRendererRefs() throws IOException {
        String rawPool = readClassBytesAsLatin1(MetaTileEntityQuantumStorage.class);
        assertFalse(rawPool.contains("net/minecraft/client/"));
        assertFalse(rawPool.contains("BlockPosHighlightRenderer"));
    }

    private static void assertClientOnly(Class<?> owner, String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(methodName, parameterTypes);
        SideOnly sideOnly = method.getAnnotation(SideOnly.class);
        assertNotNull(sideOnly, owner.getSimpleName() + "#" + methodName + " must carry @SideOnly(Side.CLIENT)");
        assertEquals(Side.CLIENT, sideOnly.value());
    }

    private static String readClassBytesAsLatin1(Class<?> clazz) throws IOException {
        String resourcePath = "/" + clazz.getName().replace('.', '/') + ".class";
        try (InputStream in = clazz.getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing class resource: " + resourcePath);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
        }
    }
}
