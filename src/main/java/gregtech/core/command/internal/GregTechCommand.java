package gregtech.core.command.internal;

import gregtech.api.util.ClipboardUtil;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.server.command.CommandTreeBase;

import com.google.common.collect.Lists;
import org.jetbrains.annotations.NotNull;

import java.util.List;

class GregTechCommand extends CommandTreeBase {

    @NotNull
    @Override
    public String getName() {
        return "gregtech";
    }

    @NotNull
    @Override
    public List<String> getAliases() {
        return Lists.newArrayList("gt");
    }

    @NotNull
    @Override
    public String getUsage(@NotNull ICommandSender sender) {
        return "gregtech.command.usage";
    }

    @Override
    public void execute(@NotNull MinecraftServer server, @NotNull ICommandSender sender,
                        String[] args) throws CommandException {
        int action = GregTechCommandHelper.classifyRootSubcommand(args);
        if (action == GregTechCommandHelper.ACTION_COPY) {
            String message = GregTechCommandHelper.joinCopyArgs(args);
            if (sender.getCommandSenderEntity() instanceof EntityPlayerMP) {
                ClipboardUtil.copyToClipboard((EntityPlayerMP) sender.getCommandSenderEntity(), message);
                sender.sendMessage(new TextComponentTranslation("gregtech.command.copy.copied_start")
                        .appendSibling(new TextComponentString(message)
                                .setStyle(new Style().setColor(TextFormatting.GOLD)))
                        .appendSibling(new TextComponentTranslation("gregtech.command.copy.copied_end")));
            }
            return;
        }
        if (action == GregTechCommandHelper.ACTION_UTIL) {
            if (sender.getCommandSenderEntity() instanceof EntityPlayerMP) {
                sender.sendMessage(new TextComponentString(
                        "\u00A76/gt util hand\u00A7r was yeeted. The new command is \u00A76/gt hand\u00A7r"));
            }
            return;
        }
        super.execute(server, sender, args);
    }
}
