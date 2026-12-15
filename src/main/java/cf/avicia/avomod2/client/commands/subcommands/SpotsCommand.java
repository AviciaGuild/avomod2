package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** /am spots clear|track|untrack: hides the shown spawn spots, or turns rare-mob tracking (checked spots) on or off. */
public class SpotsCommand {
    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.literal("track").executes(context -> track(context.getSource(), true)))
                .then(ClientCommandManager.literal("untrack").executes(context -> track(context.getSource(), false)))
                .then(ClientCommandManager.literal("clear").executes(context -> {
                    boolean was = SpawnSpots.isActive();
                    SpawnSpots.clear();
                    context.getSource().sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                            .append(Component.literal(was ? "Spawn spots cleared" : "No spawn spots shown; use Spots on a mob in an item's info panel").withStyle(ChatFormatting.GRAY)));
                    return 1;
                }));
    }

    private static int track(FabricClientCommandSource source, boolean on) {
        if (!SpawnSpots.setTracking(on)) {
            source.sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("No spawn spots shown; use Spots on a mob in an item's info panel").withStyle(ChatFormatting.GRAY)));
        } else if (!on) {
            source.sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal("Stopped tracking checked spots").withStyle(ChatFormatting.GRAY)));
        }
        return 1;
    }
}
