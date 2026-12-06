package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.client.renderer.totem.TotemHighlight;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** /am totem nearest|best: re-plans the shown totem spot (set from the item info panel's Totem link). */
public class TotemCommand {
    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.literal("nearest").executes(context -> replan(context.getSource(), true)))
                .then(ClientCommandManager.literal("best").executes(context -> replan(context.getSource(), false)));
    }

    private static int replan(FabricClientCommandSource source, boolean nearest) {
        if (!TotemHighlight.replan(nearest)) {
            source.sendFeedback(Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA)
                    .append(Text.literal("No totem spot shown; use Totem on a mob in an item's info panel").formatted(Formatting.GRAY)));
        }
        return 1;
    }
}
