package cf.avicia.avomod2.inventoryoverlay.gui;

import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class NumberTextFieldWidget extends EditBox {
    Consumer<Integer> consumer;
    public NumberTextFieldWidget(Font textRenderer, int x, int y, int width, int height, int text, Consumer<Integer> consumer) {
        super(textRenderer, x, y, width, height, Component.nullToEmpty(String.valueOf(text)));
        setValue(String.valueOf(text));
        this.consumer = consumer;

        setResponder(s -> {
            try {
                consumer.accept(Integer.parseInt(s));
            } catch (Exception e) {
                consumer.accept(0);
            }
        });
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
//        context.getMatrices().pushMatrix();
//        context.getMatrices().translate(0f, 0f, 200f);
        super.extractWidgetRenderState(context);
//        context.getMatrices().popMatrix();
    }

    @Override
    public void insertText(String text) {
        if (text.isEmpty() || Pattern.matches("\\d+", text)) {
            super.insertText(text);
        }
    }
}
