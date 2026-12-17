package com.danlegt.bettershulkers;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.configuration.file.YamlConfiguration;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class SessionManager {
    enum State { OPEN, CLOSING, CLOSED, FAILED }
    static final class Session {
        final UUID owner;
        final String id;
        final int slot;
        final Inventory inventory;
        final ItemStack original;
        State state = State.OPEN;
        boolean evidenceWritten;
        Session(UUID owner, String id, int slot, Inventory inventory, ItemStack original) {
            this.owner=owner; this.id=id; this.slot=slot; this.inventory=inventory; this.original=original.clone();
        }
    }
    private final BetterShulkers plugin;
    private final NamespacedKey key;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, UUID> pending = new HashMap<>();
    private final Set<UUID> boundaries = new HashSet<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private boolean stopping, incidentLoadFailed;
    private final Set<UUID> frozen = new HashSet<>();
    public SessionManager(BetterShulkers plugin) {
        this.plugin=plugin; key=new NamespacedKey(plugin,"box_id");
        Path incidents=plugin.getDataFolder().toPath().resolve("incidents");
        if(Files.exists(incidents)) try(var paths=Files.newDirectoryStream(incidents,"*.yml")) {
            for(Path path:paths) {
                YamlConfiguration evidence=new YamlConfiguration(); evidence.load(path.toFile());
                frozen.add(UUID.fromString(evidence.getString("player","")));
            }
        } catch(Exception e) {
            incidentLoadFailed=true; stopping=true;
            plugin.getLogger().severe("Cannot load shulker incident evidence; opening and snapshots refused until administrator review");
        }
    }
    public static boolean isShulker(ItemStack item) {
        return item != null && (item.getType().name().equals("SHULKER_BOX") || item.getType().name().endsWith("_SHULKER_BOX"));
    }
    public boolean active(Player p) { return sessions.containsKey(p.getUniqueId()); }
    public boolean locked(Player p) { return failed(p) || active(p) || pending.containsKey(p.getUniqueId()) || boundaries.contains(p.getUniqueId()); }
    public boolean failed(Player p) { Session s=sessions.get(p.getUniqueId()); return incidentLoadFailed || frozen.contains(p.getUniqueId()) || (s!=null && s.state==State.FAILED); }
    public Inventory inventory(Player p) { Session s=sessions.get(p.getUniqueId()); return s==null ? null : s.inventory; }
    public int sourceSlot(Player p) { Session s=sessions.get(p.getUniqueId()); return s==null ? -1 : s.slot; }
    public boolean sourceItem(Player p, ItemStack item) {
        Session s=sessions.get(p.getUniqueId()); return s!=null && Objects.equals(s.id,id(item));
    }
    private String id(ItemStack item) {
        if (!isShulker(item) || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING);
    }
    public void queueOpen(Player p, ItemStack dropped) {
        UUID uuid=p.getUniqueId();
        if (stopping || p.isDead() || locked(p) || !plugin.getConfig().getBoolean("enabled",false) || !syncAllowsOpen(p)) return;
        long now=System.nanoTime();
        if (now-cooldown.getOrDefault(uuid,0L)<500_000_000L) return;
        cooldown.put(uuid,now);
        int slot=p.getInventory().getHeldItemSlot();
        ItemStack expected=dropped.clone();
        UUID ticket=UUID.randomUUID();
        pending.put(uuid,ticket);
        // A cancelled drop is restored by Paper only after event dispatch. Never copy the dropped entity into the inventory.
        Bukkit.getScheduler().runTask(plugin,()-> {
            if(!pending.remove(uuid,ticket)) return;
            if (stopping || !p.isOnline() || p.isDead() || boundaries.contains(uuid) || active(p) || !syncAllowsOpen(p)) return;
            ItemStack source=p.getInventory().getItem(slot);
            if (p.getInventory().getHeldItemSlot()!=slot || source==null || !source.equals(expected) || source.getAmount()!=1) return;
            open(p,slot,source);
        });
    }
    private boolean inventoryTransactionAllows(Player p) {
        org.bukkit.plugin.Plugin bridge=Bukkit.getPluginManager().getPlugin("MySqlPlayerBridge");
        if(bridge==null) return true;
        try {
            Object handler=bridge.getClass().getField("mySqlConnectionHandler").get(null);
            if(handler==null) return false;
            Object manager=handler.getClass().getMethod("getMySqlDataManager").invoke(handler);
            if(manager==null || Boolean.TRUE.equals(manager.getClass().getMethod("isJoinSyncLocked",UUID.class).invoke(manager,p.getUniqueId()))) return false;
            Object receipts=manager.getClass().getMethod("inventoryReceipts").invoke(manager);
            if(receipts==null || !Integer.valueOf(1).equals(receipts.getClass().getMethod("protocolVersion").invoke(receipts))) return false;
            if(!Boolean.FALSE.equals(receipts.getClass().getMethod("isInventoryTransactionPending",UUID.class).invoke(receipts,p.getUniqueId()))) return false;
            Object config=bridge.getClass().getField("config").get(null);
            if(!(config instanceof org.bukkit.configuration.file.FileConfiguration settings)) return false;
            return !settings.getBoolean("settings.inventory-receipts.enabled",false)
                    || Boolean.TRUE.equals(receipts.getClass().getMethod("schemaReady").invoke(receipts));
        } catch(ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().warning("Inventory transaction barrier unknown; shulker mutation refused: "+e.getClass().getSimpleName());
            return false;
        }
    }
    private boolean syncAllowsOpen(Player p) {
        if(!inventoryTransactionAllows(p)) return false;
        for(org.bukkit.metadata.MetadataValue value:p.getMetadata("xserver:transferring"))
            if(value.getOwningPlugin()!=null && value.getOwningPlugin().getName().equals("XServer") && System.currentTimeMillis()-value.asLong()<30_000L) return false;
        org.bukkit.plugin.Plugin bridge=Bukkit.getPluginManager().getPlugin("MySqlPlayerBridge");
        if(bridge==null) return !plugin.getConfig().getBoolean("require-mpb-boundary",true);
        try {
            // A legacy MPB must not accept openings while its autosave can snapshot an uncommitted box.
            Class.forName("de.lostesburger.mySqlPlayerBridge.Utils.ShulkerBoundary",false,bridge.getClass().getClassLoader());
            Object modules=bridge.getClass().getField("modulesManager").get(null);
            if(modules==null || !Boolean.TRUE.equals(modules.getClass().getField("syncInventory").get(modules))) return false;
            Object handler=bridge.getClass().getField("mySqlConnectionHandler").get(null);
            if(handler==null) return false;
            Object manager=handler.getClass().getMethod("getMySqlDataManager").invoke(handler);
            if(Boolean.TRUE.equals(manager.getClass().getMethod("isJoinSyncLocked",UUID.class).invoke(manager,p.getUniqueId()))) return false;
            Object guard=manager.getClass().getField("versionGuard").get(manager);
            if(Boolean.TRUE.equals(guard.getClass().getMethod("isPending",UUID.class).invoke(guard,p.getUniqueId()))) return false;
            return !Boolean.TRUE.equals(guard.getClass().getMethod("isOwnershipEnabled").invoke(guard))
                    || Boolean.TRUE.equals(guard.getClass().getMethod("isOwned",UUID.class).invoke(guard,p.getUniqueId()));
        } catch(ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().warning("Cannot verify MPB boundary; box opening refused: "+e.getClass().getSimpleName());
            return false;
        }
    }
    private void open(Player p,int slot,ItemStack source) {
        if (!(source.getItemMeta() instanceof BlockStateMeta meta) || !(meta.getBlockState() instanceof ShulkerBox box)) return;
        String id=UUID.randomUUID().toString();
        meta.getPersistentDataContainer().set(key,PersistentDataType.STRING,id);
        source.setItemMeta(meta);
        p.getInventory().setItem(slot,source);
        Inventory inventory=Bukkit.createInventory(null,InventoryType.SHULKER_BOX);
        inventory.setContents(copy(box.getInventory().getContents()));
        Session s=new Session(p.getUniqueId(),id,slot,inventory,source);
        sessions.put(s.owner,s);
        // Register before open so the matching InventoryOpenEvent is permitted.
        p.openInventory(inventory);
        if (p.getOpenInventory().getTopInventory()!=inventory) { sessions.remove(s.owner,s); return; }
        p.playSound(p.getLocation(),Sound.BLOCK_SHULKER_BOX_OPEN,SoundCategory.BLOCKS,1f,1.25f);
    }
    public boolean close(Player p) {
        Session s=sessions.get(p.getUniqueId());
        if (s==null) return !failed(p);
        if (!commit(p,s,null)) return false;
        sessions.remove(s.owner,s);
        if (p.getOpenInventory().getTopInventory()==s.inventory) p.closeInventory();
        p.playSound(p.getLocation(),Sound.BLOCK_SHULKER_BOX_CLOSE,SoundCategory.BLOCKS,1f,1.25f);
        return true;
    }
    public void onClosed(Player p,Inventory inventory) {
        Session s=sessions.get(p.getUniqueId());
        if (s==null || s.inventory!=inventory) return;
        if (commit(p,s,null)) sessions.remove(s.owner,s);
    }
    public boolean death(Player p,boolean keepInventory,List<ItemStack> drops) {
        Session s=sessions.get(p.getUniqueId());
        if (s==null) return !failed(p);
        if(s.state!=State.OPEN || !inventoryTransactionAllows(p)) return false;
        // Update both representations before later keepInventory policies. Never create an item.
        boolean inInventory=false,inDrops=false;
        for(ItemStack item:p.getInventory().getContents()) if(Objects.equals(s.id,id(item))) inInventory=true;
        for(ItemStack item:drops) if(Objects.equals(s.id,id(item))) inDrops=true;
        if(!inInventory && !inDrops) return fail(p,s,"death-source-missing",drops);
        if(inInventory && !commit(p,s,null)) return false;
        if(inDrops) {
            Session dropView=new Session(s.owner,s.id,s.slot,s.inventory,s.original);
            if(!commit(p,dropView,drops)) { s.state=State.FAILED; return false; }
        }
        s.state=State.CLOSED;
        sessions.remove(s.owner,s);
        return true;
    }
    boolean commit(Player p,Session s,List<ItemStack> deathDrops) {
        if (s.state==State.CLOSED) return true;
        if (s.state!=State.OPEN) return false;
        s.state=State.CLOSING;
        List<ItemStack> matching=new ArrayList<>();
        if (deathDrops!=null) {
            for (ItemStack item:deathDrops) if (Objects.equals(s.id,id(item))) matching.add(item);
        } else {
            for (ItemStack item:p.getInventory().getContents()) if (Objects.equals(s.id,id(item))) matching.add(item);
            if (Objects.equals(s.id,id(p.getItemOnCursor()))) matching.add(p.getItemOnCursor());
        }
        if (matching.size()!=1 || matching.getFirst().getAmount()!=1) return fail(p,s,"source-id-count-or-amount",deathDrops);
        ItemStack source=matching.getFirst();
        if (deathDrops==null && !Objects.equals(s.id,id(p.getInventory().getItem(s.slot))))
            plugin.getLogger().warning("Moved source recovered by unique box ID: "+s.owner);
        try {
            if (!(source.getItemMeta() instanceof BlockStateMeta meta) || !(meta.getBlockState() instanceof ShulkerBox box))
                return fail(p,s,"source-meta-invalid",deathDrops);
            ItemStack[] contents=copy(s.inventory.getContents());
            for(ItemStack item:contents) if(isShulker(item)) return fail(p,s,"nested-shulker",deathDrops);
            box.getInventory().setContents(contents);
            meta.setBlockState(box);
            if (!source.setItemMeta(meta)) return fail(p,s,"set-meta-rejected",deathDrops);
            // Bukkit inventory reads are not assumed to be live references.
            if (deathDrops==null) {
                for(int i=0;i<p.getInventory().getSize();i++) if(Objects.equals(s.id,id(p.getInventory().getItem(i)))) {
                    p.getInventory().setItem(i,source); break;
                }
                if (Objects.equals(s.id,id(p.getItemOnCursor()))) p.setItemOnCursor(source);
            }
            s.state=State.CLOSED;
            return true;
        } catch(RuntimeException e) { return fail(p,s,"commit-exception-"+e.getClass().getSimpleName(),deathDrops); }
    }
    private boolean fail(Player p,Session s,String reason,List<ItemStack> drops) {
        s.state=State.FAILED;
        frozen.add(s.owner);
        plugin.getLogger().severe("Shulker session frozen: player="+s.owner+" session="+s.id+" reason="+reason);
        // Evidence only; never automatically restore or create a box. No user database.
        if(!s.evidenceWritten) try {
            YamlConfiguration evidence=new YamlConfiguration();
            evidence.set("player",s.owner.toString()); evidence.set("session",s.id); evidence.set("source-slot",s.slot); evidence.set("reason",reason);
            evidence.set("original",s.original); evidence.set("gui",Arrays.asList(copy(s.inventory.getContents())));
            evidence.set("player-inventory",Arrays.asList(copy(p.getInventory().getContents()))); evidence.set("cursor",p.getItemOnCursor());
            if(drops!=null) evidence.set("death-drops",drops);
            Path directory=plugin.getDataFolder().toPath().resolve("incidents"); Files.createDirectories(directory);
            Files.writeString(directory.resolve(s.id+".yml"),evidence.saveToString(),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
            s.evidenceWritten=true;
        } catch(Exception e) { plugin.getLogger().severe("Incident evidence write failed: "+e.getClass().getSimpleName()+" session="+s.id); }
        p.sendMessage("§c箱の保存を確認できないため操作を停止しました。管理者へ連絡してください。");
        return false;
    }
    public boolean prepareExternalOperation(Player p) {
        if(!Bukkit.isPrimaryThread()) throw new IllegalStateException("Must run before snapshot on server thread");
        boundaries.add(p.getUniqueId()); pending.remove(p.getUniqueId());
        return close(p);
    }
    public void completeExternalOperation(Player p) {
        if(!Bukkit.isPrimaryThread()) throw new IllegalStateException("Must release boundary on server thread");
        boundaries.remove(p.getUniqueId());
    }
    public void quit(Player p) { prepareExternalOperation(p); cooldown.remove(p.getUniqueId()); }
    public void shutdown() {
        stopping=true;
        for(Player p:Bukkit.getOnlinePlayers()) prepareExternalOperation(p);
        // Failed sessions remain preserved in incidents, never treated as a successful commit.
        pending.clear();
    }
    static ItemStack[] copy(ItemStack[] source) {
        ItemStack[] result=new ItemStack[source.length];
        for(int i=0;i<source.length;i++) result[i]=source[i]==null?null:source[i].clone();
        return result;
    }
}
