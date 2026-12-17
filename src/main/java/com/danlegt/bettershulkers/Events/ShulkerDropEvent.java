package com.danlegt.bettershulkers.Events;
import com.danlegt.bettershulkers.SessionManager;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.PlayerDeathEvent;

public final class ShulkerDropEvent implements Listener {
    private final SessionManager sessions;
    public ShulkerDropEvent(SessionManager sessions) { this.sessions=sessions; }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onShulkerDrop(PlayerDropItemEvent e) {
        Player p=e.getPlayer();
        if(!p.isSneaking() || !p.hasPermission("bettershulkers.shulkerboxaccess") || !SessionManager.isShulker(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        sessions.queueOpen(p,e.getItemDrop().getItemStack());
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void onShulkerInventoryClose(InventoryCloseEvent e) {
        if(e.getPlayer() instanceof Player p) sessions.onClosed(p,e.getInventory());
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) { if(!sessions.death(e.getEntity(),e.getKeepInventory(),e.getDrops())) e.setCancelled(true); }
    @EventHandler(priority=EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) { sessions.quit(e.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onKick(PlayerKickEvent e) { sessions.quit(e.getPlayer()); }
    @EventHandler(priority=EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) { sessions.completeExternalOperation(e.getPlayer()); }
}
