package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.utils.BeaconManager;
import cf.avicia.avomod2.utils.Coordinates;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** /am beacon: lists AvoMod's active beacons with clear links; /am beacon clear removes the item beacon. */
public class BeaconCommand {
    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.literal("clear").executes(context -> {
                    BeaconManager.clearItemBeacon();
                    send(context, Text.literal("Item beacon cleared").formatted(Formatting.GRAY));
                    return 1;
                }))
                .then(ClientCommandManager.literal("clearcompass").executes(context -> {
                    BeaconManager.compassLocation = null;
                    BeaconManager.compassTerritory = null;
                    send(context, Text.literal("Compass beacon cleared").formatted(Formatting.GRAY));
                    return 1;
                }))
                .executes(BeaconCommand::list);
    }

    private static int list(CommandContext<FabricClientCommandSource> context) {
        boolean any = false;
        if (BeaconManager.itemBeaconLocation != null) {
            send(context, line("Item", Formatting.LIGHT_PURPLE, BeaconManager.itemBeaconTitle, BeaconManager.itemBeaconLocation, "/am beacon clear"));
            any = true;
        }
        if (cf.avicia.avomod2.client.renderer.totem.TotemHighlight.isActive()) {
            send(context, Text.literal("Totem spot: ").formatted(Formatting.LIGHT_PURPLE)
                    .append(Text.literal(cf.avicia.avomod2.client.renderer.totem.TotemHighlight.describe()).formatted(Formatting.WHITE))
                    .append(Text.literal("  ")).append(clearLink("/am totem clear")));
            any = true;
        }
        if (cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.isActive()) {
            send(context, Text.literal("Spawn spots: ").formatted(Formatting.AQUA)
                    .append(Text.literal(cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.title()).formatted(Formatting.WHITE))
                    .append(Text.literal("  ")).append(clearLink("/am spots clear")));
            any = true;
        }
        if (BeaconManager.compassLocation != null) {
            send(context, line("Compass", Formatting.BLUE, BeaconManager.compassTerritory, BeaconManager.compassLocation, "/am beacon clearcompass"));
            any = true;
        }
        if (BeaconManager.soonestTerritoryLocation != null) {
            // Follows the soonest queued war automatically, so there is nothing to clear.
            send(context, line("Soonest war", Formatting.GREEN, BeaconManager.soonestTerritory, BeaconManager.soonestTerritoryLocation, null));
            any = true;
        }
        if (!any) send(context, Text.literal("No active beacons").formatted(Formatting.GRAY));
        return 1;
    }

    private static Text line(String kind, Formatting color, String title, Coordinates location, String clearCommand) {
        MutableText text = Text.literal(kind + ": ").formatted(color)
                .append(Text.literal(title == null ? "" : title).formatted(Formatting.WHITE))
                .append(Text.literal("  " + location.x() + ", " + location.y() + ", " + location.z()).formatted(Formatting.AQUA));
        long distance = BeaconManager.distanceTo(location);
        if (distance >= 0) text.append(Text.literal("  " + distance + "m away").formatted(Formatting.YELLOW));
        if (clearCommand != null) text.append(Text.literal("  ")).append(clearLink(clearCommand));
        return text;
    }

    /** A clickable "[Clear]" that runs the given command. */
    public static Text clearLink(String command) {
        return Text.literal("[Clear]").styled(style -> style.withColor(Formatting.RED).withClickEvent(new ClickEvent.RunCommand(command)));
    }

    private static void send(CommandContext<FabricClientCommandSource> context, Text message) {
        context.getSource().sendFeedback(Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA).append(message));
    }
}
