package gregtech.loaders.recipe.handlers;

import gregtech.api.recipes.alloyblast.AlloyBlastRecipeProducer;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.AlloyBlastProperty;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.PropertyKey;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class AlloyBlastRecipeHandlerTest {

    @Test
    void generateAlloyBlastRecipesInvokesProducerWhenBlastPropertyPresent() {
        Material alloy = new Material(new ResourceLocation("test", "abs_with_blast")) {};
        BlastProperty blast = new BlastProperty(1800);
        alloy.getProperties().setProperty(PropertyKey.BLAST, blast);
        AlloyBlastProperty alloyProp = new AlloyBlastProperty(1800);
        AtomicReference<Material> seenMaterial = new AtomicReference<>();
        AtomicReference<BlastProperty> seenBlast = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        alloyProp.setRecipeProducer(new AlloyBlastRecipeProducer() {

            @Override
            public void produce(@NotNull Material material, @NotNull BlastProperty blastProperty) {
                calls.incrementAndGet();
                seenMaterial.set(material);
                seenBlast.set(blastProperty);
            }
        });

        AlloyBlastRecipeHandler.generateAlloyBlastRecipes(null, alloy, alloyProp);

        assertEquals(1, calls.get());
        assertSame(alloy, seenMaterial.get());
        assertSame(blast, seenBlast.get());
    }

    @Test
    void generateAlloyBlastRecipesSkipsMaterialWithoutBlastProperty() {
        Material nonBlast = new Material(new ResourceLocation("test", "abs_no_blast")) {};
        AlloyBlastProperty alloyProp = new AlloyBlastProperty(1200);
        AtomicReference<Material> seenMaterial = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        alloyProp.setRecipeProducer(new AlloyBlastRecipeProducer() {

            @Override
            public void produce(@NotNull Material material, @NotNull BlastProperty blastProperty) {
                calls.incrementAndGet();
                seenMaterial.set(material);
            }
        });

        AlloyBlastRecipeHandler.generateAlloyBlastRecipes(null, nonBlast, alloyProp);

        assertEquals(0, calls.get());
        assertNull(seenMaterial.get());
    }
}
