package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.utils.BeaconManager;
import cf.avicia.avomod2.utils.Coordinates;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** /am beacon: lists AvoMod's active beacons with clear links; /am beacon clear removes the item beacon. */
public class BeaconCommand {
    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.literal("clear").executes(context -> {
                    BeaconManager.clearItemBeacon();
                    send(context, Component.literal("Item beacon cleared").withStyle(ChatFormatting.GRAY));
                    return 1;
                }))
                .then(ClientCommandManager.literal("clearcompass").executes(context -> {
                    BeaconManager.compassLocation = null;
                    BeaconManager.compassTerritory = null;
                    send(context, Component.literal("Compass beacon cleared").withStyle(ChatFormatting.GRAY));
                    return 1;
                }))
                .executes(BeaconCommand::list);
    }

    private static int list(CommandContext<FabricClientCommandSource> context) {
        boolean any = false;
        if (BeaconManager.itemBeaconLocation != null) {
            send(context, line("Item", ChatFormatting.LIGHT_PURPLE, BeaconManager.itemBeaconTitle, BeaconManager.itemBeaconLocation, "/am beacon clear"));
            any = true;
        }
        if (cf.avicia.avomod2.client.renderer.totem.TotemHighlight.isActive()) {
            send(context, Component.literal("Totem spot: ").withStyle(ChatFormatting.LIGHT_PURPLE)
                    .append(Component.literal(cf.avicia.avomod2.client.renderer.totem.TotemHighlight.describe()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  ")).append(clearLink("/am totem clear")));
            any = true;
        }
        if (cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.isActive()) {
            send(context, Component.literal("Spawn spots: ").withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.title()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  ")).append(clearLink("/am spots clear")));
            any = true;
        }
        if (BeaconManager.compassLocation != null) {
            send(context, line("Compass", ChatFormatting.BLUE, BeaconManager.compassTerritory, BeaconManager.compassLocation, "/am beacon clearcompass"));
            any = true;
        }
        if (BeaconManager.soonestTerritoryLocation != null) {
            // Follows the soonest queued war automatically, so there is nothing to clear.
            send(context, line("Soonest war", ChatFormatting.GREEN, BeaconManager.soonestTerritory, BeaconManager.soonestTerritoryLocation, null));
            any = true;
        }
        if (!any) send(context, Component.literal("No active beacons").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static Component line(String kind, ChatFormatting color, String title, Coordinates location, String clearCommand) {
        MutableComponent text = Component.literal(kind + ": ").withStyle(color)
                .append(Component.literal(title == null ? "" : title).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("  " + location.x() + ", " + location.y() + ", " + location.z()).withStyle(ChatFormatting.AQUA));
        long distance = BeaconManager.distanceTo(location);
        if (distance >= 0) text.append(Component.literal("  " + distance + "m away").withStyle(ChatFormatting.YELLOW));
        if (clearCommand != null) text.append(Component.literal("  ")).append(clearLink(clearCommand));
        return text;
    }

    /** A clickable "[Clear]" that runs the given command. */
    public static Component clearLink(String command) {
        return Component.literal("[Clear]").withStyle(style -> style.withColor(ChatFormatting.RED).withClickEvent(new ClickEvent.RunCommand(command)));
    }

    private static void send(CommandContext<FabricClientCommandSource> context, Component message) {
        context.getSource().sendFeedback(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA).append(message));
    }
}
