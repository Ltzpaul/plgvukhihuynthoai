package com.peacemc.echoingsword.protection;

import com.peacemc.echoingsword.EchoingSwordPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Coordinates protection compliance without relying on unverified internal LTZCore method signatures.
 *
 * Because LTZCore's compiled JAR/source was not provided for API inspection, this bridge does NOT
 * invoke speculative reflective methods on LTZCore. Instead, ResonantSlashAbility routes all hits
 * through standard Bukkit {@link LivingEntity#damage(double, org.bukkit.entity.Entity)}, which fires
 * {@link org.bukkit.event.entity.EntityDamageByEntityEvent} with the wielder as the damager so
 * LTZCore, WorldGuard, and any SafeZone listener can cancel restricted damage natively.
 */
public final class ProtectionBridge {

    private final boolean ltzCorePresent;

    public ProtectionBridge(EchoingSwordPlugin plugin) {
        Plugin ltzCore = Bukkit.getPluginManager().getPlugin("LTZCore");
        this.ltzCorePresent = ltzCore != null;
        if (this.ltzCorePresent) {
            plugin.getLogger().info("LTZCore detected. Damage events will route through Bukkit EntityDamageByEntityEvent for zone enforcement.");
        }
    }

    public boolean isLtzCorePresent() {
        return ltzCorePresent;
    }

    public boolean isValidCandidateTarget(Player caster, LivingEntity target) {
        if (caster.equals(target) || target.isDead() || !target.isValid()) {
            return false;
        }
        if (target instanceof Player targetPlayer && targetPlayer.isInvulnerable()) {
            return false;
        }
        return true;
    }
}
