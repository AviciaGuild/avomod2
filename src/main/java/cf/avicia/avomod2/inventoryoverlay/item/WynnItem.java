package cf.avicia.avomod2.inventoryoverlay.item;

import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class WynnItem {
    public String name;
    public String internalName;
    public String type;
    public Icon icon;
    public boolean allowCraftsman;

    // Type-dependent attributes
    public String subType;
    public String armourMaterial;
    public String armourColor;
    public String attackSpeed;
    public Integer averageDps;
    public Integer gatheringSpeed;
    public String tier;

    public ConsumableOnlyIDs consumableOnlyIDs;
    public ItemOnlyIDs itemOnlyIDs;
    public IngredientPositionModifiers ingredientPositionModifiers;
    public Map<String, Integer> chances; // For materials

    public Map<String, Identification> base;
    public Map<String, Identification> identifications;
    public Requirements requirements;
    public Map<String, String> majorIds;

    public String emblem;
    public List<String> elements;

    public Integer powderSlots;
    public String lore;

    public String restrictions;
    public DropMeta dropMeta;
    public List<DroppedBy> droppedBy;
    public String dropRestriction;

    private ChatFormatting getNameFormatting() {
        final Map<String, ChatFormatting> gearTierMap = Map.of(
                "normal", ChatFormatting.WHITE,
                "unique", ChatFormatting.YELLOW,
                "rare", ChatFormatting.LIGHT_PURPLE,
                "set", ChatFormatting.GREEN,
                "legendary", ChatFormatting.AQUA,
                "fabled", ChatFormatting.RED,
                "mythic", ChatFormatting.DARK_PURPLE,
                "crafted", ChatFormatting.DARK_AQUA
        );
        if (this.type != null && this.type.equals("ingredient")) {
            return ChatFormatting.GRAY;
        }
        return this.tier != null ? gearTierMap.getOrDefault(this.tier, ChatFormatting.WHITE) : ChatFormatting.WHITE;
    }

    public int getRarityValue() {
        if (tier == null || tier.isEmpty()) {
            return 100;
        }
        // Handle tier-based (ingredient/material) rarities
        if (tier.startsWith("TIER_")) {
            switch (tier) {
                case "TIER_3" -> {
                    return 8;
                }
                case "TIER_2" -> {
                    return 9;
                }
                case "TIER_1" -> {
                    return 10;
                }
                case "TIER_0" -> {
                    return 11;
                }
            }
        }
        // Handle item rarities
        switch (tier) {
            case "mythic" -> {
                return 0;
            }
            case "fabled" -> {
                return 1;
            }
            case "legendary" -> {
                return 2;
            }
            case "rare" -> {
                return 3;
            }
            case "unique" -> {
                return 4;
            }
            case "set" -> {
                return 5;
            }
            case "normal" -> {
                return 6;
            }
            default -> {
                return 7;
            }
        }
    }

    // Built once: this is called from sort comparators (tens of thousands of times per sort)
    private static final Map<String, Integer> ITEM_TYPE_ORDER = buildItemTypeOrder();

    private static Map<String, Integer> buildItemTypeOrder() {
        Map<String, Integer> itemValue = new HashMap<>();
        int counter = 0;
        for (String type : List.of("helmet", "chestplate", "leggings", "boots", "bow", "dagger", "relik", "spear", "wand",
                "ring", "bracelet", "necklace", "tome", "charm", "material", "ingredient")) {
            itemValue.put(type, counter++);
        }
        return Map.copyOf(itemValue);
    }

    public int getItemTypeValue() {
        String typeStr = subType != null ? subType : type;
        return typeStr == null ? 100 : ITEM_TYPE_ORDER.getOrDefault(typeStr, 100);
    }

    private static int rgb(ChatFormatting formatting) {
        TextColor color = TextColor.fromLegacyFormat(formatting);
        return color == null ? 0xFFFFFF : color.getValue();
    }

    public int getBackgroundColor() {
        if (this.type != null && !this.type.equals("ingredient") && !this.type.equals("material")) {
            return rgb(getNameFormatting());
        }
        if (tier == null) {
            return rgb(ChatFormatting.GRAY);
        }
        switch (tier) {
            case "TIER_1" -> {
                return rgb(ChatFormatting.WHITE);
            }
            case "TIER_2" -> {
                return rgb(ChatFormatting.YELLOW);
            }
            case "TIER_3" -> {
                return rgb(ChatFormatting.GOLD);
            }
            default -> {
                return rgb(ChatFormatting.GRAY);
            }
        }
    }

    private Component getTierText() {
        if (tier == null) {
            return Component.nullToEmpty("");
        }
        final Map<String, String> ingredientTierMap = Map.of(
                "TIER_0", " §7[§8✫✫✫§7]",
                "TIER_1", " §6[§e✫§8✫✫§6]",
                "TIER_2", " §5[§d✫✫§8✫§5]",
                "TIER_3", " §3[§b✫✫✫§3]"
        );
        final Map<String, String> materialTierMap = Map.of(
                "TIER_1", " §6[§e✫§8✫✫§6]",
                "TIER_2", " §6[§e✫✫§8✫§6]",
                "TIER_3", " §6[§e✫✫✫§6]"
        );
        Map<String, String> tierMap = (this.type != null && this.type.equals("material")) ? materialTierMap : ingredientTierMap;
        return Component.nullToEmpty(tierMap.getOrDefault(tier, ""));
    }

    public Component getFormattedDisplayName(String name) {
        if (name == null) {
            name = "";
        }
        if (this.tier != null) {
            try {
                name = name.replace(tier, "").trim();
            } catch (Exception e) {
                // If replace fails for any reason, just use the original name
            }
        }
        MutableComponent nameText = Component.literal(name);
        nameText.setStyle(nameText.getStyle().withColor(this.getNameFormatting()).withItalic(false));

        nameText.append(getTierText());
        return nameText;
    }

    public List<String> getProfessions() {
        List<String> res = new ArrayList<>();
        try {
            if (requirements != null && requirements.skills != null && !requirements.skills.isEmpty()) {
                return new ArrayList<>(requirements.skills);
            }
            if (type != null && type.equals("material")) {
                if (internalName != null) {
                    if (internalName.contains("Wood") || internalName.contains("Paper")) {
                        res.add("woodcutting");
                    }
                    if (internalName.contains("Grain") || internalName.contains("String")) {
                        res.add("farming");
                    }
                    if (internalName.contains("Oil") || internalName.contains("Meat")) {
                        res.add("fishing");
                    }
                    if (internalName.contains("Gem") || internalName.contains("Ingot")) {
                        res.add("mining");
                    }
                }
            }
            if (type != null && type.equals("tool")) {
                String profession = switch (subType) {
                    case "axe" -> "woodcutting";
                    case "scythe" -> "farming";
                    case "rod" -> "fishing";
                    case "pickaxe" -> "mining";
                    default -> null;
                };
                if (profession != null && !profession.isEmpty()) {
                    res.add(profession);
                }
            }
        } catch (Exception e) {
            // If profession detection fails for any reason, just return an empty list
        }
        return res;
    }

    public String getProfessionLabel() {
        try {
            List<String> professions = getProfessions();
            if (professions == null || professions.isEmpty()) {
                return "";
            }
            String profession = professions.getFirst();
            if (profession == null || profession.isEmpty()) {
                return "";
            }
            return "§f" + InventoryOverlayUtils.getProfessionIcon(profession) + "§7 " + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(profession);
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isEffectivenessIngredient() {
        if (type == null || !type.equals("ingredient")) {
            return false;
        }
        try {
            return getTotalIngredientEffectiveness() != 0;
        } catch (Exception e) {
            return false;
        }
    }

    private int getTotalIngredientEffectiveness() {
        if (ingredientPositionModifiers == null) {
            return 0;
        }
        try {
            int total = 0;
            if (ingredientPositionModifiers.above != null) total += ingredientPositionModifiers.above;
            if (ingredientPositionModifiers.left != null) total += ingredientPositionModifiers.left;
            if (ingredientPositionModifiers.notTouching != null) total += ingredientPositionModifiers.notTouching;
            if (ingredientPositionModifiers.touching != null) total += ingredientPositionModifiers.touching;
            if (ingredientPositionModifiers.right != null) total += ingredientPositionModifiers.right;
            if (ingredientPositionModifiers.under != null) total += ingredientPositionModifiers.under;
            return total;
        } catch (Exception e) {
            return 0;
        }
    }

    private String getItemTypeString() {
        if (subType != null && !subType.isEmpty()) {
            return subType;
        }
        if (type != null && !type.isEmpty()) {
            return type;
        }
        return "unknown";
    }

    public boolean isOfType(String typeString) {
        if (typeString == null) {
            return false;
        }
        try {
            return getItemTypeString().equals(typeString) || (type != null && type.equals(typeString));
        } catch (Exception e) {
            return false;
        }
    }

    public int getMaxIdentificationValue(String identification) {
        if (identification == null) {
            return 0;
        }
        int res = 0;
        try {
            if (identifications != null && identifications.containsKey(identification)) {
                Identification ident = identifications.get(identification);
                if (ident != null) {
                    res = ident.max;
                }
            }
            if (base != null && base.containsKey(identification)) {
                Identification ident = base.get(identification);
                if (ident != null) {
                    res = ident.max;
                }
            }
            switch (identification) {
                case "durabilityModifier" -> res = (itemOnlyIDs != null && itemOnlyIDs.durabilityModifier != null && itemOnlyIDs.durabilityModifier != 0) ? itemOnlyIDs.durabilityModifier : res;
                case "strengthRequirement" -> res = (itemOnlyIDs != null && itemOnlyIDs.strengthRequirement != null && itemOnlyIDs.strengthRequirement != 0) ? itemOnlyIDs.strengthRequirement : res;
                case "dexterityRequirement" -> res = (itemOnlyIDs != null && itemOnlyIDs.dexterityRequirement != null && itemOnlyIDs.dexterityRequirement != 0) ? itemOnlyIDs.dexterityRequirement: res;
                case "intelligenceRequirement" -> res = (itemOnlyIDs != null && itemOnlyIDs.intelligenceRequirement != null && itemOnlyIDs.intelligenceRequirement != 0) ? itemOnlyIDs.intelligenceRequirement: res;
                case "defenceRequirement" -> res = (itemOnlyIDs != null && itemOnlyIDs.defenceRequirement != null && itemOnlyIDs.defenceRequirement != 0) ? itemOnlyIDs.defenceRequirement: res;
                case "agilityRequirement" -> res = (itemOnlyIDs != null && itemOnlyIDs.agilityRequirement != null && itemOnlyIDs.agilityRequirement != 0) ? itemOnlyIDs.agilityRequirement: res;
                case "duration" -> res = (consumableOnlyIDs != null && consumableOnlyIDs.duration != null && consumableOnlyIDs.duration != 0) ? consumableOnlyIDs.duration: res;
                case "charges" -> res = (consumableOnlyIDs != null && consumableOnlyIDs.charges != null && consumableOnlyIDs.charges != 0) ? consumableOnlyIDs.charges: res;
                case "ingredientEffectiveness" -> res = isEffectivenessIngredient() ? getTotalIngredientEffectiveness() : res;
            }
        } catch (Exception e) { }
        return res;
    }

    public boolean hasIdentification(String identification) {
        return getMaxIdentificationValue(identification) != 0;
    }

    public boolean hasMajorId(String majorId) {
        if (majorId == null) {
            return false;
        }
        try {
            if (majorIds != null) {
                if (majorId.equals("any")) {
                    return true;
                }
                return majorIds.containsKey(majorId);
            }
        } catch (Exception e) { }
        return false;
    }

    private void addRequirementLine(List<Component> result, Integer requirement, String label) {
        if (requirement != null && requirement != 0) {
            String prefix = requirement < 0 ? "§a" : "§c+";
            result.add(Component.nullToEmpty(prefix + requirement + " " + label));
        }
    }


    public List<Component> getLore() {
        List<Component> result = new ArrayList<>();
        if (this.type != null) {
            if (this.type.equals("ingredient")) {
                result.add(Component.nullToEmpty("§8Crafting Ingredient"));
            }
            if (this.type.equals("material")) {
                result.add(Component.nullToEmpty("§7Crafting Material"));
            }
            if (this.type.equals("charm")) {
                result.add(Component.nullToEmpty("§8Active while on inventory"));
            }
        }
        if (this.attackSpeed != null) {
            result.add(Component.nullToEmpty("§7" + InventoryOverlayUtils.snakeToUpperCamelCaseWithSpaces(this.attackSpeed) + " Attack Speed"));
        }
        if (base != null && !this.type.equals("charm")) {
            result.add(Component.empty());
            List<String> baseStatOrder = List.of("baseHealth", "baseEarthDefence", "baseThunderDefence", "baseWaterDefence", "baseFireDefence", "baseAirDefence", "baseDamage", "baseEarthDamage", "baseThunderDamage", "baseWaterDamage", "baseFireDamage", "baseAirDamage");
            for (String baseStatName : baseStatOrder) {
                if (!base.containsKey(baseStatName)) {
                    continue;
                }
                try {
                    Identification value = base.get(baseStatName);
                    if (value == null) continue;
                    
                    String statName = baseStatName.replace("base", "");
                    String statSuffix = "";
                    String statPrefix = "";
                    if (statName.equals("Health")) {
                        statPrefix = "§4❤ ";
                    }
                    if (statName.equals("Damage")) {
                        statPrefix = "§6✣ ";
                        statName = "Neutral" + statName;
                    }
                    if (statName.startsWith("Earth")) {
                        statPrefix = "§2✤ ";
                        statName = statName.replace("Earth", "Earth§7");
                    }
                    if (statName.startsWith("Thunder")) {
                        statPrefix = "§e✦ ";
                        statName = statName.replace("Thunder", "Thunder§7");
                    }
                    if (statName.startsWith("Water")) {
                        statPrefix = "§b❉ ";
                        statName = statName.replace("Water", "Water§7");
                    }
                    if (statName.startsWith("Fire")) {
                        statPrefix = "§c✹ ";
                        statName = statName.replace("Fire", "Fire§7");
                    }
                    if (statName.startsWith("Air")) {
                        statPrefix = "§f❋ ";
                        statName = statName.replace("Air", "Air§7");
                    }
                    String statValue = value.isRaw() ? String.valueOf(value.raw) : value.min + "-" + value.max;
                    result.add(Component.nullToEmpty(statPrefix + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(statName) + ": " + statValue + statSuffix));
                } catch (Exception e) {
                    // Skip this stat if there's an error
                }
            }
        }
        if (averageDps != null) {
            result.add(Component.nullToEmpty("   §8Average DPS: §7" + averageDps));
        }
        if (!type.equals("material") && !type.equals("ingredient") && !type.equals("tool")) {
            result.add(Component.empty());
            if (requirements != null) {
                if (requirements.classRequirement != null) {
                    result.add(Component.nullToEmpty("§c✖ §7Class Req: " + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(requirements.classRequirement)));
                }
                if (requirements.level > 0) {
                    result.add(Component.nullToEmpty("§c✖ §7Combat Lv. Min: " + requirements.level));
                }
                if (requirements.strength > 0) {
                    result.add(Component.nullToEmpty("§c✖ §7Strength Min: " + requirements.strength));
                }
                if (requirements.dexterity > 0) {
                    result.add(Component.nullToEmpty("§c✖ §7Dexterity Min: " + requirements.dexterity));
                }
                if (requirements.intelligence > 0) {
                    result.add(Component.nullToEmpty("§c✖ §7Intelligence Min: " + requirements.intelligence));
                }
                if (requirements.defence > 0) {
                    result.add(Component.nullToEmpty("§c✖ §7Defence Min: " + requirements.defence));
                }
                if (requirements.agility > 0) {
                    result.add(Component.nullToEmpty("§c✖ §7Agility Min: " + requirements.agility));
                }
            }
        }

        if (identifications != null) {
            result.add(Component.empty());
            List<String> rawSkillPoints = List.of("rawStrength", "rawDexterity", "rawIntelligence", "rawDefence", "rawAgility");
            Set<String> iteratedKeys = new HashSet<>();

            for (String key : rawSkillPoints) {
                if (identifications.containsKey(key)) {
                    result.add(Component.nullToEmpty(identifications.get(key).getFormattedStatString()));
                    iteratedKeys.add(key);
                }
            }

            for (Map.Entry<String, Identification> identification : identifications.entrySet()) {
                if (iteratedKeys.contains(identification.getKey())) {
                    continue;
                }
                result.add(Component.nullToEmpty(identification.getValue().getFormattedStatString()));
            }
        }

        if (majorIds != null) {
            for (Map.Entry<String, String> mid : majorIds.entrySet()) {
                String majorIdDesc = "§b" + mid.getValue().replaceAll("<[^>]*>", "").replace(":", ":§3");
                List<String> lengthLimitedStrings = InventoryOverlayUtils.splitStringByLength(majorIdDesc, 40);
                for (String line : lengthLimitedStrings) {
                    result.add(Component.nullToEmpty("§3" + line));
                }
            }
        }

        if (type.equals("charm") && base != null) {
            result.add(Component.empty());

            if (base.containsKey("leveledLootBonus")) {
                Identification stat = base.get("leveledLootBonus");
                result.add(Component.nullToEmpty("§a+" + stat.min + " §2to §a" + stat.max + "% §7Loot from Lv. ? - ? content"));
            }
            if (base.containsKey("leveledXpBonus")) {
                Identification stat = base.get("leveledXpBonus");
                result.add(Component.nullToEmpty("§a+" + stat.min + " §2to §a" + stat.max + "% §7XP from Lv. ? - ? content"));
            }
            if (base.containsKey("damageFromMobs")) {
                Identification stat = base.get("damageFromMobs");
                result.add(Component.nullToEmpty("§c+" + stat.min + " §4to §c" + stat.max + "% §7Damage taken from mobs"));
            }
        }

        if (tier != null && !type.equals("ingredient")) {
            result.add(Component.empty());
            if (powderSlots != null) {
                result.add(Component.nullToEmpty("§7[0/" + powderSlots + "] Powder Slots"));
            }
            result.add(Component.nullToEmpty(getNameFormatting() + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(tier) + " " + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(getItemTypeString())));
        }
        if (type.equals("ingredient")) {
            if (isEffectivenessIngredient()) {
                result.add(Component.empty());
                if (ingredientPositionModifiers != null) {
                    if ((ingredientPositionModifiers.left != null ? ingredientPositionModifiers.left : 0) != 0) {
                        int val = ingredientPositionModifiers.left;
                        result.add(Component.nullToEmpty((val < 0 ? "§c" : "§a+") + val + "% §7Ingredient Effectiveness"));
                        result.add(Component.nullToEmpty("§7(To ingredients to the left of this one)"));
                    }
                    if ((ingredientPositionModifiers.right != null ? ingredientPositionModifiers.right : 0) != 0) {
                        int val = ingredientPositionModifiers.right;
                        result.add(Component.nullToEmpty((val < 0 ? "§c" : "§a+") + val + "% §7Ingredient Effectiveness"));
                        result.add(Component.nullToEmpty("§7(To ingredients to the right of this one)"));
                    }
                    if ((ingredientPositionModifiers.above != null ? ingredientPositionModifiers.above : 0) != 0) {
                        int val = ingredientPositionModifiers.above;
                        result.add(Component.nullToEmpty((val < 0 ? "§c" : "§a+") + val + "% §7Ingredient Effectiveness"));
                        result.add(Component.nullToEmpty("§7(To ingredients above this one)"));
                    }
                    if ((ingredientPositionModifiers.under != null ? ingredientPositionModifiers.under : 0) != 0) {
                        int val = ingredientPositionModifiers.under;
                        result.add(Component.nullToEmpty((val < 0 ? "§c" : "§a+") + val + "% §7Ingredient Effectiveness"));
                        result.add(Component.nullToEmpty("§7(To ingredients below this one)"));
                    }
                    if ((ingredientPositionModifiers.touching != null ? ingredientPositionModifiers.touching : 0) != 0) {
                        int val = ingredientPositionModifiers.touching;
                        result.add(Component.nullToEmpty((val < 0 ? "§c" : "§a+") + val + "% §7Ingredient Effectiveness"));
                        result.add(Component.nullToEmpty("§7(To ingredients touching this one)"));
                    }
                    if ((ingredientPositionModifiers.notTouching != null ? ingredientPositionModifiers.notTouching : 0) != 0) {
                        int val = ingredientPositionModifiers.notTouching;
                        result.add(Component.nullToEmpty((val < 0 ? "§c" : "§a+") + val + "% §7Ingredient Effectiveness"));
                        result.add(Component.nullToEmpty("§7(To ingredients not touching this one)"));
                    }
                }
            }
            result.add(Component.empty());
            if (consumableOnlyIDs != null && itemOnlyIDs != null) {
                boolean hasDuration = consumableOnlyIDs.duration != null && consumableOnlyIDs.duration != 0;
                boolean hasDurability = itemOnlyIDs.durabilityModifier != null && itemOnlyIDs.durabilityModifier != 0;
                if (hasDuration && hasDurability) {
                    String durationPrefix = consumableOnlyIDs.duration < 0 ? "§c" : "§a+";
                    String durabilityPrefix = itemOnlyIDs.durabilityModifier < 0 ? "§c" : "§a+";
                    result.add(Component.nullToEmpty(durabilityPrefix + (itemOnlyIDs.durabilityModifier / 1000) + " Durability §7or " + durationPrefix + consumableOnlyIDs.duration + "s Duration"));
                } else if (hasDuration) {
                    String durationPrefix = consumableOnlyIDs.duration < 0 ? "§c" : "§a+";
                    result.add(Component.nullToEmpty(durationPrefix + consumableOnlyIDs.duration + "s Duration"));
                } else if (hasDurability) {
                    String durabilityPrefix = itemOnlyIDs.durabilityModifier < 0 ? "§c" : "§a+";
                    result.add(Component.nullToEmpty(durabilityPrefix + (itemOnlyIDs.durabilityModifier / 1000) + " Durability"));
                }
                if (consumableOnlyIDs.charges != null && consumableOnlyIDs.charges != 0) {
                    String chargesPrefix = consumableOnlyIDs.charges < 0 ? "§c" : "§a+";
                    result.add(Component.nullToEmpty(chargesPrefix + consumableOnlyIDs.charges + " Charge" + (consumableOnlyIDs.charges > 1 ? "s" : "")));
                }
                addRequirementLine(result, itemOnlyIDs.strengthRequirement, "Strength Min.");
                addRequirementLine(result, itemOnlyIDs.dexterityRequirement, "Dexterity Min.");
                addRequirementLine(result, itemOnlyIDs.intelligenceRequirement, "Intelligence Min.");
                addRequirementLine(result, itemOnlyIDs.defenceRequirement, "Defence Min.");
                addRequirementLine(result, itemOnlyIDs.agilityRequirement, "Agility Min.");
            }
            if (requirements != null && requirements.level > 0) {
                result.add(Component.empty());
                result.add(Component.nullToEmpty("§c✖ §7Crafting Lv. Min: " + requirements.level));
            }
            if (requirements != null && requirements.skills != null && !requirements.skills.isEmpty()) {
                for (String skill : requirements.skills) {
                    result.add(Component.nullToEmpty("   §8✖ §f" + InventoryOverlayUtils.getProfessionIcon(skill) + " §7" + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(skill)));
                }
            }
        }
        if (type.equals("material")) {
            if (requirements != null && requirements.level > 0) {
                result.add(Component.empty());
                result.add(Component.nullToEmpty("§c✖ §7" + getProfessionLabel() + " Lv. Min: " + requirements.level));
            }
        }
        if (type.equals("tool")) {
            result.add(Component.empty());
            result.add(Component.nullToEmpty("§6Gathering Speed: " + (gatheringSpeed != null ? gatheringSpeed : "?")));
            result.add(Component.empty());
            result.add(Component.nullToEmpty("§c✖ §7" + getProfessionLabel() + " Lv. Min: " + (requirements != null ? requirements.level : "?")));
        }
        if (restrictions != null) {
            result.add(Component.nullToEmpty("§c" + InventoryOverlayUtils.toUpperCamelCaseWithSpaces(restrictions.replace(" item", "Item"))));
        }
        return result;
    }
}

