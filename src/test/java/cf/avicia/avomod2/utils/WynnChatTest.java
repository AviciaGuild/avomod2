package cf.avicia.avomod2.utils;

import cf.avicia.avomod2.client.eventhandlers.chatevents.FilterMessages;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real Wynncraft chat messages (captured December 2026 with the Fieldnotes dev tool, player names redacted to
 * PlayerN / RealNameN) checked against the chat parser.
 */
class WynnChatTest {
    private static final Map<String, Component> FIXTURES = new HashMap<>();

    @BeforeAll
    static void loadFixtures() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                WynnChatTest.class.getResourceAsStream("/chat/wynncraft-chat-2026-12.jsonl")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                Component text = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, obj.get("json")).getOrThrow();
                FIXTURES.put(obj.get("name").getAsString(), text);
            }
        }
    }

    @BeforeEach
    void resetTracking() {
        WynnChat.resetChannelTracking();
    }

    private static Component fx(String name) {
        return Objects.requireNonNull(FIXTURES.get(name), "missing fixture " + name);
    }

    private static void assertNoDecorations(String s) {
        s.codePoints().forEach(cp -> {
            boolean pua = (cp >= 0xE000 && cp <= 0xF8FF) || (cp >= 0xFFFF && cp < 0xF0000);
            assertFalse(pua, "leftover private-use char U+" + Integer.toHexString(cp) + " in: " + s);
        });
        assertFalse(s.contains("§"), "leftover § code in: " + s);
        assertFalse(s.contains("\n"), "leftover line break in: " + s);
    }

    // --- clean text ---

    @Test
    void partyMessageIsCleanedAndWrappedLinesAreJoined() {
        String clean = WynnChat.clean(fx("party_first"));
        assertTrue(clean.startsWith("Player1: hello people this is a test message to visualize how it looks when"), clean);
        assertNoDecorations(clean);
    }

    @Test
    void shortContinuationMessage() {
        assertEquals("Player1: 3", WynnChat.clean(fx("party_continuation_short")));
    }

    @Test
    void guildRankPillIsRemoved() {
        assertEquals("Player1: :obamasphere:", WynnChat.clean(fx("guild_with_rank_pill")));
    }

    @Test
    void itemShareCodeIsKept() {
        String clean = WynnChat.clean(fx("guild_item_share"));
        assertTrue(clean.startsWith("Player2: "), clean);
        assertTrue(clean.codePoints().anyMatch(cp -> cp >= 0xF0000), "encoded item share should survive: " + clean);
    }

    @Test
    void npcAndSystemNotices() {
        assertEquals("Emerald Merchant: I'm afraid you cannot afford that item.", WynnChat.clean(fx("npc_first")));
        assertEquals("There's nothing to stash!", WynnChat.clean(fx("info_nothing_to_stash")));
        assertEquals("Player4 has logged into server EU21 as a Skyseer", WynnChat.clean(fx("server_login_notice")));
    }

    @Test
    void legacySectionCodesAreStripped() {
        assertEquals("[⬤] Devitalize has been refreshed!", WynnChat.clean(fx("ability_refreshed_legacy_codes")));
    }

    @Test
    void looseIconOutsideCustomFontIsStripped() {
        assertEquals("Player5 has just logged in!", WynnChat.clean(fx("friend_login_icon")));
    }

    @Test
    void welcomeBannerIsRecognisable() {
        String clean = WynnChat.clean(fx("welcome_banner"));
        assertTrue(clean.startsWith("Welcome to Wynncraft!"), clean);
        assertNoDecorations(clean);
    }

    @Test
    void sameMessageWithDifferentBadgesCleansIdentically() {
        // First NPC line has the full badge, the repeat has the continuation badge; stacking compares clean text.
        assertNotEquals(fx("npc_first").getString(), fx("npc_continuation").getString());
        assertEquals(WynnChat.clean(fx("npc_first")), WynnChat.clean(fx("npc_continuation")));
    }

    @Test
    void duplicateCounterAndTimestampAreIgnored() {
        Component stacked = Component.empty().append(fx("party_continuation_short")).append(Component.nullToEmpty(" §7(4)"));
        assertEquals("Player1: 3", WynnChat.clean(stacked));
        Component timestamped = Component.empty().append(Component.nullToEmpty("§8[§712:34§8]§r ")).append(fx("party_continuation_short"));
        assertEquals("Player1: 3", WynnChat.clean(timestamped));
    }

    // --- channels ---

    @Test
    void badgesMapToChannels() {
        assertEquals(MessageType.PARTY, Utils.getMessageType(fx("party_first")));
        assertEquals(MessageType.PARTY, Utils.getMessageType(fx("party_system_created")));
        assertEquals(MessageType.GUILD, Utils.getMessageType(fx("guild_with_rank_pill")));
        assertEquals(MessageType.NPC, Utils.getMessageType(fx("npc_first")));
        assertEquals(MessageType.NPC, Utils.getMessageType(fx("npc_trade_market_prompt")));
        assertEquals(MessageType.GAME_MESSAGE, Utils.getMessageType(fx("server_login_notice")));
    }

    @Test
    void continuationInheritsPreviousChannel() {
        WynnChat.onNewMessage(fx("party_system_created"));
        assertEquals(MessageType.PARTY, Utils.getMessageType(fx("party_continuation_wrapped")));

        WynnChat.onNewMessage(fx("npc_first"));
        assertEquals(MessageType.NPC, Utils.getMessageType(fx("npc_continuation")));

        // Messages without a badge don't break the run.
        WynnChat.onNewMessage(fx("server_login_notice"));
        assertEquals(MessageType.NPC, Utils.getMessageType(fx("npc_continuation")));
    }

    @Test
    void guildBankContinuationWithYellowItemStaysGuild() {
        // The deposit line is a continuation whose item name is yellow; the old colour guess called it party chat.
        WynnChat.onNewMessage(fx("guild_bank_withdraw"));
        assertEquals(MessageType.GUILD, Utils.getMessageType(fx("guild_bank_withdraw")));
        assertEquals(MessageType.GUILD, Utils.getMessageType(fx("guild_bank_deposit")));
    }

    @Test
    void guildBankMessagesAreRecognisedForTheFilter() {
        WynnChat.onNewMessage(fx("guild_bank_withdraw"));
        assertTrue(FilterMessages.isGuildBankMessage(fx("guild_bank_withdraw")));
        assertTrue(FilterMessages.isGuildBankMessage(fx("guild_bank_deposit")));
        assertEquals("Player1 deposited 1x Vaward to the Guild Bank (Everyone)", WynnChat.clean(fx("guild_bank_deposit")));
        // Ordinary guild chat is never filtered, even when it mentions the bank.
        assertFalse(FilterMessages.isGuildBankMessage(fx("guild_with_rank_pill")));
        Component typed = Component.empty().append(Component.literal("\uDAFF\uDFFC\uE006\uDAFF\uDFFF\uE002\uDAFF\uDFFE")
                        .withStyle(st -> st.withFont(new net.minecraft.network.chat.FontDescription.Resource(net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", "chat/prefix")))))
                .append(Component.nullToEmpty(" Player1: deposited 1x Vaward to the Guild Bank"));
        assertEquals(MessageType.GUILD, Utils.getMessageType(typed));
        assertFalse(FilterMessages.isGuildBankMessage(typed));
    }

    @Test
    void continuationWithoutHistoryFallsBackToColour() {
        // Party chat is yellow; with no previous badge the old colour heuristic still applies.
        assertEquals(MessageType.PARTY, Utils.getMessageType(fx("party_continuation_short")));
    }
}
