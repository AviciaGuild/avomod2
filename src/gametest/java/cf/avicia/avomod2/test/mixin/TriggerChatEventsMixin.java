package cf.avicia.avomod2.test.mixin;

import cf.avicia.avomod2.client.eventhandlers.chatevents.TriggerChatEvents;
import cf.avicia.avomod2.test.WynntilsChatTabsGameTest;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts how many times avomod's chat features run, to catch a message being processed more than once. */
@Mixin(value = TriggerChatEvents.class, remap = false)
public class TriggerChatEventsMixin {
    @Inject(method = "onMessage", at = @At("HEAD"))
    private static void count(Component message, CallbackInfoReturnable<Component> cir) {
        WynntilsChatTabsGameTest.featureRuns++;
    }
}
