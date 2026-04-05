package com.tcoded.autoshutdown;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class AutoShutdown extends JavaPlugin implements Listener {
    private static final long DEFAULT_INACTIVE_MINUTES = 60L;
    private static final String DEV_SYSTEM_PROPERTY = "isdev";
    private static final List<String> DEFAULT_CONSOLE_COMMAND_PREFIXES = List.of(
        "git",
        "hemnu",
        "hypingmenu",
        "plugman"
    );

    private final AtomicLong lastActivityTime = new AtomicLong();
    private volatile long maxInactiveTimeMillis;
    private volatile List<String> consoleCommandPrefixes = DEFAULT_CONSOLE_COMMAND_PREFIXES;
    private ScheduledTask inactivityTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        // Require system prop
        if (!isDevModeEnabled()) return;

        this.lastActivityTime.set(System.currentTimeMillis());
        getServer().getPluginManager().registerEvents(this, this);
        this.inactivityTask = getServer().getAsyncScheduler().runAtFixedRate(
            this,
            task -> checkInactivity(),
            60L,
            60L,
            TimeUnit.SECONDS
        );
    }

    @Override
    public void onDisable() {
        if (this.inactivityTask != null) {
            this.inactivityTask.cancel();
            this.inactivityTask = null;
        }
    }

    @EventHandler
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        markActivity();
    }

    @EventHandler
    public void onPlayerHeadRotation(PlayerMoveEvent event) {
        if (hasHeadRotation(event.getFrom(), event.getTo())) {
            markActivity();
        }
    }

    @EventHandler
    public void onServerCommand(ServerCommandEvent event) {
        String command = event.getCommand().toLowerCase(Locale.ROOT);
        for (String prefix : this.consoleCommandPrefixes) {
            if (command.startsWith(prefix)) {
                markActivity();
                return;
            }
        }
    }

    private void loadSettings() {
        long inactiveMinutes = getConfig().getLong("max-inactive-minutes", DEFAULT_INACTIVE_MINUTES);
        if (inactiveMinutes <= 0L) {
            inactiveMinutes = DEFAULT_INACTIVE_MINUTES;
        }

        List<String> configuredPrefixes = getConfig().getStringList("console-command-prefixes")
            .stream()
            .map(prefix -> prefix.toLowerCase(Locale.ROOT).trim())
            .filter(prefix -> !prefix.isEmpty())
            .toList();
        if (configuredPrefixes.isEmpty()) {
            configuredPrefixes = DEFAULT_CONSOLE_COMMAND_PREFIXES;
        }

        this.maxInactiveTimeMillis = TimeUnit.MINUTES.toMillis(inactiveMinutes);
        this.consoleCommandPrefixes = configuredPrefixes;
    }

    private void checkInactivity() {
        long inactiveForMillis = System.currentTimeMillis() - this.lastActivityTime.get();
        if (inactiveForMillis < this.maxInactiveTimeMillis) {
            return;
        }

        getServer().getGlobalRegionScheduler().execute(this, () -> {
            long currentInactiveForMillis = System.currentTimeMillis() - this.lastActivityTime.get();
            if (currentInactiveForMillis < this.maxInactiveTimeMillis) {
                return;
            }

            getLogger().info("Maximum inactivity reached. Shutting down the server.");
            getServer().shutdown();
        });
    }

    private void markActivity() {
        this.lastActivityTime.set(System.currentTimeMillis());
    }

    private boolean isDevModeEnabled() {
        return "true".equalsIgnoreCase(System.getProperty(DEV_SYSTEM_PROPERTY));
    }

    private boolean hasHeadRotation(Location from, Location to) {
        return to != null && (from.getYaw() != to.getYaw() || from.getPitch() != to.getPitch());
    }
}
