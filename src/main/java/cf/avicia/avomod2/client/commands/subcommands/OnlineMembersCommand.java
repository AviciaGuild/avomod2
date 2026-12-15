package cf.avicia.avomod2.client.commands.subcommands;

import cf.avicia.avomod2.client.commands.CommandFeedback;
import cf.avicia.avomod2.webrequests.wynnapi.GuildStats;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

import static com.mojang.brigadier.arguments.StringArgumentType.*;

public class OnlineMembersCommand {

    public static LiteralArgumentBuilder<FabricClientCommandSource> command(String commandName) {
        return ClientCommandManager.literal(commandName)
                .then(ClientCommandManager.argument("guildName", greedyString())
                        .executes(context -> {
                            Thread thread = new Thread(() -> {
                                try {
                                    String guildName = getString(context, "guildName");
                                    // Official API: tag or name lookup, and member entries include online status
                                    GuildStats guildStats = GuildStats.lookup(guildName);
                                    JsonArray guildMembers = guildStats == null ? null : guildStats.getMembers();
                                    List<String> membersWithRankFormatting = new ArrayList<>();
                                    if (guildMembers != null) {
                                        for (JsonElement guildMember : guildMembers) {
                                            JsonObject memberData = guildMember.getAsJsonObject();
                                            if (memberData.has("online") && memberData.get("online").getAsBoolean()) {
                                                membersWithRankFormatting.add(guildStats.getWithRankFormatting(memberData.get("name").getAsString()));
                                            }
                                        }
                                        membersWithRankFormatting.sort(String::compareToIgnoreCase);
                                        CommandFeedback.send(context, Component.literal("§b" + guildStats.getName() + "§3 [§b" + guildStats.getPrefix() + "§3]§7 has §b"
                                                + membersWithRankFormatting.size() + "§7 of §b" + guildMembers.size() + "§7 members online: §b" + String.join(", ", membersWithRankFormatting)
                                                .replaceAll("\\*", "\u2605") // Make the guild stars look good
                                        ));
                                    } else {
                                        CommandFeedback.send(context, Component.literal("§cGuild §4" + guildName + "§c not found"));
                                    }
                                } catch (Exception e) {
                                    e.printStackTrace();
                                    CommandFeedback.send(context, Component.literal("§cGuild not found"));
                                }
                            });
                            thread.start();
                            return 0;
                        }));
    }



}
