package com.peacemc.echoingsword.recipe;

import com.peacemc.echoingsword.EchoingSwordPlugin;
import com.peacemc.echoingsword.config.ConfigManager;
import com.peacemc.echoingsword.item.EchoingSwordFactory;
import dev.lone.itemsadder.api.CustomStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class EchoingSwordRecipe implements Listener {

    private final EchoingSwordPlugin plugin;
    private final ConfigManager configManager;
    private final NamespacedKey recipeKey;
    private final EchoingSwordFactory swordFactory;

    private final Map<Character, Material> expectedIngredients = new HashMap<>();
    private List<String> recipeShape = List.of("ESE", "INI", " E ");

    public EchoingSwordRecipe(
            EchoingSwordPlugin plugin,
            ConfigManager configManager,
            NamespacedKey recipeKey,
            EchoingSwordFactory swordFactory
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.recipeKey = recipeKey;
        this.swordFactory = swordFactory;
    }

    public void unregister() {
        Bukkit.removeRecipe(recipeKey);
    }

    public void register() {
        unregister();

        if (!configManager.getWeaponsConfig().getBoolean("crafting.enabled", true)) {
            return;
        }

        Optional<ItemStack> resultOpt = swordFactory.createEchoingSword();
        if (resultOpt.isEmpty()) {
            plugin.getLogger().severe("Cannot register Echoing Sword recipe: ItemsAdder item unavailable.");
            return;
        }

        List<String> configuredShape = configManager.getWeaponsConfig().getStringList("crafting.shape");
        if (configuredShape.size() == 3) {
            this.recipeShape = configuredShape;
        } else {
            this.recipeShape = List.of("ESE", "INI", " E ");
        }

        expectedIngredients.clear();
        ConfigurationSection ingSection = configManager.getWeaponsConfig().getConfigurationSection("crafting.ingredients");
        if (ingSection != null) {
            for (String key : ingSection.getKeys(false)) {
                if (key.length() != 1) {
                    continue;
                }
                char symbol = key.charAt(0);
                if (symbol == ' ') {
                    continue;
                }
                String matName = ingSection.getString(key);
                Material mat = matName != null ? Material.matchMaterial(matName) : null;
                if (mat == null) {
                    plugin.getLogger().severe("Invalid material '" + matName + "' in weapons.yml for ingredient '" + symbol + "'.");
                    return;
                }
                expectedIngredients.put(symbol, mat);
            }
        }

        ShapedRecipe recipe = new ShapedRecipe(recipeKey, resultOpt.get());
        recipe.shape(recipeShape.get(0), recipeShape.get(1), recipeShape.get(2));

        for (Map.Entry<Character, Material> entry : expectedIngredients.entrySet()) {
            recipe.setIngredient(entry.getKey(), entry.getValue());
        }

        Bukkit.addRecipe(recipe);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (!(recipe instanceof ShapedRecipe shaped) || !shaped.getKey().equals(recipeKey)) {
            return;
        }

        CraftingInventory inv = event.getInventory();
        ItemStack[] matrix = inv.getMatrix();
        if (matrix.length < 9) {
            inv.setResult(null);
            return;
        }

        for (int row = 0; row < 3; row++) {
            String rowPattern = recipeShape.get(row);
            for (int col = 0; col < 3; col++) {
                int slotIndex = row * 3 + col;
                char symbol = col < rowPattern.length() ? rowPattern.charAt(col) : ' ';
                ItemStack slotItem = matrix[slotIndex];

                if (symbol == ' ') {
                    if (!isEmpty(slotItem)) {
                        inv.setResult(null);
                        return;
                    }
                } else {
                    Material expectedMat = expectedIngredients.get(symbol);
                    if (expectedMat == null || !isVanillaMaterial(slotItem, expectedMat)) {
                        inv.setResult(null);
                        return;
                    }
                }
            }
        }

        swordFactory.createEchoingSword().ifPresent(inv::setResult);
    }

    private boolean isVanillaMaterial(ItemStack stack, Material expected) {
        if (stack == null || stack.getType() != expected) {
            return false;
        }
        // Prevent custom ItemsAdder items sharing a vanilla base material from being used as ingredients
        return CustomStack.byItemStack(stack) == null;
    }

    private boolean isEmpty(ItemStack stack) {
        return stack == null || stack.getType().isAir();
    }
}
