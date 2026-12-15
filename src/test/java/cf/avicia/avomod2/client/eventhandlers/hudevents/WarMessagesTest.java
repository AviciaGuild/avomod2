package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.testutil.Fixtures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import net.minecraft.network.chat.Component;

import static org.junit.jupiter.api.Assertions.*;

class WarMessagesTest {
    private static Map<String, Component> chat;

    @BeforeAll
    static void load() {
        chat = Fixtures.load("/chat/wynncraft-chat-2026-12.jsonl");
    }

    @Test
    void detectsWarCountdownWithBadgePrefix() {
        assertTrue(WarMessages.isWarCountdown(chat.get("war_battle_starts_in_25s")));
    }

    @Test
    void detectsLegacyTextPrefix() {
        assertTrue(WarMessages.isWarCountdown(Component.literal("§c[WAR] The war battle will start in 25 seconds.")));
    }

    @Test
    void ignoresOtherWarMessages() {
        assertFalse(WarMessages.isWarCountdown(chat.get("war_lost")));
        assertFalse(WarMessages.isWarCountdown(chat.get("bomb_bell_profession_speed")));
    }
}
