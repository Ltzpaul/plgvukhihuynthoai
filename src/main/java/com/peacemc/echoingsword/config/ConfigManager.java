package com.peacemc.echoingsword.config;

import com.peacemc.echoingsword.EchoingSwordPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class ConfigManager {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final EchoingSwordPlugin plugin;
    private FileConfiguration weaponsConfig;
    private FileConfiguration messagesConfig;

    public ConfigManager(EchoingSwordPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        saveDefaultResource("weapons.yml");
        saveDefaultResource("messages.yml");

        this.weaponsConfig = loadCustomYaml("weapons.yml");
        this.messagesConfig = loadCustomYaml("messages.yml");
    }

    private void saveDefaultResource(String fileName) {
        File outFile = new File(plugin.getDataFolder(), fileName);
        if (!outFile.exists()) {
            plugin.saveResource(fileName, false);
        }
    }

    private FileConfiguration loadCustomYaml(String fileName) {
        File file = new File(plugin.getDataFolder(), fileName);
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        try (InputStream defaultStream = plugin.getResource(fileName)) {
            if (defaultStream != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defaultStream, StandardCharsets.UTF_8)
                );
                config.setDefaults(defaults);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to load default resource for " + fileName + ": " + e.getMessage());
        }
        return config;
    }

    public FileConfiguration getMainConfig() {
        return plugin.getConfig();
    }

    public FileConfiguration getWeaponsConfig() {
        return weaponsConfig;
    }

    public FileConfiguration getMessagesConfig() {
        return messagesConfig;
    }

    public String getRawMessage(String path, String fallback) {
        return messagesConfig.getString(path, fallback);
    }

    public Component getMessageComponent(String path, String fallback) {
        return deserializeNoItalic(getRawMessage(path, fallback));
    }

    public Component getMessageComponent(String path, String fallback, String placeholder, String value) {
        String raw = getRawMessage(path, fallback).replace(placeholder, value);
        return deserializeNoItalic(raw);
    }

    public Component deserializeNoItalic(String legacyText) {
        return LEGACY.deserialize(legacyText).decoration(TextDecoration.ITALIC, false);
    }

    public List<String> getWeaponLore() {
        return weaponsConfig.getStringList("weapon.lore");
    }
}
