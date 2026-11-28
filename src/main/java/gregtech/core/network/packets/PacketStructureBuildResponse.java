package gregtech.core.network.packets;

import gregtech.api.network.IClientExecutor;
import gregtech.api.network.IPacket;
import gregtech.api.pattern.StructureBuildResult;
import gregtech.client.gui.MultiblockBuildWizardScreen;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified Server -> Client response for the structure build wizard (material bill or build execution result).
 * Replaces {@code SPacketStructureBuildBill} and {@code SPacketStructureBuildResult}.
 */
public final class PacketStructureBuildResponse implements IPacket, IClientExecutor {

    private static final byte KIND_BILL = 0;
    private static final byte KIND_RESULT = 1;
    private static final int MAX_STACKS = 4096;
    private static final int MAX_ROLES = 128;

    private byte kind;
    private int requestId;
    private int placedCells;
    private boolean handledByController;
    private boolean networkLinked;
    private List<ItemStack> requiredItems = Collections.emptyList();
    private List<ItemStack> missingItems = Collections.emptyList();
    private Map<String, List<ItemStack>> roleItems = Collections.emptyMap();

    public PacketStructureBuildResponse() {}

    @NotNull
    public static PacketStructureBuildResponse bill(int requestId, @NotNull StructureBuildResult result,
                                                    boolean networkLinked) {
        PacketStructureBuildResponse packet = new PacketStructureBuildResponse();
        packet.kind = KIND_BILL;
        packet.requestId = requestId;
        packet.placedCells = result.getPlacedCells();
        packet.requiredItems = toStacks(result.getRequiredItems());
        packet.missingItems = toStacks(result.getMissingItems());
        packet.networkLinked = networkLinked;
        Map<String, List<ItemStack>> roles = new HashMap<>();
        for (Map.Entry<String, List<StructureBuildResult.ItemAmount>> entry : result.getRoleItems().entrySet()) {
            roles.put(entry.getKey(), toStacks(entry.getValue()));
        }
        packet.roleItems = roles;
        return packet;
    }

    @NotNull
    public static PacketStructureBuildResponse result(@NotNull StructureBuildResult result,
                                                      boolean handledByController) {
        PacketStructureBuildResponse packet = new PacketStructureBuildResponse();
        packet.kind = KIND_RESULT;
        packet.placedCells = result.getPlacedCells();
        packet.handledByController = handledByController;
        packet.missingItems = toStacks(result.getMissingItems());
        return packet;
    }

    @Override
    public void encode(PacketBuffer buf) {
        buf.writeByte(kind);
        buf.writeVarInt(placedCells);
        writeStacks(buf, missingItems);
        if (kind == KIND_BILL) {
            buf.writeVarInt(requestId);
            writeStacks(buf, requiredItems);
            buf.writeVarInt(roleItems.size());
            for (Map.Entry<String, List<ItemStack>> entry : roleItems.entrySet()) {
                ByteBufUtils.writeUTF8String(buf, entry.getKey());
                writeStacks(buf, entry.getValue());
            }
            buf.writeBoolean(networkLinked);
        } else if (kind == KIND_RESULT) {
            buf.writeBoolean(handledByController);
        } else {
            throw new IllegalArgumentException("Unknown structure build response kind: " + kind);
        }
    }

