package com.danlegt.bettershulkers.Events;
import com.danlegt.bettershulkers.SessionManager;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.block.BlockPlaceEvent;

public final class SafetyEvents implements Listener {
    private final SessionManager sessions;
    public SafetyEvents(SessionManager sessions) { this.sessions=sessions; }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onMoveOpenedShulkers(InventoryClickEvent e) {
        if(!(e.getWhoClicked() instanceof Player p)) return;
        if(sessions.failed(p)) { e.setCancelled(true); return; }
        if(!sessions.active(p)) return;
        if(sessions.failed(p) || e.getView().getTopInventory()!=sessions.inventory(p)) { e.setCancelled(true); return; }
        int source=sessions.sourceSlot(p);
        boolean bottom=e.getClickedInventory()==p.getInventory();
        if((bottom && e.getSlot()==source) || sessions.sourceItem(p,e.getCurrentItem()) || sessions.sourceItem(p,e.getCursor())
           || e.getAction()==InventoryAction.COLLECT_TO_CURSOR || e.getClick()==ClickType.SWAP_OFFHAND
           || (e.getClick()==ClickType.NUMBER_KEY && e.getHotbarButton()==source)
           || e instanceof InventoryCreativeEvent) { e.setCancelled(true); return; }
        boolean top=e.getClickedInventory()==e.getView().getTopInventory();
        if((top && SessionManager.isShulker(e.getCursor()))
           || (bottom && e.isShiftClick() && SessionManager.isShulker(e.getCurrentItem()))
           || (top && e.getClick()==ClickType.NUMBER_KEY && SessionManager.isShulker(p.getInventory().getItem(e.getHotbarButton())))) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onDrag(InventoryDragEvent e) {
        if(!(e.getWhoClicked() instanceof Player p)) return;
        if(sessions.failed(p)) { e.setCancelled(true); return; }
        if(!sessions.active(p)) return;
        if(sessions.failed(p) || e.getView().getTopInventory()!=sessions.inventory(p)) { e.setCancelled(true); return; }
        for(int raw:e.getRawSlots()) {
            if(raw>=e.getView().getTopInventory().getSize() && e.getView().convertSlot(raw)==sessions.sourceSlot(p)) {e.setCancelled(true);return;}
            if(raw<e.getView().getTopInventory().getSize() && SessionManager.isShulker(e.getOldCursor())) {e.setCancelled(true);return;}
        }
        if(sessions.sourceItem(p,e.getOldCursor())) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onDrop(PlayerDropItemEvent e) { if(sessions.locked(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onHeld(PlayerItemHeldEvent e) { if(sessions.locked(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onSwap(PlayerSwapHandItemsEvent e) { if(sessions.locked(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onPlace(BlockPlaceEvent e) { if(sessions.locked(e.getPlayer()) && SessionManager.isShulker(e.getItemInHand())) e.setCancelled(true); }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void onOtherOpen(InventoryOpenEvent e) {
        if(!(e.getPlayer() instanceof Player p)) return;
        if(sessions.failed(p) || (sessions.active(p) && e.getInventory()!=sessions.inventory(p) && !sessions.close(p))) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if(sessions.failed(e.getPlayer()) || (sessions.active(e.getPlayer()) && !sessions.close(e.getPlayer()))) e.setCancelled(true);
    }
}
