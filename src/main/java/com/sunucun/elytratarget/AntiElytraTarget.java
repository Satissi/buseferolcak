package com.sunucun.elytratarget;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class AntiElytraTarget extends JavaPlugin implements Listener {

    private final Map<UUID, Long> lastAttackTime = new HashMap<>();
    private final Map<UUID, Integer> violations = new HashMap<>();

    private long minAttackIntervalMs;
    private int maxViolations;
    private String punishmentCommand;
    private String alertMessage;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("AntiElytraTarget aktif edildi!");
    }

    private void loadSettings() {
        FileConfiguration config = getConfig();
        this.minAttackIntervalMs = config.getLong("min-attack-interval-ms", 150L);
        this.maxViolations = config.getInt("max-violations", 5);
        this.punishmentCommand = config.getString("punishment-command", "kick %player% ElytraTarget tespit edildi!");
        this.alertMessage = config.getString(
                "messages.alert",
                "&8[&cAntiElytra&8] &f%player% &7supheli islem: &e%reason% &8(&c%vl%&8)"
        );
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onElytraAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) {
            return;
        }

        if (!attacker.isGliding()) {
            return;
        }

        if (attacker.hasPermission("antielytratarget.bypass")) {
            return;
        }

        Material weapon = attacker.getInventory().getItemInMainHand().getType();
        if (!weapon.name().endsWith("_SWORD") && !weapon.name().endsWith("_AXE")) {
            return;
        }

        long now = System.currentTimeMillis();
        UUID uuid = attacker.getUniqueId();
        Long previous = lastAttackTime.put(uuid, now);

        if (previous != null && (now - previous) < minAttackIntervalMs) {
            event.setCancelled(true);
            handleViolation(attacker, "Havada asiri hizli vurus (" + (now - previous) + "ms)");
        }
    }

    private void handleViolation(Player player, String reason) {
        int currentVl = violations.getOrDefault(player.getUniqueId(), 0) + 1;
        violations.put(player.getUniqueId(), currentVl);

        if (alertMessage != null && !alertMessage.isEmpty()) {
            String formatted = alertMessage
                    .replace("%player%", player.getName())
                    .replace("%reason%", reason)
                    .replace("%vl%", String.valueOf(currentVl))
                    .replace('&', '§');

            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.isOp() || online.hasPermission("antielytratarget.alerts")) {
                    online.sendMessage(formatted);
                }
            }
            Bukkit.getConsoleSender().sendMessage(formatted);
        }

        if (currentVl >= maxViolations && punishmentCommand != null && !punishmentCommand.isBlank()) {
            String cmd = punishmentCommand.replace("%player%", player.getName());
            ConsoleCommandSender console = Bukkit.getServer().getConsoleSender();
            Bukkit.getScheduler().runTask(this, () -> Bukkit.dispatchCommand(console, cmd));
            violations.put(player.getUniqueId(), 0);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        lastAttackTime.remove(uuid);
        violations.remove(uuid);
    }
}
