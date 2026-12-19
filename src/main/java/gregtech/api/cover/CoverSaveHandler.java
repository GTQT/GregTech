package gregtech.api.cover;

import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

public final class CoverSaveHandler {

    private CoverSaveHandler() {}

    /**
     * Write sync data for a CoverableView's covers
     *
     * @param buf           the buf to write to
     * @param coverableView the CoverableView containing the covers
     */
    public static void writeInitialSyncData(@NotNull PacketBuffer buf, @NotNull CoverableView coverableView) {
        writeInitialSyncData(buf, coverableView, CoverDefinition::getNetworkIdForCover);
    }

    static void writeInitialSyncData(@NotNull PacketBuffer buf, @NotNull CoverableView coverableView,
                                     @NotNull ToIntFunction<CoverDefinition> networkIdLookup) {
        Cover[] covers = new Cover[EnumFacing.VALUES.length];
        int count = 0;
        for (EnumFacing facing : EnumFacing.VALUES) {
            Cover cover = coverableView.getCoverAtSide(facing);
            if (cover != null) {
                covers[count++] = cover;
            }
        }

        // need to write count so the reader knows not to do anything for covers
        buf.writeByte(count);
        if (count == 0) return;

        for (int i = 0; i < count; i++) {
            Cover cover = covers[i];
            buf.writeByte(cover.getAttachedSide().ordinal());
            buf.writeVarInt(networkIdLookup.applyAsInt(cover.getDefinition()));
            cover.writeInitialSyncData(buf);
        }
    }

    /**
     * Receive sync data for a CoverHolder's covers
     *
     * @param buf         the buf to read from
     * @param coverHolder the CoverHolder containing the covers
     */
    public static void receiveInitialSyncData(@NotNull PacketBuffer buf, @NotNull CoverHolder coverHolder) {
        receiveInitialSyncData(buf, coverHolder, CoverDefinition::getCoverByNetworkId);
    }

    static void receiveInitialSyncData(@NotNull PacketBuffer buf, @NotNull CoverHolder coverHolder,
                                       @NotNull IntFunction<CoverDefinition> coverLookup) {
        final int count = buf.readByte();
        if (count == 0) return;
        if (count < 0 || count > EnumFacing.VALUES.length) {
            GTLog.logger.error("Invalid cover count {} at position {}", count, coverHolder.getPos());
            return;
        }

        for (int i = 0; i < count; i++) {
            int sideIndex = buf.readByte();
            if (sideIndex < 0 || sideIndex >= EnumFacing.VALUES.length) {
                GTLog.logger.error("Invalid cover side index {} at position {}", sideIndex, coverHolder.getPos());
                return;
            }
            EnumFacing facing = EnumFacing.VALUES[sideIndex];
            int id = buf.readVarInt();
            CoverDefinition definition = coverLookup.apply(id);

            if (definition == null) {
                GTLog.logger.error("Unable to find CoverDefinition for Network ID {} at position {}", id,
                        coverHolder.getPos());
                break;
            }
            Cover cover = definition.createCover(coverHolder, facing);
            cover.readInitialSyncData(buf);
            coverHolder.addCover(facing, cover);
        }
    }

    /**
     * Write a cover's placement customData
     *
     * @param coverHolder   the CoverHolder to write cover placement data to
     * @param discriminator the discriminator the CoverableView uses for the operation
     * @param side          the side the cover is attached to
     * @param cover         the cover
     */
    public static void writeCoverPlacement(@NotNull CoverHolder coverHolder, int discriminator,
                                           @NotNull EnumFacing side, @NotNull Cover cover) {
        writeCoverPlacement(coverHolder, discriminator, side, cover, CoverDefinition::getNetworkIdForCover);
    }

    static void writeCoverPlacement(@NotNull CoverHolder coverHolder, int discriminator,
                                    @NotNull EnumFacing side, @NotNull Cover cover,
                                    @NotNull ToIntFunction<CoverDefinition> networkIdLookup) {
        coverHolder.writeCustomData(discriminator, buf -> {
            buf.writeByte(side.getIndex());
            buf.writeVarInt(networkIdLookup.applyAsInt(cover.getDefinition()));
            cover.writeInitialSyncData(buf);
        });
    }

