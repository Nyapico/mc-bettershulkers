package com.danlegt.bettershulkers;
import com.danlegt.bettershulkers.Events.SafetyEvents;
import org.bukkit.*;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.persistence.*;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.*;
import java.util.logging.Logger;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
/** Real handlers and commit; Paper objects mocked. Does not establish a live gameplay reproduction. */
public final class SessionSafetyTest {
 static int count;
 static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);count++;}
 static ItemStack item(String id,Material type){
  ItemStack item=mock(ItemStack.class);when(item.getType()).thenReturn(type);when(item.getAmount()).thenReturn(1);when(item.clone()).thenReturn(item);
  BlockStateMeta meta=mock(BlockStateMeta.class);PersistentDataContainer data=mock(PersistentDataContainer.class);
  when(item.hasItemMeta()).thenReturn(true);when(item.getItemMeta()).thenReturn(meta);when(meta.getPersistentDataContainer()).thenReturn(data);
  when(data.get(any(NamespacedKey.class),eq(PersistentDataType.STRING))).thenReturn(id);
  ShulkerBox box=mock(ShulkerBox.class);Inventory stored=mock(Inventory.class);
  when(meta.getBlockState()).thenReturn(box);when(box.getInventory()).thenReturn(stored);when(item.setItemMeta(meta)).thenReturn(true);return item;
 }
 @SuppressWarnings("unchecked") static void add(SessionManager m,SessionManager.Session s)throws Exception{
  Field f=SessionManager.class.getDeclaredField("sessions");f.setAccessible(true);((Map<UUID,SessionManager.Session>)f.get(m)).put(s.owner,s);
 }
 static InventoryClickEvent click(Player p,PlayerInventory bottom,InventoryView view,Inventory top,ClickType type,int button,ItemStack item,boolean lower){
  InventoryClickEvent e=mock(InventoryClickEvent.class);when(e.getWhoClicked()).thenReturn(p);when(e.getView()).thenReturn(view);when(e.getInventory()).thenReturn(top);
  when(e.getClickedInventory()).thenReturn(lower?bottom:top);when(e.getSlot()).thenReturn(12);when(e.getClick()).thenReturn(type);when(e.getHotbarButton()).thenReturn(button);when(e.getCurrentItem()).thenReturn(item);
  when(e.getAction()).thenReturn(InventoryAction.HOTBAR_SWAP);return e;
 }
 static org.mockito.MockedStatic<io.papermc.paper.registry.RegistryAccess> registryMock;
 static org.mockito.MockedStatic<Bukkit> bukkitMock;
 @SuppressWarnings({"rawtypes","unchecked"}) static void initializePaperRegistries() throws Exception {
  var access=mock(io.papermc.paper.registry.RegistryAccess.class);
  registryMock=mockStatic(io.papermc.paper.registry.RegistryAccess.class);
  registryMock.when(io.papermc.paper.registry.RegistryAccess::registryAccess).thenReturn(access);
  org.mockito.stubbing.Answer registryAnswer=invocation->java.lang.reflect.Proxy.newProxyInstance(SessionSafetyTest.class.getClassLoader(),new Class[]{Class.forName("org.bukkit.Registry")},(proxy,method,args)-> {
   if(method.getName().equals("get")) return java.lang.reflect.Proxy.newProxyInstance(SessionSafetyTest.class.getClassLoader(),new Class[]{Class.forName("org.bukkit.inventory.MenuType$Typed")},(menu,m,a)->null);
   if(method.getName().equals("iterator")) return Collections.emptyIterator();
   if(method.getName().equals("stream")) return java.util.stream.Stream.empty();
   return null;
  });
  doAnswer(registryAnswer).when(access).getRegistry(any(Class.class));
  doAnswer(registryAnswer).when(access).getRegistry(any(io.papermc.paper.registry.RegistryKey.class));
 }
 public static void main(String[] args)throws Exception{
  initializePaperRegistries();
  InventoryType boxType=InventoryType.SHULKER_BOX;
  bukkitMock=mockStatic(Bukkit.class);var plugins=mock(org.bukkit.plugin.PluginManager.class);bukkitMock.when(Bukkit::getPluginManager).thenReturn(plugins);
  BetterShulkers plugin=mock(BetterShulkers.class);when(plugin.getName()).thenReturn("BetterShulkers");when(plugin.namespace()).thenReturn("bettershulkers");when(plugin.getLogger()).thenReturn(Logger.getLogger("regression"));when(plugin.getDataFolder()).thenReturn(Files.createTempDirectory("box-evidence").toFile());
  SessionManager manager=new SessionManager(plugin);Player p=mock(Player.class);UUID uuid=UUID.randomUUID();when(p.getUniqueId()).thenReturn(uuid);
  PlayerInventory bottom=mock(PlayerInventory.class);when(p.getInventory()).thenReturn(bottom);when(bottom.getSize()).thenReturn(41);
  Inventory top=mock(Inventory.class);InventoryView view=mock(InventoryView.class);when(p.getOpenInventory()).thenReturn(view);when(view.getTopInventory()).thenReturn(top);when(top.getType()).thenReturn(boxType);when(top.getSize()).thenReturn(27);
  ItemStack source=item("source",Material.SHULKER_BOX);when(bottom.getItemInMainHand()).thenReturn(source);when(bottom.getItem(2)).thenReturn(source);when(bottom.getContents()).thenReturn(new ItemStack[]{source});
  ItemStack diamond=item(null,Material.DIAMOND);ItemStack[] gui=new ItemStack[27];gui[0]=diamond;when(top.getContents()).thenReturn(gui);
  SessionManager.Session session=new SessionManager.Session(uuid,"source",2,top,source);add(manager,session);SafetyEvents safety=new SafetyEvents(manager);
  InventoryClickEvent number=click(p,bottom,view,top,ClickType.NUMBER_KEY,2,null,true);new legacy.SafetyEvents().onMoveOpenedShulkers(number);verify(number,never()).setCancelled(true);check(true,"official number key gap");safety.onMoveOpenedShulkers(number);verify(number).setCancelled(true);check(true,"source number key blocked");
  InventoryClickEvent ordinary=click(p,bottom,view,top,ClickType.LEFT,-1,diamond,true);when(ordinary.getAction()).thenReturn(InventoryAction.MOVE_TO_OTHER_INVENTORY);when(ordinary.isShiftClick()).thenReturn(true);safety.onMoveOpenedShulkers(ordinary);verify(ordinary,never()).setCancelled(true);check(true,"ordinary shift allowed");
  InventoryClickEvent nested=click(p,bottom,view,top,ClickType.LEFT,-1,item("other",Material.RED_SHULKER_BOX),true);when(nested.isShiftClick()).thenReturn(true);safety.onMoveOpenedShulkers(nested);verify(nested).setCancelled(true);check(true,"nested box blocked");
  InventoryClickEvent doubleClick=click(p,bottom,view,top,ClickType.DOUBLE_CLICK,-1,diamond,false);when(doubleClick.getAction()).thenReturn(InventoryAction.COLLECT_TO_CURSOR);safety.onMoveOpenedShulkers(doubleClick);verify(doubleClick).setCancelled(true);check(true,"double click blocked");
  InventoryClickEvent offhand=click(p,bottom,view,top,ClickType.SWAP_OFFHAND,-1,null,false);safety.onMoveOpenedShulkers(offhand);verify(offhand).setCancelled(true);check(true,"offhand blocked");
  InventoryDragEvent drag=mock(InventoryDragEvent.class);when(drag.getWhoClicked()).thenReturn(p);when(drag.getView()).thenReturn(view);when(drag.getRawSlots()).thenReturn(Set.of(30));when(view.convertSlot(30)).thenReturn(2);safety.onDrag(drag);verify(drag).setCancelled(true);check(true,"source drag blocked");
  check(manager.commit(p,session,null),"commit succeeds");BlockStateMeta meta=(BlockStateMeta)source.getItemMeta();Inventory stored=((ShulkerBox)meta.getBlockState()).getInventory();verify(stored).setContents(argThat(items->items[0]==diamond && items.length==27));check(manager.commit(p,session,null),"repeat idempotent");verify(stored,times(1)).setContents(any());check(true,"contents saved exactly once");
  ItemStack other=item("other",Material.SHULKER_BOX);SessionManager.Session moved=new SessionManager.Session(uuid,"source",2,top,source);when(bottom.getItem(2)).thenReturn(other);when(bottom.getItem(15)).thenReturn(source);when(bottom.getContents()).thenReturn(new ItemStack[]{other,source});check(manager.commit(p,moved,null),"unique moved source recovered");verify(bottom).setItem(15,source);
  SessionManager.Session death=new SessionManager.Session(uuid,"source",2,top,source);ItemStack drop=item("source",Material.SHULKER_BOX);check(manager.commit(p,death,new ArrayList<>(List.of(drop))),"death drop saved");verify(drop).setItemMeta(any());
  SessionManager.Session keepDeath=new SessionManager.Session(uuid,"source",2,top,source);add(manager,keepDeath);when(bottom.getContents()).thenReturn(new ItemStack[]{source});ItemStack keepDrop=item("source",Material.SHULKER_BOX);
  check(manager.death(p,true,new ArrayList<>(List.of(keepDrop))),"death updates both candidate representations before later keepInventory policies");verify(keepDrop).setItemMeta(any());check(!manager.active(p),"death session tracked once");
  int colorCount=0;for(Material color:Material.values())if(!color.isLegacy() && (color.name().equals("SHULKER_BOX")||color.name().endsWith("_SHULKER_BOX"))){ItemStack colored=mock(ItemStack.class);when(colored.getType()).thenReturn(color);check(SessionManager.isShulker(colored),"color rejected "+color);colorCount++;}check(colorCount==17,"all 17 box types covered");
  SessionManager.Session duplicate=new SessionManager.Session(uuid,"source",2,top,source);when(bottom.getContents()).thenReturn(new ItemStack[]{source,drop});check(!manager.commit(p,duplicate,null),"duplicate identity refuses save");check(duplicate.state==SessionManager.State.FAILED,"failure frozen");
  java.nio.file.Path restartFolder=Files.createTempDirectory("box-restart");Files.createDirectories(restartFolder.resolve("incidents"));Files.writeString(restartFolder.resolve("incidents/recovery.yml"),"player: "+uuid+"\n");when(plugin.getDataFolder()).thenReturn(restartFolder.toFile());SessionManager restarted=new SessionManager(plugin);check(restarted.failed(p),"incident UUID stays frozen after reload");check(!restarted.close(p),"unresolved incident refuses external snapshot");
  System.out.println("PASS "+count+" assertions: real listeners/commit, mocked Paper objects; live gameplay remains unverified");
 }
}
