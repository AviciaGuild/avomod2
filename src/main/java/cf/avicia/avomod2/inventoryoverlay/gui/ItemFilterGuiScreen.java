package cf.avicia.avomod2.inventoryoverlay.gui;

import cf.avicia.avomod2.inventoryoverlay.util.Comparator;
import cf.avicia.avomod2.inventoryoverlay.util.Filter;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import java.util.ArrayList;
import java.util.List;

public class ItemFilterGuiScreen extends Screen {
    private final int labelMenuHeight = 30;
    private Screen previousScreen;
    private boolean itemFilterGuiPreviouslyOpened;

    private RegularButtonWidget backButton;
    private Button addFilterButton;
    private final ArrayList<DropdownWidget> filterListOption;
    private final ArrayList<DropdownWidget> filterListValue;
    private final ArrayList<Button> filterListComparator;
    private final ArrayList<EditBox> filterListConstant;
    private final ArrayList<RegularButtonWidget> filterListDelete;

    private final ArrayList<Filter> itemFilters = new ArrayList<>();
    public int levelMin = 0;
    public int levelMax = 130;

    private int removeIndex = -1;


    public ItemFilterGuiScreen() {
        super(Component.empty());

        filterListOption = new ArrayList<>();
        filterListValue = new ArrayList<>();
        filterListComparator = new ArrayList<>();
        filterListConstant = new ArrayList<>();
        filterListDelete = new ArrayList<>();
    }

    public void open(Screen previousScreen) {
        this.previousScreen = previousScreen;
        Minecraft.getInstance().gui.setScreen(this);
        postInit();
    }

    public void postInit() {
        backButton = new RegularButtonWidget(5, 5, 30, 20, Component.literal("Back"), Component.nullToEmpty("Go Back"), (button) -> onClose());
        NumberTextFieldWidget levelMinField = new NumberTextFieldWidget(font, 115, 5, 30, 20, levelMin, integer -> levelMin = integer);
        levelMinField.setTooltip(Tooltip.create(Component.nullToEmpty("Minimum")));
        NumberTextFieldWidget levelMaxField = new NumberTextFieldWidget(font, 155, 5, 30, 20, levelMax, integer -> levelMax = integer);
        levelMaxField.setTooltip(Tooltip.create(Component.nullToEmpty("Maximum")));
        Screens.getWidgets(this).add(levelMinField);
        Screens.getWidgets(this).add(levelMaxField);
        addFilterButton = Button.builder(Component.literal("Add New Filter"), (button) -> {
            int index = filterListOption.size();

            Filter filter = new Filter();
            itemFilters.add(filter);

            Button comparator = Button.builder(Component.literal("Matches"), b -> {
                filter.incrementComparator();
                b.setMessage(Component.literal(
                        switch (filter.comparator) {
                            case Comparator.EXISTS: yield "Matches";
                            case Comparator.NOT_EXISTS: yield "Excludes";
                            case Comparator.GTE: yield ">=";
                            case Comparator.GT: yield ">";
                            case Comparator.EQUALS: yield "=";
                            case Comparator.LTE: yield "<=";
                            case Comparator.LT: yield "<";
                        }
                ));

            }).pos(380, labelMenuHeight + 5 + index * 25).size(60, 20).tooltip(Tooltip.create(Component.literal("Click to cycle"))).build();

            DropdownWidget valueWidget = new DropdownWidget(font, 125, labelMenuHeight + 7 + index * 25, 250, Component.literal(""), "", List.of(), (v) -> {
                filter.value = v;
            });
            EditBox constant = new EditBox(font, 445, labelMenuHeight + 8 + index * 25, 50, 20, Component.literal(""));
            constant.setValue("0");
            constant.setTooltip(Tooltip.create(Component.nullToEmpty("Compared to the raw value")));
            constant.setResponder(c -> {
                try {
                    filter.constant = Integer.parseInt(c);
                } catch (Exception ignored) {}
            });
            DropdownWidget options = new DropdownWidget(font, 30, labelMenuHeight + 7 + index * 25, 90, Component.literal(""), "Select Sort Type", ItemsDataHandler.possibleFilters.keySet().stream().toList(), (v) -> {
                filter.setOption(v);
                valueWidget.setChoices(ItemsDataHandler.possibleFilters.get(v).stream().toList());
                valueWidget.setDefaultText("Select " + v);
                comparator.setMessage(Component.literal("Matches"));

            });
            RegularButtonWidget delete = new RegularButtonWidget(5, labelMenuHeight + 5 + index * 25, 20, 20, Component.literal("D"), Component.nullToEmpty("Delete"), b -> removeIndex = filterListOption.indexOf(options));

            filterListOption.add(options);
            filterListValue.add(valueWidget);
            filterListComparator.add(comparator);
            filterListConstant.add(constant);
            filterListDelete.add(delete);

            updateFilterListPositions();
        }).pos(5, labelMenuHeight + 5 + filterListOption.size() * 25).size(80, 20).build();
        itemFilterGuiPreviouslyOpened = true;
    }