    @Override
    public void decode(PacketBuffer buf) {
        kind = buf.readByte();
        placedCells = buf.readVarInt();
        missingItems = readStacks(buf);
        if (kind == KIND_BILL) {
            requestId = buf.readVarInt();
            requiredItems = readStacks(buf);
            int roleCount = buf.readVarInt();
            if (roleCount < 0 || roleCount > MAX_ROLES) {
                roleItems = Collections.emptyMap();
                buf.skipBytes(buf.readableBytes());
                return;
            }
            Map<String, List<ItemStack>> roles = new HashMap<>(roleCount);
            for (int i = 0; i < roleCount && buf.isReadable(); i++) {
                String role = ByteBufUtils.readUTF8String(buf);
                roles.put(role, readStacks(buf));
            }
            roleItems = roles;
            networkLinked = buf.readBoolean();
        } else if (kind == KIND_RESULT) {
            handledByController = buf.readBoolean();
        } else {
            throw new IllegalArgumentException("Unknown structure build response kind: " + kind);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void executeClient(NetHandlerPlayClient handler) {
        if (kind == KIND_BILL) {
            MultiblockBuildWizardScreen.onBillReceived(new BillSnapshot(
                    requestId, placedCells, requiredItems, missingItems, roleItems, networkLinked));
        } else if (kind == KIND_RESULT) {
            MultiblockBuildWizardScreen.onBuildResultReceived(new BuildResultSnapshot(
                    placedCells, handledByController, missingItems));
        }
    }

    @NotNull
    private static List<ItemStack> toStacks(@NotNull List<StructureBuildResult.ItemAmount> amounts) {
        List<ItemStack> stacks = new ArrayList<>(amounts.size());
        for (StructureBuildResult.ItemAmount amount : amounts) {
            ItemStack stack = amount.getStack().copy();
            stack.setCount(amount.getCount());
            stacks.add(stack);
        }
        return stacks;
    }

    private static void writeStacks(@NotNull PacketBuffer buf, @NotNull List<ItemStack> stacks) {
        buf.writeVarInt(stacks.size());
        for (ItemStack stack : stacks) {
            ByteBufUtils.writeItemStack(buf, stack);
            buf.writeVarInt(stack.getCount());
        }
    }

    @NotNull
    private static List<ItemStack> readStacks(@NotNull PacketBuffer buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_STACKS) {
            return Collections.emptyList();
        }
        List<ItemStack> stacks = new ArrayList<>(size);
        for (int i = 0; i < size && buf.isReadable(); i++) {
            ItemStack stack = ByteBufUtils.readItemStack(buf);
            stack.setCount(buf.readVarInt());
            stacks.add(stack);
        }
        return stacks;
    }

    public static final class BillSnapshot {

        private final int requestId;
        private final int placedCells;
        private final List<ItemStack> requiredItems;
        private final List<ItemStack> missingItems;
        private final Map<String, List<ItemStack>> roleItems;
        private final boolean networkLinked;

        BillSnapshot(int requestId, int placedCells, @NotNull List<ItemStack> requiredItems,
                     @NotNull List<ItemStack> missingItems, @NotNull Map<String, List<ItemStack>> roleItems,
                     boolean networkLinked) {
            this.requestId = requestId;
            this.placedCells = placedCells;
            this.requiredItems = Collections.unmodifiableList(new ArrayList<>(requiredItems));
            this.missingItems = Collections.unmodifiableList(new ArrayList<>(missingItems));
            this.networkLinked = networkLinked;
            Map<String, List<ItemStack>> roles = new HashMap<>(roleItems.size());
            for (Map.Entry<String, List<ItemStack>> entry : roleItems.entrySet()) {
                roles.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
            }
            this.roleItems = Collections.unmodifiableMap(roles);
        }

        public int getRequestId() {
            return requestId;
        }

        public int getPlacedCells() {
            return placedCells;
        }

        @NotNull
        public List<ItemStack> getRequiredItems() {
            return requiredItems;
        }

        @NotNull
        public List<ItemStack> getMissingItems() {
            return missingItems;
        }

        public boolean isNetworkLinked() {
            return networkLinked;
        }

        @NotNull
        public Map<String, List<ItemStack>> getRoleItems() {
            return roleItems;
        }
    }

    public static final class BuildResultSnapshot {

        private final int placedCells;
        private final boolean handledByController;
        private final List<ItemStack> missingItems;

        BuildResultSnapshot(int placedCells, boolean handledByController, @NotNull List<ItemStack> missingItems) {
            this.placedCells = placedCells;
            this.handledByController = handledByController;
            this.missingItems = Collections.unmodifiableList(new ArrayList<>(missingItems));
        }

        public int getPlacedCells() {
            return placedCells;
        }

        public boolean isHandledByController() {
            return handledByController;
        }

        @NotNull
        public List<ItemStack> getMissingItems() {
            return missingItems;
        }
    }
}
