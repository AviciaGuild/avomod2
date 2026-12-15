package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.client.renderer.totem.TotemHighlight;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** /am totem nearest|best|clear: re-plans or clears the shown totem spot (set from the item info panel's Totem link). */
public class TotemCommand {
    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.literal("nearest").executes(context -> replan(context.getSource(), true)))
                .then(ClientCommandManager.literal("best").executes(context -> replan(context.getSource(), false)))
                .then(ClientCommandManager.literal("preview").executes(context -> {
                    boolean on = cf.avicia.avomod2.client.renderer.totem.TotemPreview.toggle();
                    context.getSource().sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                            .append(Component.literal("Mob Totem preview " + (on ? "on: shows what a totem where you stand would cover" : "off")).withStyle(ChatFormatting.GRAY)));
                    return 1;
                }))
                .then(ClientCommandManager.literal("clear").executes(context -> {
                    boolean was = TotemHighlight.isActive();
                    cf.avicia.avomod2.utils.BeaconManager.clearItemBeacon(); // also clears the totem highlight
                    TotemHighlight.clear();
                    context.getSource().sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                            .append(Component.literal(was ? "Totem spot cleared" : "No totem spot shown").withStyle(ChatFormatting.GRAY)));
                    return 1;
                }));
    }

    private static int replan(FabricClientCommandSource source, boolean nearest) {
        if (!TotemHighlight.replan(nearest)) {
            source.sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("No totem spot shown; use Totem on a mob in an item's info panel").withStyle(ChatFormatting.GRAY)));
        }
        return 1;
    }
}
