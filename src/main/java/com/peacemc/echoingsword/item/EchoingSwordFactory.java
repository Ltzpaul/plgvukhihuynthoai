package com.peacemc.echoingsword.item;

import com.peacemc.echoingsword.EchoingSwordPlugin;
import com.peacemc.echoingsword.config.ConfigManager;
import dev.lone.itemsadder.api.CustomStack;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class EchoingSwordFactory {

    private final EchoingSwordPlugin plugin;
    private final ConfigManager configManager;
    private final NamespacedKey weaponKey;

    public EchoingSwordFactory(
            EchoingSwordPlugin plugin,
            ConfigManager configManager,
            NamespacedKey weaponKey
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.weaponKey = weaponKey;
    }

    public String getTargetItemsAdderId() {
        return configManager.getWeaponsConfig()
                .getString("weapon.itemsadder-id", EchoingSwordPlugin.DEFAULT_ITEMSADDER_ID);
    }

    public String getTargetPdcId() {
        return configManager.getWeaponsConfig()
                .getString("weapon.pdc-id", "ECHOING_SWORD");
    }

    /**
     * Verified ItemsAdder API method: CustomStack.isInRegistry(String namespacedID)
     */
    public boolean isItemsAdderModelLoaded() {
        return CustomStack.isInRegistry(getTargetItemsAdderId());
    }

    /**
     * Obtains the genuine PeaceMC Echoing Sword through CustomStack.getInstance(String),
     * clones its ItemStack to preserve the original model metadata, and applies PDC + lore.
     */
    public Optional<ItemStack> createEchoingSword() {
        String itemsAdderId = getTargetItemsAdderId();

        // Verified ItemsAdder API method: CustomStack.getInstance(String namespacedID)
        CustomStack customStack = CustomStack.getInstance(itemsAdderId);
        if (customStack == null) {
            plugin.getLogger().warning("CustomStack.getInstance returned null for: " + itemsAdderId);
            return Optional.empty();
        }

        // Verified ItemsAdder API method: CustomStack#getItemStack()
        ItemStack baseStack = customStack.getItemStack();
        if (baseStack == null || baseStack.getType().isAir()) {
            return Optional.empty();
        }

        ItemStack sword = baseStack.clone();
        sword.setAmount(1);

        ItemMeta meta = sword.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }

        String displayName = configManager.getWeaponsConfig()
                .getString("weapon.display-name", "&b&l✦ ECHOING SWORD");
        meta.displayName(configManager.deserializeNoItalic(displayName));

        List<String> rawLore = configManager.getWeaponLore();
        List<Component> lore = new ArrayList<>(rawLore.size());
        for (String line : rawLore) {
            if (line == null || line.isEmpty()) {
                lore.add(Component.empty());
            } else {
                lore.add(configManager.deserializeNoItalic(line));
            }
        }
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(weaponKey, PersistentDataType.STRING, getTargetPdcId());

        sword.setItemMeta(meta);
        return Optional.of(sword);
    }

    /**
     * Verifies both the PersistentDataContainer weapon identity AND that ItemsAdder
     * still recognizes the item as peacemc:deka_weapons_warden_echoing_sword.
     */
    public boolean isEchoingSword(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String pdcValue = pdc.get(weaponKey, PersistentDataType.STRING);
        if (!getTargetPdcId().equals(pdcValue)) {
            return false;
        }

        // Verified ItemsAdder API methods: CustomStack.byItemStack(ItemStack) & CustomStack#getNamespacedID()
        CustomStack customStack = CustomStack.byItemStack(item);
        return customStack != null
                && getTargetItemsAdderId().equals(customStack.getNamespacedID());
    }
}
