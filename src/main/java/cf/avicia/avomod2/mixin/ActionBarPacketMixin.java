package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellCostHud;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sees every action bar packet as Wynncraft sent it. Wynntils wraps the action bar handler further down
 * (ChatListener.handleOverlay) and can rewrite or cancel the message, so reading it from the HUD isn't reliable.
 * Injected after the packet is moved to the client thread.
 */
@Mixin(ClientPacketListener.class)
public class ActionBarPacketMixin {
    @Inject(method = "handleSystemChat", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundSystemChatPacket;overlay()Z"))
    private void onSystemChat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (!packet.overlay()) return;
        try {
            SpellCostHud.onActionBar(packet.content());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
