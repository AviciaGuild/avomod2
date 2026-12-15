package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.testutil.Fixtures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

import static org.junit.jupiter.api.Assertions.*;

/** Nicknamed players in real Wynncraft chat (December 2026); the hover says "X's real name is Y". */
class ShowRealNameTest {
    private static Map<String, Component> chat;

    @BeforeAll
    static void load() {
        chat = Fixtures.load("/chat/wynncraft-chat-2026-12.jsonl");
    }

    @Test
    void readsRealNameFromHover() {
        assertEquals("RealName5", ShowRealName.getRealName(chat.get("friend_login_icon")));
        assertEquals("RealName2", ShowRealName.getRealName(chat.get("guild_item_share")));
        assertNull(ShowRealName.getRealName(chat.get("party_first")));
    }

    @Test
    void addsRealNameAfterNickname() {
        String shown = ShowRealName.addRealName(chat.get("friend_login_icon")).getString();
        assertTrue(shown.contains("Player5§c(RealName5)§f"), shown);
        assertTrue(shown.endsWith("has just logged in!"), shown);
    }

    @Test
    void addingTwiceDoesNotDuplicate() {
        Component once = ShowRealName.addRealName(chat.get("friend_login_icon"));
        String twice = ShowRealName.addRealName(once).getString();
        assertEquals(1, twice.split("RealName5", -1).length - 1, twice);
    }

    @Test
    void messagesWithoutNicknamesAreUntouched() {
        Component party = chat.get("party_first");
        assertSame(party, ShowRealName.addRealName(party));
    }

    @Test
    void customFontsSurvive() {
        // The guild rank pill is drawn in a custom font; rebuilding the message must keep it.
        Component result = ShowRealName.addRealName(chat.get("guild_item_share"));
        boolean pillKept = result.visitUnbounded((style, s) -> style.getFont() instanceof FontDescription.Resource f
                && f.id().toString().equals("minecraft:banner/pill") ? Optional.of(true) : Optional.<Boolean>empty(), Style.EMPTY).orElse(false);
        assertTrue(pillKept);
        assertTrue(result.getString().contains("(RealName2)"), result.getString());
    }

    @Test
    void keepsTheChatTimestamp() {
        // The timestamp hook runs first: the timestamp is the top-level text and the message its child. Rebuilding
        // the message used to drop that top-level text, so nicknamed players' messages had no timestamp (2026-12-06).
        Component stamped = Component.nullToEmpty("§8[§710:17:08§8]§f ");
        stamped.getSiblings().add(chat.get("friend_login_icon"));
        String shown = ShowRealName.addRealName(stamped).getString();
        assertTrue(shown.startsWith("§8[§710:17:08§8]§f "), shown);
        assertTrue(shown.contains("(RealName5)"), shown);
    }
}
