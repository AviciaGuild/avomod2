package cf.avicia.avomod2.client.configs.locations;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.core.CustomFile;
import com.google.gson.JsonObject;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;

public class ResetLocationsButton extends Button {

    private final LocationsGui gui;

    public ResetLocationsButton(int x, int y, int widthIn, int heightIn, String buttonText, LocationsGui gui) {
        super(x, y, widthIn, heightIn, net.minecraft.network.chat.Component.nullToEmpty(buttonText), (widget) -> {}, DEFAULT_NARRATION);
        this.gui = gui;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        CustomFile locationsFile = new CustomFile(ConfigsHandler.getConfigPath("locations"));
        JsonObject locationsJson = locationsFile.readJson();

        for (Map.Entry<String, String> locationData : LocationsHandler.defaultLocations.entrySet()) {
            locationsJson.addProperty(locationData.getKey(), locationData.getValue());
        }

        locationsFile.writeJson(locationsJson);
        LocationsHandler.locations = locationsJson;
        gui.init();
    }

    @Override
    protected void renderContents(GuiGraphics context, int mouseX, int mouseY, float deltaTicks) {
        context.fill(getX(), getY(), getX() + width, getY() + 1, 0xFFFFFFFF);
        context.fill(getX() + width - 1, getY(), getX() + width, getY() + 20, 0xFFFFFFFF);
        context.fill(getX(), getY(), getX() + 1, getY() + 20, 0xFFFFFFFF);
        context.fill(getX(), getY() + 19, getX() + width, getY() + 20, 0xFFFFFFFF);

        this.renderScrollingStringOverContents(context.textRenderer(), this.getMessage(), 0);
    }
}
