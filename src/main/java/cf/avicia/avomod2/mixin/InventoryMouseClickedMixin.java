package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.InventoryMouseClickedCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class InventoryMouseClickedMixin<T extends AbstractContainerMenu> extends Screen implements MenuAccess<T> {
    @Shadow @Nullable protected abstract Slot getHoveredSlot(double x, double y);

    @Shadow public abstract T getMenu();

    protected InventoryMouseClickedMixin(Component title) {
        super(title);
    }

    @Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
            at = @At("HEAD"), cancellable = true)
    private void mouseClicked(MouseButtonEvent click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        try {
            InteractionResult result = InventoryMouseClickedCallback.EVENT.invoker().mouseClicked(click.x(), click.y(), click.button(), this.getHoveredSlot(click.x(), click.y()), this.getMenu());
            if (result == InteractionResult.FAIL) {
                cir.cancel();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}