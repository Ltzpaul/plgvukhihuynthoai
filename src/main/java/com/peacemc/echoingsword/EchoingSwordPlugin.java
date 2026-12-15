package com.peacemc.echoingsword;

import com.peacemc.echoingsword.ability.ResonantSlashAbility;
import com.peacemc.echoingsword.command.EchoingSwordCommand;
import com.peacemc.echoingsword.config.ConfigManager;
import com.peacemc.echoingsword.item.EchoingSwordFactory;
import com.peacemc.echoingsword.protection.ProtectionBridge;
import com.peacemc.echoingsword.recipe.EchoingSwordRecipe;
import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class EchoingSwordPlugin extends JavaPlugin implements Listener {

    public static final String DEFAULT_ITEMSADDER_ID = "peacemc:deka_weapons_warden_echoing_sword";

    private ConfigManager configManager;
    private NamespacedKey weaponKey;
    private NamespacedKey recipeKey;
    private EchoingSwordFactory swordFactory;
    private EchoingSwordRecipe swordRecipe;
    private ProtectionBridge protectionBridge;
    private ResonantSlashAbility abilityListener;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.configManager.loadAll();

        this.weaponKey = new NamespacedKey(this, "legendary_weapon_id");
        this.recipeKey = new NamespacedKey(this, "echoing_sword_craft");

        this.swordFactory = new EchoingSwordFactory(this, configManager, weaponKey);
        this.swordRecipe = new EchoingSwordRecipe(this, configManager, recipeKey, swordFactory);
        this.protectionBridge = new ProtectionBridge(this);
        this.abilityListener = new ResonantSlashAbility(this, configManager, swordFactory, protectionBridge);

        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(abilityListener, this);
        Bukkit.getPluginManager().registerEvents(swordRecipe, this);

        EchoingSwordCommand cmd = new EchoingSwordCommand(this, configManager, swordFactory);
        if (getCommand("echoingsword") != null) {
            getCommand("echoingsword").setExecutor(cmd);
            getCommand("echoingsword").setTabCompleter(cmd);
        }

        // Handle case where ItemsAdder already finished loading before EchoingSword enabled
        if (swordFactory.isItemsAdderModelLoaded()) {
            syncItemsAdderAndRecipe("onEnable");
        } else {
            getLogger().info("Waiting for ItemsAdderLoadDataEvent to load model: " + swordFactory.getTargetItemsAdderId());
        }
    }

    @Override
    public void onDisable() {
        if (abilityListener != null) {
            abilityListener.shutdown();
        }
        if (swordRecipe != null) {
            swordRecipe.unregister();
        }
    }

    /**
     * Triggered both on initial ItemsAdder startup load AND whenever /iareload or /iazip finishes reloading data.
     * Unregisters any stale recipe instance and registers a fresh recipe bound to the reloaded CustomStack.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemsAdderLoadData(ItemsAdderLoadDataEvent event) {
        if (!configManager.getMainConfig().getBoolean("settings.re-register-recipe-on-ia-reload", true)) {
            return;
        }
        syncItemsAdderAndRecipe("ItemsAdderLoadDataEvent (" + event.getCause().name() + ")");
    }

    public void reloadPluginState() {
        configManager.loadAll();
        abilityListener.restartActionBarTask();
        syncItemsAdderAndRecipe("manual /echoingsword reload");
    }

    public void syncItemsAdderAndRecipe(String triggerSource) {
        String targetId = swordFactory.getTargetItemsAdderId();
        if (!swordFactory.isItemsAdderModelLoaded()) {
            swordRecipe.unregister();
            getLogger().severe("ItemsAdder item '" + targetId + "' was NOT found during " + triggerSource + "!");
            getLogger().severe("Ensure peacemc/configs/deka_weapons_warden.yml is present and loaded in ItemsAdder.");
            return;
        }

        // Always remove the old recipe first so reloads never fail with duplicate key or hold stale ItemStack metadata
        swordRecipe.unregister();
        swordRecipe.register();
        getLogger().info("Verified ItemsAdder model '" + targetId + "' and registered recipe via " + triggerSource + ".");
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public EchoingSwordFactory getSwordFactory() {
        return swordFactory;
    }
}
