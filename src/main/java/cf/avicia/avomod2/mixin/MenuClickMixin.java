package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.itemtally.ItemTally;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sees clicks in menus as they are sent, whichever screen or mod made them. Never changes them. */
@Mixin(ClientCommonPacketListenerImpl.class)
public class MenuClickMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void onSend(Packet<?> packet, CallbackInfo ci) {
        if (!(packet instanceof ServerboundContainerClickPacket click) || !Minecraft.getInstance().isSameThread()) return;
        try {
            ItemTally.onClickSent(click.containerId(), click.slotNum(), click.buttonNum());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
