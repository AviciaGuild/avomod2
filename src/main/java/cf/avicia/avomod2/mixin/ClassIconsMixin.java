package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.itemtally.ClassIcons;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws on top of the items of a menu, but below its tooltips. */
@Mixin(AbstractContainerScreen.class)
public class ClassIconsMixin {
    @Inject(method = "extractSlots", at = @At("HEAD"))
    private void beforeSlots(GuiGraphicsExtractor context, CallbackInfo ci) {
        try {
            ClassIcons.beforeSlots((AbstractContainerScreen<?>) (Object) this);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Inject(method = "extractSlots", at = @At("TAIL"))
    private void afterSlots(GuiGraphicsExtractor context, CallbackInfo ci) {
        try {
            ClassIcons.afterSlots((AbstractContainerScreen<?>) (Object) this, context);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
