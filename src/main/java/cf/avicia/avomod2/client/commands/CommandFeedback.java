package cf.avicia.avomod2.client.commands;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class CommandFeedback {
    private CommandFeedback() {}

    /**
     * Commands fetch from the web on background threads, but adding chat messages touches rendering and must happen
     * on the client thread (otherwise: "RenderSystem called from wrong thread" and the message is lost).
     */
    public static void send(CommandContext<FabricClientCommandSource> context, Component text) {
        Minecraft.getInstance().execute(() -> context.getSource().sendFeedback(text));
    }
}
