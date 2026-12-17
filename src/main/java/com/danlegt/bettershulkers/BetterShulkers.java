package com.danlegt.bettershulkers;

import com.danlegt.bettershulkers.Events.SafetyEvents;
import com.danlegt.bettershulkers.Events.ShulkerDropEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class BetterShulkers extends JavaPlugin {
    public static BetterShulkers me;
    private SessionManager sessions;
    @Override public void onEnable() {
        me = this;
        saveDefaultConfig();
        sessions = new SessionManager(this);
        getServer().getPluginManager().registerEvents(new ShulkerDropEvent(sessions), this);
        getServer().getPluginManager().registerEvents(new SafetyEvents(sessions), this);
        if (!getConfig().getBoolean("enabled", false))
            getLogger().warning("BetterShulkers opening disabled pending synchronization/death integration verification.");
    }
    @Override public void onDisable() { if (sessions != null) sessions.shutdown(); }
    /** Call on the server thread BEFORE a trade/sync snapshot/transfer. False means abort. */
    public boolean prepareExternalOperation(Player player) { return sessions.prepareExternalOperation(player); }
    public boolean prepareDeath(PlayerDeathEvent event) { return sessions.death(event.getEntity(),event.getKeepInventory(),event.getDrops()); }
    /** Call after the external operation has finished or been safely aborted. */
    public void completeExternalOperation(Player player) { sessions.completeExternalOperation(player); }
}