    /**
     * Read a cover's placement customData
     *
     * @param buf         the buffer to read from
     * @param coverHolder the CoverHolder the cover is placed on
     */
    public static void readCoverPlacement(@NotNull PacketBuffer buf, @NotNull CoverHolder coverHolder) {
        readCoverPlacement(buf, coverHolder, CoverDefinition::getCoverByNetworkId);
    }

    static void readCoverPlacement(@NotNull PacketBuffer buf, @NotNull CoverHolder coverHolder,
                                   @NotNull IntFunction<CoverDefinition> coverLookup) {
        // cover placement event
        int sideIndex = buf.readByte();
        if (sideIndex < 0 || sideIndex >= EnumFacing.VALUES.length) {
            GTLog.logger.error("Invalid cover placement side index {} at position {}", sideIndex,
                    coverHolder.getPos());
            return;
        }
        EnumFacing placementSide = EnumFacing.VALUES[sideIndex];
        int id = buf.readVarInt();
        CoverDefinition coverDefinition = coverLookup.apply(id);
        if (coverDefinition == null) {
            GTLog.logger.error("Unable to find CoverDefinition for Network ID {} at position {}", id,
                    coverHolder.getPos());
        } else {
            Cover cover = coverDefinition.createCover(coverHolder, placementSide);
            coverHolder.addCover(placementSide, cover);

            cover.readInitialSyncData(buf);
        }
        coverHolder.scheduleRenderUpdate();
    }

    /**
     * Writes a CoverableView's covers to NBT
     *
     * @param tagCompound   the tag compound to write to
     * @param coverableView the CoverableView containing the cover
     */
    public static void writeCoverNBT(@NotNull NBTTagCompound tagCompound, @NotNull CoverableView coverableView) {
        NBTTagList coversList = new NBTTagList();
        for (EnumFacing coverSide : EnumFacing.VALUES) {
            Cover cover = coverableView.getCoverAtSide(coverSide);
            if (cover != null) {
                NBTTagCompound tag = new NBTTagCompound();
                ResourceLocation coverId = cover.getDefinition().getResourceLocation();
                tag.setString("CoverId", coverId.toString());
                tag.setByte("Side", (byte) coverSide.getIndex());
                cover.writeToNBT(tag);
                coversList.appendTag(tag);
            }
        }
        tagCompound.setTag("Covers", coversList);
    }

    /**
     * Reads a CoverableView's covers from NBT
     *
     * @param tagCompound        the tag compound to read from
     * @param coverHolder        the CoverHolder to store the covers in
     * @param coverStoreFunction a function to directly store the cover field
     */
    public static void readCoverNBT(@NotNull NBTTagCompound tagCompound, @NotNull CoverHolder coverHolder,
                                    @NotNull BiConsumer<EnumFacing, Cover> coverStoreFunction) {
        readCoverNBT(tagCompound, coverHolder, coverStoreFunction, CoverDefinition::getCoverById);
    }

    static void readCoverNBT(@NotNull NBTTagCompound tagCompound, @NotNull CoverHolder coverHolder,
                             @NotNull BiConsumer<EnumFacing, Cover> coverStoreFunction,
                             @NotNull Function<ResourceLocation, CoverDefinition> coverLookup) {
        NBTTagList coversList = tagCompound.getTagList("Covers", Constants.NBT.TAG_COMPOUND);
        for (int index = 0; index < coversList.tagCount(); index++) {
            NBTTagCompound tag = coversList.getCompoundTagAt(index);
            if (tag.hasKey("CoverId", Constants.NBT.TAG_STRING)) {
                int sideIndex = tag.getByte("Side");
                if (sideIndex < 0 || sideIndex >= EnumFacing.VALUES.length) {
                    GTLog.logger.error("Invalid cover side index {} for cover {} at position {}", sideIndex,
                            tag.getString("CoverId"), coverHolder.getPos());
                    continue;
                }
                EnumFacing coverSide = EnumFacing.VALUES[sideIndex];
                ResourceLocation coverLocation = new ResourceLocation(tag.getString("CoverId"));
                CoverDefinition coverDefinition = coverLookup.apply(coverLocation);
                if (coverDefinition == null) {
                    GTLog.logger.error("Unable to find CoverDefinition for ResourceLocation {} at position {}",
                            coverLocation, coverHolder.getPos());
                } else {
                    Cover cover = coverDefinition.createCover(coverHolder, coverSide);
                    cover.readFromNBT(tag);
                    coverStoreFunction.accept(coverSide, cover);
                }
            }
        }
    }
}
