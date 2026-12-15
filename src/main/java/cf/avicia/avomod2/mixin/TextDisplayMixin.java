package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.eventhandlers.hudevents.SeasonRatingLeaderboardHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Changes a text display's text right before it is split into lines. The split result is cached until the text
 * changes, so this runs once per text update, not every frame.
 */
@Mixin(Display.TextDisplay.class)
public class TextDisplayMixin {
    @ModifyArg(method = "cacheDisplay",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Display$TextDisplay$LineSplitter;split(Lnet/minecraft/network/chat/Component;I)Lnet/minecraft/world/entity/Display$TextDisplay$CachedInfo;"),
            index = 0)
    private Component avomod$modifyText(Component text) {
        return SeasonRatingLeaderboardHelper.onTextDisplay(text);
    }
}
