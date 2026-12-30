package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.itemtally.ItemTally;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sees which menu the server opened and what it puts in it. At the end of the handlers, so on the game thread and after it happened. */
@Mixin(ClientPacketListener.class)
public class MenuOpenedMixin {
    @Inject(method = "handleOpenScreen", at = @At("TAIL"))
    private void onOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        try {
            ItemTally.onMenuOpened(packet.getContainerId(), packet.getTitle());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void onContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        try {
            ItemTally.onSlotSet(packet.getContainerId(), packet.getSlot());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
