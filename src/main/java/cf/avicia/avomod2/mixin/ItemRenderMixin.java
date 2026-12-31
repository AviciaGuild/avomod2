package cf.avicia.avomod2.mixin;

import cf.avicia.avomod2.client.customevents.RenderItemCallback;
import cf.avicia.avomod2.itemtally.ClassIcons;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public class ItemRenderMixin {
    @Inject(method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V"
            , at = @At("HEAD"))
    private void renderItem(LivingEntity entity, Level world, ItemStack stack, int x, int y, int seed, CallbackInfo ci) {
        try {
            RenderItemCallback.EVENT.invoker().onRenderItem(stack);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Inject(method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V"
            , at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForTopItem(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/ItemOwner;I)V", shift = At.Shift.AFTER))
    private void itemResolved(LivingEntity entity, Level world, ItemStack stack, int x, int y, int seed, CallbackInfo ci, @Local TrackingItemStackRenderState state) {
        try {
            ClassIcons.onItemResolved(stack, state);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
