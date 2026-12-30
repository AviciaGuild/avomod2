package cf.avicia.avomod2.client.commands;

import cf.avicia.avomod2.client.commands.subcommands.*;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

public class CommandInitializer {
    private static LiteralCommandNode<FabricClientCommandSource> avomodCommand = null;

    public static void initializeCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            avomodCommand = dispatcher.register(
                    ClientCommands.literal("avomod")
                            .then(PlayerGuildCommand.command("playerguild"))
                            .then(PlayerGuildCommand.command("pg"))
                            .then(OnlineMembersCommand.command("onlinemembers"))
                            .then(OnlineMembersCommand.command("om"))
                            .then(PlayerCountCommand.command("playercount"))
                            .then(PlayerCountCommand.command("pc"))
                            .then(FindCommand.command("find"))
                            .then(LastSeenCommand.command("lastseen"))
                            .then(LastSeenCommand.command("ls"))
                            .then(ConfigsCommand.command("configs"))
                            .then(ConfigsCommand.command("cf"))
                            .then(UpCommand.command("up"))
                            .then(AgeCommand.command("age"))
                            .then(AutoStreamCommand.command("autostream"))
                            .then(AutoStreamCommand.command("as"))
                            .then(LocationsCommand.command("locations"))
                            .then(LocationsCommand.command("l"))
                            .then(LocationsCommand.command("hud"))
                            .then(CongratulateCommand.command("congratulate"))
                            .then(WarsCommand.command("wars"))
                            .then(BeaconCommand.command("beacon"))
                            .then(TotemCommand.command("totem"))
                            .then(SpotsCommand.command("spots"))
                            .executes(context -> {
                                context.getSource().sendFeedback(Component.literal("Command for AvoMod2"));
                                return 0;
                            })
            );
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(
                    ClientCommands.literal("am").redirect(avomodCommand).executes(context -> {
                        context.getSource().sendFeedback(Component.literal("Command for AvoMod2"));
                        return 0;
                    })
            );
        });
    }
}
