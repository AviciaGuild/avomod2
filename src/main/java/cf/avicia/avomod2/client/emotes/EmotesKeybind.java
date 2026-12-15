package cf.avicia.avomod2.client.emotes;

import cf.avicia.avomod2.client.AvoMod2Client;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public class EmotesKeybind {
    private static boolean isHeld = false;
    public static KeyMapping keyBinding;
    public static void init() {
        keyBinding = new KeyMapping("Open emotes menu", InputConstants.KEY_V, AvoMod2Client.avomodCategory);
        KeyBindingRegistryImpl.registerKeyBinding(keyBinding);
    }

    public static void onTick() {
        if (keyBinding.isDown()) {
            if (!isHeld) {
                isHeld = true;
                AvoMod2Client.screenToRender = new EmotesGui(keyBinding);
            }
        } else if (!(Minecraft.getInstance().screen instanceof EmotesGui)) {
            isHeld = false;
        }
    }
}
