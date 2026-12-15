package com.peacemc.echoingsword.ability;

import com.peacemc.echoingsword.EchoingSwordPlugin;
import com.peacemc.echoingsword.config.ConfigManager;
import com.peacemc.echoingsword.item.EchoingSwordFactory;
import com.peacemc.echoingsword.protection.ProtectionBridge;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ResonantSlashAbility implements Listener {

    private final EchoingSwordPlugin plugin;
    private final ConfigManager configManager;
    private final EchoingSwordFactory swordFactory;
    private final ProtectionBridge protectionBridge;

    private final Map<UUID, Long> cooldownExpiry = new HashMap<>();
    private final Map<UUID, Integer> lastTriggerTick = new HashMap<>();

    // Tracks active ability damage calls to accurately capture whether Bukkit/LTZCore cancelled the hit
    private UUID activeCasterId = null;
    private UUID activeTargetId = null;
    private boolean activeDamageCancelled = false;

    private BukkitTask actionBarTask;

    public ResonantSlashAbility(
            EchoingSwordPlugin plugin,
            ConfigManager configManager,
            EchoingSwordFactory swordFactory,
            ProtectionBridge protectionBridge
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.swordFactory = swordFactory;
        this.protectionBridge = protectionBridge;
        restartActionBarTask();
    }

    public void shutdown() {
        if (actionBarTask != null) {
            actionBarTask.cancel();
            actionBarTask = null;
        }
        cooldownExpiry.clear();
        lastTriggerTick.clear();
    }

    public void restartActionBarTask() {
        if (actionBarTask != null) {
            actionBarTask.cancel();
        }
        long period = Math.max(1L, configManager.getMainConfig().getLong("settings.actionbar-update-ticks", 5L));
        actionBarTask = new BukkitRunnable() {
            @Override
            public void run() {
                long now = System.currentTimeMillis();
                boolean showReady = configManager.getMainConfig().getBoolean("settings.show-ready-actionbar", true);

                for (Player player : Bukkit.getOnlinePlayers()) {
                    Long expiresAt = cooldownExpiry.get(player.getUniqueId());
                    if (expiresAt == null) {
                        continue;
                    }

                    long remaining = expiresAt - now;
                    if (remaining <= 0) {
                        cooldownExpiry.remove(player.getUniqueId());
                        if (showReady && swordFactory.isEchoingSword(player.getInventory().getItemInMainHand())) {
                            player.sendActionBar(configManager.getMessageComponent(
                                    "ability.ready",
                                    "&b✦ &fResonant Slash &bREADY &7[Sneak + Right-Click]"
                            ));
                        }
                    } else if (swordFactory.isEchoingSword(player.getInventory().getItemInMainHand())) {
                        sendCooldownActionBar(player, remaining);
                    }
                }
            }
        }.runTaskTimer(plugin, period, period);
    }

    /**
     * Observes the final outcome of our own EntityDamageByEntityEvent at MONITOR priority
     * after LTZCore, WorldGuard, and other protection plugins have decided whether to cancel it.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onAbilityDamageMonitor(EntityDamageByEntityEvent event) {
        if (activeCasterId == null || activeTargetId == null) {
            return;
        }
        if (event.getDamager().getUniqueId().equals(activeCasterId)
                && event.getEntity().getUniqueId().equals(activeTargetId)) {
            if (event.isCancelled() || event.getFinalDamage() <= 0.0) {
                activeDamageCancelled = true;
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }

        if (event.getAction() != Action.RIGHT_CLICK_AIR) {
            return;
        }

        Player player = event.getPlayer();
        if (!player.isSneaking()) {
            return;
        }

        FileConfiguration weaponsCfg = configManager.getWeaponsConfig();
        if (!weaponsCfg.getBoolean("ability.resonant-slash.enabled", true)) {
            return;
        }

        if (!player.hasPermission("echoingsword.use")) {
            return;
        }

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (!swordFactory.isEchoingSword(mainHand)) {
            return;
        }

        // Prevent duplicate triggering within the same server tick
        int currentTick = Bukkit.getCurrentTick();
        Integer previousTick = lastTriggerTick.get(player.getUniqueId());
        if (previousTick != null && previousTick == currentTick) {
            return;
        }
        lastTriggerTick.put(player.getUniqueId(), currentTick);

        long now = System.currentTimeMillis();
        long expiresAt = cooldownExpiry.getOrDefault(player.getUniqueId(), 0L);
        if (now < expiresAt) {
            sendCooldownActionBar(player, expiresAt - now);
            return;
        }

        double cooldownSeconds = weaponsCfg.getDouble("ability.resonant-slash.cooldown-seconds", 12.0);
        long cooldownMillis = Math.round(cooldownSeconds * 1000.0);

        cooldownExpiry.put(player.getUniqueId(), now + cooldownMillis);
        boolean anyHitBlocked = executeResonantSlash(player);

        if (anyHitBlocked) {
            player.sendActionBar(configManager.getMessageComponent(
                    "ability.blocked",
                    "&9✦ &bResonant Slash &7was blocked by zone protection."
            ));
        } else {
            sendCooldownActionBar(player, cooldownMillis);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        cooldownExpiry.remove(uuid);
        lastTriggerTick.remove(uuid);
    }

    private boolean executeResonantSlash(Player player) {
        FileConfiguration weaponsCfg = configManager.getWeaponsConfig();
        double maxRange = weaponsCfg.getDouble("ability.resonant-slash.max-range", 5.0);
        int maxTargets = weaponsCfg.getInt("ability.resonant-slash.max-targets", 3);
        double damageAmount = weaponsCfg.getDouble("ability.resonant-slash.damage", 4.0);
        double hitRadius = weaponsCfg.getDouble("ability.resonant-slash.hit-radius", 1.25);
        double stepSize = Math.max(0.25, weaponsCfg.getDouble("ability.resonant-slash.step-size", 0.5));
        double knockbackStrength = weaponsCfg.getDouble("ability.resonant-slash.knockback-strength", 0.55);
        double knockbackVertical = weaponsCfg.getDouble("ability.resonant-slash.knockback-vertical", 0.25);

        World world = player.getWorld();
        Location eyeLoc = player.getEyeLocation();
        Vector direction = eyeLoc.getDirection().normalize();

        Vector right = direction.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < 1.0E-4) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }
        Vector up = right.clone().crossProduct(direction).normalize();

        world.playSound(eyeLoc, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.85f, 1.35f);

        Particle.DustOptions cyanDust = new Particle.DustOptions(Color.fromRGB(0, 240, 255), 1.35f);
        Particle.DustOptions deepBlueDust = new Particle.DustOptions(Color.fromRGB(10, 95, 210), 1.15f);

        Set<UUID> processedEntities = new HashSet<>();
        int successfulHits = 0;
        boolean anyBlocked = false;

        for (double dist = 0.75; dist <= maxRange; dist += stepSize) {
            Location point = eyeLoc.clone().add(direction.clone().multiply(dist));

            // Stop wave at solid walls
            if (point.getBlock().getType().isSolid()) {
                break;
            }
            RayTraceResult blockRay = world.rayTraceBlocks(
                    eyeLoc,
                    direction,
                    dist,
                    FluidCollisionMode.NEVER,
                    true
            );
            if (blockRay != null && blockRay.getHitBlock() != null) {
                break;
            }

            spawnSlashArcParticles(world, point, right, up, dist, cyanDust, deepBlueDust);

            if (successfulHits >= maxTargets) {
                continue;
            }

            for (Entity nearby : world.getNearbyEntities(point, hitRadius, hitRadius, hitRadius)) {
                if (successfulHits >= maxTargets) {
                    break;
                }
                if (!(nearby instanceof LivingEntity target)) {
                    continue;
                }
                if (processedEntities.contains(target.getUniqueId())) {
                    continue;
                }
                if (!protectionBridge.isValidCandidateTarget(player, target)) {
                    continue;
                }
                if (!hasClearLineOfSight(world, eyeLoc, target)) {
                    continue;
                }

                processedEntities.add(target.getUniqueId());
                boolean hitSucceeded = applySlashHit(
                        player,
                        target,
                        direction,
                        damageAmount,
                        knockbackStrength,
                        knockbackVertical
                );

                if (hitSucceeded) {
                    successfulHits++;
                } else {
                    anyBlocked = true;
                }
            }
        }

        return successfulHits == 0 && anyBlocked;
    }

    private void spawnSlashArcParticles(
            World world,
            Location center,
            Vector right,
            Vector up,
            double distance,
            Particle.DustOptions cyanDust,
            Particle.DustOptions deepBlueDust
    ) {
        if (Math.abs((distance * 10) % 15) < 2.6) {
            world.spawnParticle(Particle.SONIC_BOOM, center, 1, 0, 0, 0, 0);
        }

        world.spawnParticle(Particle.SCULK_SOUL, center, 2, 0.25, 0.15, 0.25, 0.02);

        double arcWidth = 0.75 + (distance * 0.14);
        for (int i = -3; i <= 3; i++) {
            double t = i / 3.0;
            double lateralOffset = t * arcWidth;
            double verticalCurve = (1.0 - (t * t)) * 0.22 - 0.10;

            Location arcPoint = center.clone()
                    .add(right.clone().multiply(lateralOffset))
                    .add(up.clone().multiply(verticalCurve));

            world.spawnParticle(
                    Particle.DUST,
                    arcPoint,
                    1,
                    0,
                    0,
                    0,
                    0,
                    (Math.abs(i) <= 1) ? cyanDust : deepBlueDust
            );
        }
    }

    private boolean hasClearLineOfSight(World world, Location eyeLoc, LivingEntity target) {
        Location targetCenter = target.getLocation().add(0, target.getHeight() * 0.5, 0);
        Vector toTarget = targetCenter.toVector().subtract(eyeLoc.toVector());
        double distance = toTarget.length();
        if (distance <= 0.05) {
            return true;
        }

        RayTraceResult wallCheck = world.rayTraceBlocks(
                eyeLoc,
                toTarget.normalize(),
                distance,
                FluidCollisionMode.NEVER,
                true
        );
        return wallCheck == null || wallCheck.getHitBlock() == null;
    }

    /**
     * Applies damage via Bukkit's event-firing pipeline and verifies via MONITOR listener
     * that the event was NOT cancelled (e.g., by SafeZone/LTZCore/WorldGuard/invulnerability).
     * Returns true ONLY if damage actually landed.
     */
    private boolean applySlashHit(
            Player caster,
            LivingEntity target,
            Vector slashDirection,
            double damageAmount,
            double knockbackStrength,
            double knockbackVertical
    ) {
        // Respect invulnerability frames cleanly before attempting damage
        if (target.getNoDamageTicks() > target.getMaximumNoDamageTicks() / 2) {
            return false;
        }

        this.activeCasterId = caster.getUniqueId();
        this.activeTargetId = target.getUniqueId();
        this.activeDamageCancelled = false;

        try {
            target.damage(damageAmount, caster);
        } finally {
            this.activeCasterId = null;
            this.activeTargetId = null;
        }

        if (this.activeDamageCancelled) {
            return false;
        }

        // Damage succeeded and was not cancelled — apply knockback and impact effects
        Vector horizontal = slashDirection.clone().setY(0);
        if (horizontal.lengthSquared() > 1.0E-4) {
            horizontal.normalize().multiply(knockbackStrength);
        }
        horizontal.setY(knockbackVertical);
        target.setVelocity(target.getVelocity().add(horizontal));

        Location impactLoc = target.getLocation().add(0, target.getHeight() * 0.5, 0);
        World world = target.getWorld();
        world.spawnParticle(Particle.SONIC_BOOM, impactLoc, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.SCULK_SOUL, impactLoc, 10, 0.35, 0.45, 0.35, 0.06);
        world.playSound(impactLoc, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.7f, 1.75f);
        world.playSound(impactLoc, Sound.BLOCK_SCULK_CATALYST_BLOOM, 1.0f, 1.4f);

        return true;
    }

    private void sendCooldownActionBar(Player player, long remainingMillis) {
        double seconds = Math.max(0.1, remainingMillis / 1000.0);
        String formatted = String.format("%.1f", seconds);
        player.sendActionBar(configManager.getMessageComponent(
                "ability.cooldown",
                "&9✦ &bResonant Slash &7Cooldown: &f{seconds}s",
                "{seconds}",
                formatted
        ));
    }
}
