# BetterShulkers 1.2.5-safe.1 ()

MIT fork of JustKato/BetterShulkers. Upstream source was obtained at
9a04db258c4868d86bdb0dc8bba3fa2b73f29359; its Java files match the v1.2.5
version commit 9d4ccf731e7831343dd6a14edb3ac2d33129fdc9. Original LICENSE is included.
Original bStats telemetry is omitted; no additional runtime dependency or user database.

Operation remains sneak + drop the main-hand box. No command or fee was added.
The original plugin does not define /shulker. 27 slots, one active box per player,
500ms opening cooldown, existing bettershulkers.shulkerboxaccess permission.

Source hotbar slot plus a session UUID in bettershulkers:box_id identifies the
original item. Source movement, number-key/offhand swap, drag, double-click
collection, placement and creative editing are locked only during this session.
Normal Shift transfer of ordinary contents remains allowed; nested boxes are rejected.
A cancelled drop is allowed to finish restoration before opening on the next tick.
Another GUI or player command commits and closes the active box first.

Commit validates that exactly one source box exists and that its amount is 1.
A uniquely identifiable source moved by another plugin may be recovered within
that player's inventory; zero/multiple source IDs are never replaced by a new item.
Failed commits freeze the session, keep recovery evidence in plugins/BetterShulkers/
incidents/<session>.yml, and refuse further inventory clicks/GUI/commands and MPB
snapshots. Unresolved incident UUIDs stay frozen across plugin restart. Evidence is
not an automatic restoration system; an administrator must reconcile item totals
and archive resolved incident evidence after investigation.

Death updates both the actual inventory and already-materialized matching drop
objects before later keepInventory decisions. On failure Paper's cancellable
death event is cancelled, and DeathEscrow capture is aborted. Quit/kick/disable
commit and close; MPB's patched InventoryDataManager calls ShulkerBoundary at its
actual NBT snapshot, so ordering does not rely only on QuitEvent priority.

Public integration signatures:
- boolean prepareExternalOperation(Player): server thread, close/commit, abort on false.
- void completeExternalOperation(Player): server thread, release after snapshot/operation.
- boolean prepareDeath(PlayerDeathEvent): check actual death source and drop representations.

also changes MySqlPlayerBridge InventoryDataManager and adds
Utils/ShulkerBoundary, and changes DeathEscrow CaptureListener. Deploy all three
candidate plugins together. MPB snapshots are serialized on Paper's server thread,
then existing workers write the immutable string to the DB. Off-thread callers
wait at most 2s; timeout/interruption cancels the scheduled snapshot and aborts
saving, without a stale-state fallback. The main thread never waits for this worker.
Folia with this fork is deliberately rejected by the boundary.
Database write errors propagate after existing MPB error evidence is preserved when
BetterShulkers is installed, so XServer gated flush cannot claim success on an
Inventory SQL failure. This is not a general durable transaction receipt API and
does not prove database readback or transfer-destination application.
Opening requires the patched MPB boundary class, inventory sync enabled, no join-sync lock, and a loaded
owned session (when MPB ownership is enabled). XServer transfer metadata within
30s prevents another open while a transfer is pending. XServer must keep
bridge-flush.enabled/required true and include the inventory module.

Build with Java 21 against the local Paper 1.21.8 API using build.sh under
flock /tmp/minecraft-build.lock. Override BUILD_OUT and BUILD_DIST for an
isolated build.


