package cf.avicia.avomod2.client.configs.locations;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.client.configs.ConfigsGui;
import cf.avicia.avomod2.client.eventhandlers.hudevents.*;
import cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu.AttackTimerMenu;
import cf.avicia.avomod2.client.locationselements.ElementGroup;
import cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer;
import cf.avicia.avomod2.inventoryoverlay.gui.RegularButtonWidget;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public class LocationsGui extends Screen {
    private static boolean isOpen = false;
    private List<ElementGroup> items;


    public LocationsGui() {
        super(Component.nullToEmpty("AvoMod Locations"));

    }

    public static boolean isOpen() {
        return isOpen;
    }

    @Override
    public void init() {
        super.init();
        items = List.of(
                WarTracker.getElementsToDraw(),
                Objects.requireNonNull(AttackTimerMenu.getElementsToDraw(Arrays.asList("13:47 Otherwordly Monolith", "5:23 Detlas", "9:52 Guild Hall"), true)),
//                TabStatusDisplay.getElementsToDraw(Arrays.asList("Stealth Attack (00:01) x1", "90% Damage Bonus (00:04) x1")),
                WarDPS.getElementsToDraw(224, 12523563, 24400, 36000),
                BombBellTracker.getElementsToDraw(BombBellTracker.getSampleData()),
                WorldInfoOnTab.getElementsToDraw(),
                TerritoryOutlineRenderer.getElementsToDraw("Detlas"),
                cf.avicia.avomod2.client.renderer.totem.TotemPreview.getElementsToDraw(cf.avicia.avomod2.client.renderer.totem.TotemPreview.sampleLines()),
                cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.getElementsToDraw("§fNext: §bScared Eye §7· §e230m §f↗"),
                cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellCostHud.getElementsToDraw(
                        cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellCostHud.sampleState()),
                cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick.ResourceTickHud.getElementsToDraw(
                        cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick.ResourceTickHud.sampleText())
        );
        Screens.getWidgets(this).add(new ResetLocationsButton( this.width / 2 - 50, this.height - 30, 100, 20, "Reset to Defaults", this));
        Screens.getWidgets(this).add(new RegularButtonWidget(10, 10, 50, 20, Component.nullToEmpty("Configs"), button -> AvoMod2Client.screenToRender = new ConfigsGui()));
        isOpen = true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor drawContext) {
        int mouseX = drawContext.mouseX();
        int mouseY = drawContext.mouseY();
        float delta = drawContext.partialTicks();
//        // Makes blur
//        this.extractBackground(drawContext);
        drawContext.pose().pushMatrix();
        drawContext.pose().scale(2.0F, 2.0F, drawContext.pose());
        drawContext.centeredText(font, "AvoMod Locations", this.width / 4, 10, 0x1B33CF);
        drawContext.pose().popMatrix();

        if (items != null) {
            items.forEach(eg -> eg.drawGuiElement(drawContext));
        }
        for (Renderable drawable : this.renderables) {
            drawable.extractRenderState(drawContext);
        }
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
    }


    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        items.forEach(e -> e.pickup((int) click.x(), (int) click.y()));

        return super.mouseClicked(click, doubled);
    }


    @Override
    public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        items.forEach(e -> e.move((int) click.x(), (int) click.y()));

        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        items.forEach(e -> e.release((int) click.x(), (int) click.y()));

        return super.mouseReleased(click);
    }

    @Override
    public void onClose() {
        if (items != null) {
            items.forEach(ElementGroup::save);
        }
        isOpen = false;
        super.onClose();
    }
}
