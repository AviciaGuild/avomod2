package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.client.commands.CommandFeedback;
import cf.avicia.avomod2.webrequests.wynnapi.PlayerStats;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;

public class LastSeenCommand {
    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.argument("name", word())
                        .executes(context -> {
                            String username = getString(context, "name");
                            Thread thread = new Thread(() -> {
                                PlayerStats playerStats = new PlayerStats(username);
                                String formattedUsername = playerStats.getUsername();
                                boolean isOnline = playerStats.isOnline();
                                String world = playerStats.getServer();
                                String timeSinceLastJoin = playerStats.getTimeSinceLastJoin();
                                if (formattedUsername != null && world != null && isOnline) {
                                    CommandFeedback.send(context, Component.literal("§b" + formattedUsername + "§7 is online on §b" + world));
                                } else if(timeSinceLastJoin != null) {
                                    CommandFeedback.send(context, Component.literal("§b" + formattedUsername + "§7 was last seen §b" + timeSinceLastJoin + "§7 ago."));
                                } else {
                                    CommandFeedback.send(context, Component.literal("§4" + username + "§c is not a Wynncraft player!"));
                                }
                            });
                            thread.start();
                            return 0;
                        }));
    }
}