    public void clearFilters() {
        filterListOption.clear();
        filterListValue.clear();
        filterListComparator.clear();
        filterListConstant.clear();
        filterListDelete.clear();
        itemFilters.clear();
        levelMin = 0;
        levelMax = 130;

        updateFilterListPositions();
    }

    private void updateFilterListPositions() {
        if (itemFilterGuiPreviouslyOpened) {
            addFilterButton.setY(labelMenuHeight + 5 + filterListOption.size() * 25);

            filterListOption.forEach(i -> i.setY(labelMenuHeight + 8 + filterListOption.indexOf(i) * 25));
            filterListValue.forEach(i -> i.setY(labelMenuHeight + 8 + filterListValue.indexOf(i) * 25));
            filterListComparator.forEach(i -> i.setY(labelMenuHeight + 5 + filterListComparator.indexOf(i) * 25));
            filterListConstant.forEach(i -> i.setY(labelMenuHeight + 5 + filterListConstant.indexOf(i) * 25));
            filterListDelete.forEach(i -> i.setY(labelMenuHeight + 5 + filterListDelete.indexOf(i) * 25));
            //filterListDuplicate.forEach(i -> i.y = labelMenuHeight + 5 + filterListDuplicate.indexOf(i) * 25);
        }
    }

    public ArrayList<Filter> getItemFilters() {
        return itemFilters;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractRenderState(context);
//        this.extractBackground(context);

        // draw filter buttons and stuff
        boolean anyOpen = false;
        for (DropdownWidget o : filterListOption) if (o.willClick(mouseX, mouseY)) anyOpen = true;
        if (anyOpen) {
            addFilterButton.extractRenderState(context); // funny band-aid fix for rendering white outline while in dropdown menu
        } else {
            addFilterButton.extractRenderState(context);
        }

        for (DropdownWidget o : filterListOption) {
            o.renderMain(context, mouseX, mouseY, delta);
        }
        for (DropdownWidget v : filterListValue) {
            if (!filterListOption.get(filterListValue.indexOf(v)).getLastChoice().isEmpty())
                v.renderMain(context, mouseX, mouseY, delta);
        }
        for (EditBox c : filterListConstant) {
            if ((filterListOption.get(filterListConstant.indexOf(c)).getLastChoice().equals("identification") || filterListOption.get(filterListConstant.indexOf(c)).getLastChoice().equals("base")) && !(itemFilters.get(filterListConstant.indexOf(c)).comparator.ordinal() <= Comparator.NOT_EXISTS.ordinal()))
                c.extractRenderState(context);
        }
        for (Button c : filterListComparator) {
            if (!filterListOption.get(filterListComparator.indexOf(c)).getLastChoice().isEmpty())
                c.extractRenderState(context);
        }
        filterListDelete.forEach(i -> i.extractRenderState(context));
        //filterListDuplicate.forEach(i -> i.extractRenderState(context));

        for (DropdownWidget o : filterListOption) {
            o.renderDropdown(context, mouseX, mouseY, delta);
        }
        for (DropdownWidget v : filterListValue) {
            if (!filterListOption.get(filterListValue.indexOf(v)).getLastChoice().isEmpty())
                v.renderDropdown(context, mouseX, mouseY, delta);
        }

        // draw the label at the top
        context.pose().pushMatrix();
//        context.getMatrices().translate(0, 0, 110);
//        context.fill(0, 0, width, labelMenuHeight, 0xFF555555);
        context.horizontalLine(0, width, labelMenuHeight, 0xFFFFFFFF);
        context.centeredText(font, Component.literal("Item Filters").setStyle(Style.EMPTY.withBold(true)), width / 2, (labelMenuHeight - font.lineHeight) / 2, 0xFFFFAA00);
        context.text(font, Component.nullToEmpty("Level Range"), 50, (labelMenuHeight - font.lineHeight) / 2 + 1, 0xFFFFFFFF);
        context.text(font, Component.nullToEmpty("-"), 148, (labelMenuHeight - font.lineHeight) / 2 + 1, 0xFFFFFFFF);
        context.pose().popMatrix();

        // draw gui elements
        context.pose().pushMatrix();
//        context.getMatrices().translate(0, 0, 110);
        backButton.extractRenderState(context);
        context.pose().popMatrix();

//        super.extractRenderState(context);

    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        super.mouseClicked(click, doubled);

        backButton.mouseClicked(click, doubled);

        for (DropdownWidget o : filterListOption) {
            if (o.willClick(click.x(), click.y())) {
                o.mouseClicked(click, doubled);
                return false;
            }
            o.mouseClicked(click, doubled);
        }
        for (DropdownWidget v : filterListValue) {
            if (v.willClick(click.x(), click.y())) {
                if (!filterListOption.get(filterListValue.indexOf(v)).getLastChoice().isEmpty())
                    v.mouseClicked(click, doubled);
                return false;
            }
            if (!filterListOption.get(filterListValue.indexOf(v)).getLastChoice().isEmpty())
                v.mouseClicked(click, doubled);
        }
        for (Button c : filterListComparator) {
            if (!filterListOption.get(filterListComparator.indexOf(c)).getLastChoice().isEmpty())
                c.mouseClicked(click, doubled);
        }
        for (EditBox c : filterListConstant) {
            if ((filterListOption.get(filterListConstant.indexOf(c)).getLastChoice().equals("identification") || filterListOption.get(filterListConstant.indexOf(c)).getLastChoice().equals("base")) && !(itemFilters.get(filterListConstant.indexOf(c)).comparator.ordinal() <= Comparator.NOT_EXISTS.ordinal())) {
                c.setFocused(c.isMouseOver(click.x(), click.y()));
//                c.mouseClicked(click, doubled);
            }
        }
        filterListDelete.forEach(i -> i.mouseClicked(click, doubled));
        //filterListDuplicate.forEach(i -> i.mouseClicked(click, doubled));

        addFilterButton.mouseClicked(click, doubled);

        if (removeIndex != -1) {
            filterListOption.remove(removeIndex);
            filterListValue.remove(removeIndex);
            filterListComparator.remove(removeIndex);
            filterListConstant.remove(removeIndex);
            filterListDelete.remove(removeIndex);
            //filterListDuplicate.remove(removeIndex);
            itemFilters.remove(removeIndex);
            removeIndex = -1;

            updateFilterListPositions();
        }

        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent input) {
        super.charTyped(input);

        filterListOption.forEach(i -> i.charTyped(input));
        filterListValue.forEach(i -> i.charTyped(input));
        filterListConstant.forEach(i -> i.charTyped(input));

        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        super.keyPressed(input);

        filterListOption.forEach(i -> i.keyPressed(input));
        filterListValue.forEach(i -> i.keyPressed(input));
        filterListConstant.forEach(i -> i.keyPressed(input));

        return true;
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        filterListOption.forEach(i -> i.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount));
        filterListValue.forEach(i -> i.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount));

        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(previousScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
