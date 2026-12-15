package com.peacemc.echoingsword.command;

import com.peacemc.echoingsword.EchoingSwordPlugin;
import com.peacemc.echoingsword.config.ConfigManager;
import com.peacemc.echoingsword.item.EchoingSwordFactory;
import dev.lone.itemsadder.api.CustomStack;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

public final class EchoingSwordCommand implements CommandExecutor, TabCompleter {

    private final EchoingSwordPlugin plugin;
    private final ConfigManager configManager;
    private final EchoingSwordFactory swordFactory;

    public EchoingSwordCommand(
            EchoingSwordPlugin plugin,
            ConfigManager configManager,
            EchoingSwordFactory swordFactory
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.swordFactory = swordFactory;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!sender.hasPermission("echoingsword.admin")) {
            sender.sendMessage(configManager.getMessageComponent(
                    "commands.no-permission",
                    "&cYou do not have permission to execute this command."
            ));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("give")) {
            Player target;
            if (args.length >= 2) {
                target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(configManager.getMessageComponent(
                            "commands.player-not-found",
                            "&cPlayer not found: &f{player}",
                            "{player}",
                            args[1]
                    ));
                    return true;
                }
            } else if (sender instanceof Player p) {
                target = p;
            } else {
                sender.sendMessage(configManager.getMessageComponent(
                        "commands.specify-player",
                        "&cSpecify a target player: /echoingsword give <player>"
                ));
                return true;
            }

            String targetId = swordFactory.getTargetItemsAdderId();
            Optional<ItemStack> swordOpt = swordFactory.createEchoingSword();
            if (swordOpt.isEmpty()) {
                sender.sendMessage(configManager.getMessageComponent(
                        "commands.model-missing",
                        "&cItemsAdder model &f{id} &cis not loaded.",
                        "{id}",
                        targetId
                ));
                return true;
            }

            target.getInventory().addItem(swordOpt.get());
            sender.sendMessage(configManager.getMessageComponent(
                    "commands.granted",
                    "&b✦ &fGranted &b&lECHOING SWORD &fto &b{player}&f.",
                    "{player}",
                    target.getName()
            ));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            plugin.reloadPluginState();
            sender.sendMessage(configManager.getMessageComponent(
                    "commands.reloaded",
                    "&b✦ &fReloaded EchoingSword configs and re-synced ItemsAdder recipe."
            ));
            return true;
        }

        if (args[0].equalsIgnoreCase("verify")) {
            String targetId = swordFactory.getTargetItemsAdderId();
            boolean loaded = swordFactory.isItemsAdderModelLoaded();
            sender.sendMessage(configManager.deserializeNoItalic("&9=== &bEchoing Sword Verification &9==="));
            sender.sendMessage(configManager.deserializeNoItalic("&7ItemsAdder ID: &f" + targetId));
            sender.sendMessage(configManager.deserializeNoItalic("&7Registry Status: " + (loaded ? "&aLOADED" : "&cMISSING")));

            if (loaded) {
                CustomStack cs = CustomStack.getInstance(targetId);
                if (cs != null && cs.getItemStack() != null) {
                    ItemStack raw = cs.getItemStack();
                    ItemMeta meta = raw.getItemMeta();
                    String modelInfo = (meta != null && meta.hasCustomModelData())
                            ? "CustomModelData=" + meta.getCustomModelData()
                            : "ItemModel/Component-based";
                    sender.sendMessage(configManager.deserializeNoItalic("&7Base Material: &f" + raw.getType().name()));
                    sender.sendMessage(configManager.deserializeNoItalic("&7Model Metadata: &b" + modelInfo));
                }
            }
            return true;
        }

        sender.sendMessage(configManager.getMessageComponent(
                "commands.usage",
                "&cUsage: /echoingsword [give <player> | verify | reload]"
        ));
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (args.length == 1) {
            return List.of("give", "verify", "reload");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            return null;
        }
        return Collections.emptyList();
    }
}
