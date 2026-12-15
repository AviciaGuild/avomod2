package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.testutil.Fixtures;
import cf.avicia.avomod2.utils.WynnChat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import net.minecraft.network.chat.Component;

import static org.junit.jupiter.api.Assertions.*;

/** Bomb bell messages as Wynncraft sent them in December 2026. */
class BombBellTrackerTest {
    private static Map<String, Component> chat;

    @BeforeAll
    static void load() {
        chat = Fixtures.load("/chat/wynncraft-chat-2026-12.jsonl");
    }

    @BeforeEach
    void reset() {
        WynnChat.resetChannelTracking();
    }

    @Test
    void realBombBellIsParsed() {
        BombBellTracker.BombData bomb = BombBellTracker.parse(chat.get("bomb_bell_profession_speed"));
        assertNotNull(bomb);
        assertEquals("NA22", bomb.getWorld());
        assertEquals("Profession Speed", bomb.getBombType().getBombName());
    }

    @Test
    void otherMessagesAreNotBombs() {
        for (String name : new String[]{"party_first", "guild_with_rank_pill", "server_login_notice", "guild_bank_withdraw"}) {
            assertNull(BombBellTracker.parse(chat.get(name)), name);
        }
    }

    @Test
    void bombTextTypedInGuildChatIsNotABomb() {
        // A guild message that happens to contain the bomb sentence must not be tracked.
        Component typed = Component.empty().append(chat.get("guild_with_rank_pill")).append(Component.nullToEmpty(" Player1 has thrown a Loot Bomb on EU1"));
        assertNull(BombBellTracker.parse(typed));
    }
}
