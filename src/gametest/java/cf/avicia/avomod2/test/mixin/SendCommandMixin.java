package cf.avicia.avomod2.test.mixin;

import cf.avicia.avomod2.test.WynntilsChatTabsGameTest;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records commands the client sends, to check that one click sends one command. */
@Mixin(ClientPacketListener.class)
public class SendCommandMixin {
    @Inject(method = "sendCommand", at = @At("HEAD"))
    private void record(String command, CallbackInfo ci) {
        WynntilsChatTabsGameTest.sentCommands.add(command);
    }
}
