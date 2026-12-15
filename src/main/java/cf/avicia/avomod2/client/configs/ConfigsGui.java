package cf.avicia.avomod2.client.configs;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import java.awt.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.List;

public class ConfigsGui extends Screen {
    public final int settingLineHeight = 27;
    public final int startingHeight = 85;
    public final int settingHeight = 23;
    public List<ConfigsCategory> categories = new ArrayList<>();
    // buttonList exists too, doesn't need to be created
//    public ArrayList<Element> buttonList = new ArrayList<>();
    public ArrayList<ConfigsTextField> textFieldsList = new ArrayList<>();
    public String selectedCategory, savedCategory;
    public Map<String, ArrayList<ConfigsSection>> totalSections = new HashMap<>();
    public int scrollSections; // the index of the first section to be displayed

    public EditBox searchTextField;
//    public boolean textFieldIsFocused = false;

    public GuiGraphicsExtractor drawContext;

    public ConfigsGui() {
        super(Component.nullToEmpty("AvoMod Configs"));
    }

//    private final TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;

    @Override
    public void extractRenderState(GuiGraphicsExtractor drawContext) {
        int mouseX = drawContext.mouseX();
        int mouseY = drawContext.mouseY();
        float delta = drawContext.partialTicks();
        this.drawContext = drawContext;
//        // Makes blur
//        this.extractBackground(drawContext);
        drawContext.pose().pushMatrix();
        drawContext.pose().scale(2.0F, 2.0F, drawContext.pose());
        drawContext.centeredText(font, "AvoMod Configs", this.width / 4, 10, 0x1B33CF);
        drawContext.pose().popMatrix();

        Screens.getWidgets(this).clear();

        this.textFieldsList = new ArrayList<>();

        if (searchTextField.getValue().length() > 0) {
            drawSections(drawContext, getSectionsBySearch());
        } else if (!selectedCategory.equals("All")) {
            drawSections(drawContext, totalSections.get(selectedCategory));
        }

        // Draw all text field inputs
        for (ConfigsTextField textField : this.textFieldsList) {
            addTextFieldToButtonList(textField);
        }

        addTextFieldToButtonList(searchTextField);
        if (searchTextField.getValue().length() == 0 && !searchTextField.isFocused()) {
            searchTextField.setSuggestion("Type here to search...");
        } else {
            searchTextField.setSuggestion("");
        }

        try {
            for (Renderable drawable : this.renderables) {
                drawable.extractRenderState(drawContext);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void drawSections(GuiGraphicsExtractor drawContext, ArrayList<ConfigsSection> sectionsList) {
        drawContext.verticalLine(this.width / 16 + 110, startingHeight - 10, this.height - 10, Color.WHITE.getRGB());
        ArrayList<ConfigsSection> sectionsToShow = new ArrayList<>(sectionsList.subList(scrollSections, Math.min(scrollSections + (this.height - startingHeight) / (settingLineHeight + settingHeight), sectionsList.size())));

        for (ConfigsSection configsSection : sectionsToShow) {
            int index = sectionsToShow.indexOf(configsSection);
            configsSection.drawSection(this, this.width / 16 + 118, startingHeight + (settingHeight + settingLineHeight + 3) * index);
        }

        if (sectionsToShow.size() == 0) {
            drawContext.text(font, Component.nullToEmpty("[No Settings Found]"), this.width / 16 + 118, startingHeight, new Color(127, 127, 127).getRGB());
        }

        if (sectionsToShow.size() < sectionsList.size()) { // if not all configs fit on screen
            double segmentHeight = (double) ((height / 16 * 15) - startingHeight) / sectionsList.size();
            drawContext.verticalLine(this.width / 16 * 15 + 5, startingHeight, height / 16 * 15, Color.DARK_GRAY.getRGB());
            drawContext.verticalLine(this.width / 16 * 15 + 5, startingHeight + (int) (segmentHeight * scrollSections), startingHeight + (int) (segmentHeight * (scrollSections + sectionsToShow.size())), new Color(32, 110, 225).getRGB());
        }

        addCategories(categories);
    }

    // sets the selected category
    public void setCategory(String title) {
        scrollSections = 0;
        Screens.getWidgets(this).clear();
        this.textFieldsList = new ArrayList<>();
        addCategories(categories);
        if (title == null) {
            for (ConfigsCategory category : categories) {
                category.enabled = false;
            }
            return;
        }

        if (title.equals("All")) {
            savedCategory = selectedCategory;
        }
        selectedCategory = title;

        for (ConfigsCategory category : categories) {
            category.enabled = category.title.equals(title);
        }
    }

    @Override
    public void init() {
        super.init();
        scrollSections = 0;
        this.totalSections = new HashMap<>();
        this.categories = new ArrayList<>();
        selectedCategory = "";

        for (Config config : ConfigsHandler.configsArray) {
            this.addSection(config);
        }

        setCategory(categories.get(0).title);
        searchTextField = new SearchTextField(font, width / 16, startingHeight - settingHeight - 10, 200, 17, this);
    }

    @Override
    public void resize(int width, int height) {
        String oldCategory = selectedCategory;

        if (oldCategory.equals("All")) {
            oldCategory = savedCategory;
        }

        super.resize(width, height);
        this.init();
        setCategory(oldCategory);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {

        if (verticalAmount != 0) {
            try {
                this.scroll((int) verticalAmount, (int) mouseX);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    public ArrayList<ConfigsSection> getSectionsBySearch() {
        return getSectionsBySearch(selectedCategory);
    }

    public ArrayList<ConfigsSection> getSectionsBySearch(String category) {
        String search = searchTextField.getValue();
        ArrayList<ConfigsSection> returnSections = new ArrayList<>();

        ArrayList<ConfigsSection> allSections = new ArrayList<>();
        if (category.equals("All")) {
            for (String key : totalSections.keySet()) allSections.addAll(totalSections.get(key));
        } else {
            allSections = totalSections.get(category);
        }

        for (ConfigsSection section : allSections) {
            if (section.title.toLowerCase().contains(search.toLowerCase())) returnSections.add(section);
        }

        return returnSections;
    }

    @Override
    public boolean keyPressed(KeyEvent keyInput) {

        if (searchTextField.isFocused()) {
            scrollSections = 0;
        }
        searchTextField.keyPressed(keyInput);


        if (keyInput.input() == InputConstants.KEY_TAB) {
            if (keyInput.hasShiftDown()) {
                previousCategory();
            } else {
                nextCategory();
            }
        }
        return super.keyPressed(keyInput);
    }

    public void addButton(ConfigsButton button) {
        if (!Screens.getWidgets(this).contains(button)) {
            Screens.getWidgets(this).add(button);
        }
    }

    public void addCategories(List<ConfigsCategory> categories) {
        for (ConfigsCategory category : categories)
            if (!Screens.getWidgets(this).contains(category)) {
                Screens.getWidgets(this).add(category);
            }
    }

    public void addTextField(ConfigsTextField textField) {
        textFieldsList.add(textField);
    }

    public void addTextFieldToButtonList(EditBox textField) {
        if (!Screens.getWidgets(this).contains(textField)) {
            Screens.getWidgets(this).add(textField);
        }
    }


    private void nextCategory() {
        int currentIndex = categories.stream().map(e -> e.title).toList().indexOf(selectedCategory);
        if (currentIndex == categories.size() - 1) {
            setCategory(categories.get(0).title);
        } else {
            setCategory(categories.get(currentIndex + 1).title);
        }
    }

    private void previousCategory() {
        int currentIndex = categories.stream().map(e -> e.title).toList().indexOf(selectedCategory);
        if (currentIndex == 0) {
            setCategory(categories.get(categories.size() - 1).title);
        } else {
            setCategory(categories.get(currentIndex - 1).title);
        }
    }

    @Override
    public void onClose() {
        for (ConfigsTextField textField : this.textFieldsList) {
            if (Pattern.matches(textField.finalValidation, textField.getValue())) {
                textField.configsSection.updateConfigs(textField.getValue());
            }
        }

        super.onClose();
    }

    public void scroll(int amount, int mouseX) {
        if (mouseX < this.width / 16 + 100) return;
        int configHeight = settingLineHeight + settingHeight;
        int settingsOnScreen = (this.height - startingHeight) / configHeight;

        // no need to scroll if every setting fits on screen
        if (searchTextField.getValue().length() > 0) {
            if (settingsOnScreen > getSectionsBySearch().size()) return;
        } else {
            if (settingsOnScreen > totalSections.get(selectedCategory).size()) return;
        }

        scrollSections -= amount;
        if (scrollSections < 0) scrollSections = 0;
        if (searchTextField.getValue().length() > 0) {
            if (scrollSections > getSectionsBySearch().size() - settingsOnScreen)
                scrollSections = getSectionsBySearch().size() - settingsOnScreen;
        } else {
            if (scrollSections > totalSections.get(selectedCategory).size() - settingsOnScreen)
                scrollSections = totalSections.get(selectedCategory).size() - settingsOnScreen;
        }

        Screens.getWidgets(this).clear();
        this.textFieldsList = new ArrayList<>();
        addCategories(categories);


        ArrayList<ConfigsSection> sectionList;
        if (searchTextField.getValue().length() > 0) {
            sectionList = getSectionsBySearch();
        } else {
            sectionList = new ArrayList<>(totalSections.get(selectedCategory).subList(scrollSections, Math.min(scrollSections + (this.height - startingHeight) / (settingLineHeight + settingHeight), totalSections.get(selectedCategory).size())));
        }

        sectionList.forEach((ConfigsSection configsSection) -> {
            int configPlacement = sectionList.indexOf(configsSection);
            if (configsSection.button != null) {
                configsSection.button.setY(configPlacement * settingLineHeight + startingHeight - 4 + (settingHeight * (configPlacement + 1)));
                addButton(configsSection.button);
            }


            if (configsSection.textField != null) {
                configsSection.textField.setY(configPlacement * settingLineHeight + startingHeight + 2 + (settingHeight * (configPlacement + 1)));
                this.textFieldsList.add(configsSection.textField);
            }
        });
    }

    public void addSection(Config config) {
        String configValue = ConfigsHandler.getConfig(config.configsKey);
        if (!configValue.equals("")) {
            config.defaultValue = configValue;
        }

        ConfigsSection sectionToAdd;

        int configPlacement = 0;
        if (totalSections.get(config.configsCategory) != null) {
            configPlacement = totalSections.get(config.configsCategory).size();
        }
        if (config instanceof ConfigToggle) {
            String[] choices = ((ConfigToggle) config).choices;
            if (config.defaultValue.equals("Edit")) {
                choices = new String[]{"Edit"};
            }
            int width = Stream.of(choices).mapToInt(font::width).max().getAsInt() + 10;

            ConfigsButton configButton = new ConfigsButton(this.width / 16 + 121, configPlacement * settingLineHeight + startingHeight - 4 + (settingHeight * (configPlacement + 1)), width, choices, config.defaultValue);
            sectionToAdd = new ConfigsSection(config.configsCategory, config.sectionText, configButton, config.configsKey);
        } else {
            ConfigsTextField textField = new ConfigsTextField(((ConfigInput) config).allowedInputs, ((ConfigInput) config).finalValidation, font, this.width / 16 + 122, configPlacement * settingLineHeight + startingHeight - 2 + (settingHeight * (configPlacement + 1)), this.width / 4, 16);
            textField.setValue(config.defaultValue);
            if (((ConfigInput) config).maxLength != 0) {
                textField.setMaxLength(((ConfigInput) config).maxLength);
            }

            sectionToAdd = new ConfigsSection(config.configsCategory, config.sectionText, textField, config.configsKey);
        }

        // add the ConfigsSection to the configs map
        if (totalSections.containsKey(config.configsCategory)) {
            ArrayList<ConfigsSection> s = totalSections.get(config.configsCategory);
            s.add(sectionToAdd);
            totalSections.put(config.configsCategory, s);
        } else {
            totalSections.put(config.configsCategory, new ArrayList<>(Collections.singletonList(sectionToAdd)));
        }

        // make sure all categories that a config can be in are present in categories
        boolean containsCategory = false;
        for (ConfigsCategory category : categories) {
            if (category.title.equals(config.configsCategory)) {
                containsCategory = true;
                break;
            }
        }
        if (!containsCategory) {
            categories.add(new ConfigsCategory(this.width / 16, startingHeight + categories.size() * settingLineHeight, config.configsCategory, this));
        }
    }
}
