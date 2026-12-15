package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.AvoMod2Client;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.Category.class)
public class KeyBindingLabelMixin {
    @Shadow
    @Final
    private Identifier id;

    @Inject(
            method = "label()Lnet/minecraft/network/chat/Component;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void getNewLabel(CallbackInfoReturnable<Component> cir) {
        try {
            if (id.equals(AvoMod2Client.avomodCategory.id())) {
                cir.setReturnValue(Component.nullToEmpty("Avomod"));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
