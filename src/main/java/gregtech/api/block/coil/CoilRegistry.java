package gregtech.api.block.coil;

import gregtech.api.util.GTControlledRegistry;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;

public class CoilRegistry extends GTControlledRegistry<ResourceLocation, CustomCoilBlock> implements BuilderFactory {

    private final String modid;
    private final int networkId;

    public CoilRegistry(String modId, int networkId) {
        super(Short.MAX_VALUE);
        this.modid = modId;
        this.networkId = networkId;
    }

    @Override
    public CoilBlockBuilder makeBuilder(int id, String name) {
        ResourceLocation loc = new ResourceLocation(this.modid, name);
        return new CoilBlockBuilder(this.modid, b -> register(id, loc, b));
    }

    @Override
    public void register(int id, @NotNull ResourceLocation key, @NotNull CustomCoilBlock value) {
        CoilHelper.validateRegistryNamespace(this.modid, key);
        value.setRegistryName(key);
        super.register(id, key, value);
    }
}
