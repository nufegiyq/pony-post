package ponypost;
import java.util.*;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.SkullMeta;
import ponypost.Parcels.*;

/** Choosing who a parcel is for, packing it, and handing it over. Ordinary chest windows, so both games can use them. */
public class Counter implements Listener {
    private static final class Window implements InventoryHolder {
        Inventory inv; Parcel parcel; int size; final Map<Integer, OfflinePlayer> people = new HashMap<>(); boolean done, saving;
        @Override public Inventory getInventory() { return inv; }
    }
    private final PonyPostPlugin plugin; private final Parcels post; private final Map<UUID, Window> packing = new HashMap<>();
    public Counter(PonyPostPlugin plugin, Parcels post) { this.plugin = plugin; this.post = post; }
    public boolean busy() { return !packing.isEmpty(); }
    static Component text(String s) { return Component.text(s, NamedTextColor.GOLD); }
    private void later(Runnable r) { Bukkit.getScheduler().runTask(plugin, r); }

    // ---- who is it for? ----
    public void choose(Player p, int size) {
        Window w = new Window(); w.size = size; w.inv = Bukkit.createInventory(w, 54, Component.text("Who is it for?"));
        List<OfflinePlayer> who = new ArrayList<>();
        for (OfflinePlayer o : Bukkit.getOfflinePlayers()) if (o.getName() != null && (o.isOnline() || o.hasPlayedBefore()) && (!Bukkit.hasWhitelist() || o.isWhitelisted()) && (!o.getUniqueId().equals(p.getUniqueId()) || p.isOp())) who.add(o);
        who.sort(Comparator.comparing((OfflinePlayer o) -> !o.isOnline()).thenComparing(o -> o.getName().toLowerCase(Locale.ROOT)));
        if (who.isEmpty()) { p.sendMessage(text("There is nobody else to send a parcel to yet.")); return; }
        for (int i = 0; i < Math.min(54, who.size()); i++) {
            OfflinePlayer o = who.get(i); ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            head.editMeta(SkullMeta.class, m -> { m.setOwningPlayer(o); m.displayName(Component.text(o.getName(), NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)); m.lore(List.of(Component.text(o.getUniqueId().equals(p.getUniqueId()) ? "That's you (for testing)" : o.isOnline() ? "Playing now" : "Away. We'll keep it safe", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false))); });
            w.inv.setItem(i, head); w.people.put(i, o);
        }
        p.openInventory(w.inv);
    }
    private void pack(Player p, OfflinePlayer to, int size) {
        Window w = new Window(); w.size = size; w.parcel = post.create(p.getUniqueId(), p.getName(), to.getUniqueId(), to.getName());
        w.inv = Bukkit.createInventory(w, size, Component.text("Parcel for " + to.getName()));
        if (p.openInventory(w.inv) == null) return;
        packing.put(p.getUniqueId(), w);
        p.sendMessage(text("Put in what you want to send to " + to.getName() + ", then close the window. Changed your mind? Take it all out again first."));
    }

    // ---- while it is being packed ----
    @EventHandler(priority = EventPriority.HIGHEST) public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Window w) || !(e.getWhoClicked() instanceof Player p)) return;
        if (w.parcel == null) { e.setCancelled(true); OfflinePlayer o = e.getRawSlot() < 54 ? w.people.get(e.getRawSlot()) : null; if (o != null && !w.done) { w.done = true; later(() -> pack(p, o, w.size)); } }
        else changed(p, w);
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Window w) || !(e.getWhoClicked() instanceof Player p)) return;
        if (w.parcel == null) e.setCancelled(true); else changed(p, w);
    }
    private void changed(Player p, Window w) { if (w.saving) return; w.saving = true; later(() -> { w.saving = false; if (!w.done) keep(p, w); }); }
    private static List<ItemStack> contents(Window w) { List<ItemStack> l = new ArrayList<>(); for (ItemStack i : w.inv.getContents()) if (i != null && !i.isEmpty()) l.add(i.clone()); return l; }
    /** After every change: whatever is in the window or held by the cursor is on disk, in the parcel or in the player's own file. */
    private void keep(Player p, Window w) {
        List<ItemStack> now = contents(w), before = w.parcel.items; ItemStack hand = p.getOpenInventory().getCursor(); if (hand != null && !hand.isEmpty()) now.add(hand.clone());
        if (now.equals(before)) return;
        try {
            if (!now.containsAll(before)) {        // something went back to the player: keep both until their own file has it
                List<ItemStack> both = new ArrayList<>(before); both.addAll(now); w.parcel.items = both; post.save(w.parcel); p.saveData();
                w.parcel.items = now; if (now.isEmpty()) post.delete(w.parcel); else post.save(w.parcel);
            } else { w.parcel.items = now; post.save(w.parcel); p.saveData(); }
        } catch (Exception x) { failed(p, w, x); }
    }
    private void failed(Player p, Window w, Exception x) {
        plugin.getLogger().log(Level.SEVERE, "Could not save a parcel, so its things go back to the player", x);
        w.done = true; packing.remove(p.getUniqueId()); List<ItemStack> back = contents(w); w.inv.clear();
        for (ItemStack rest : p.getInventory().addItem(back.toArray(new ItemStack[0])).values()) p.getWorld().dropItem(p.getLocation(), rest);
        p.saveData(); post.delete(w.parcel); later(() -> { if (p.getOpenInventory().getTopInventory().equals(w.inv)) p.closeInventory(); });
        p.sendMessage(text("Sorry, the post room is having trouble. You have everything back."));
    }

    // ---- closing it sends it ----
    @EventHandler public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof Window w && w.parcel != null && e.getPlayer() instanceof Player p) finish(p, w, e.getView(), e.getReason() == InventoryCloseEvent.Reason.PLAYER);
    }
    private void finish(Player p, Window w, InventoryView view, boolean send) {
        if (w.done) return;
        ItemStack hand = view.getCursor(); boolean holding = hand != null && !hand.isEmpty(); List<ItemStack> now = contents(w);
        if (holding) {                              // whatever is still on the cursor was never put in the parcel
            view.setCursor(null);
            if (send) { for (ItemStack rest : p.getInventory().addItem(hand.clone()).values()) now.add(rest); p.saveData(); } else now.add(hand.clone());
        }
        w.parcel.items = now;
        if (now.isEmpty()) { w.done = true; packing.remove(p.getUniqueId()); p.saveData(); post.delete(w.parcel); if (send) p.sendMessage(text("Nothing to send. Maybe next time.")); return; }
        if (send) w.parcel.state = State.WAITING; else Parcels.giveBack(w.parcel);
        try { post.save(w.parcel); } catch (Exception x) { failed(p, w, x); return; }
        w.done = true; packing.remove(p.getUniqueId()); w.inv.clear();
        p.saveData(); post.note(send ? "SENT" : "RETURNING, packing was interrupted", w.parcel);
        if (send) { boolean here = Bukkit.getPlayer(w.parcel.to) != null; p.sendMessage(text("Packed up! " + (here ? "Toffee and Thistle will take it to " + w.parcel.toName + " now." : "Toffee and Thistle will keep it safe until " + w.parcel.toName + " is back."))); plugin.packed(p); }
    }
    /** The server is stopping: anything half packed goes back to its sender. */
    public void shutdown() {
        for (var e : new ArrayList<>(packing.entrySet())) { Player p = Bukkit.getPlayer(e.getKey()); if (p != null) { finish(p, e.getValue(), p.getOpenInventory(), false); p.closeInventory(); } }
    }

    // ---- handing it over ----
    /** Gives a player their next parcel. Their own file is saved before the parcel is marked as delivered. */
    public boolean receive(Player p) {
        List<Parcel> mine = post.waitingFor(p.getUniqueId());
        if (mine.isEmpty()) return false;
        Parcel q = mine.get(0); int had = q.items.stream().mapToInt(ItemStack::getAmount).sum();
        List<ItemStack> rest = new ArrayList<>(p.getInventory().addItem(q.items.stream().map(ItemStack::clone).toArray(ItemStack[]::new)).values());
        int left = rest.stream().mapToInt(ItemStack::getAmount).sum();
        if (left == had) { p.sendMessage(text("Your pockets are full. Make some room, then tap again.")); return true; }
        p.saveData();
        Component list = Component.empty(); boolean first = true;
        for (ItemStack i : q.items) { if (!first) list = list.append(Component.text(", ")); first = false; list = list.append(Component.text(i.getAmount() + " ")).append(i.effectiveName()); }
        post.note(left > 0 ? "PARTLY DELIVERED, " + left + " still to come" : "DELIVERED", q);
        q.items = rest; if (left == 0) q.state = State.DELIVERED;
        try { post.save(q); } catch (Exception x) { plugin.getLogger().log(Level.SEVERE, "Parcel " + q.shortId() + " was handed over, but that could not be saved. It may arrive twice after a restart.", x); }
        p.sendMessage(text(q.returned ? "Here are your things back: " : "From " + q.fromName + ": ").append(list.color(NamedTextColor.WHITE)));
        if (left > 0) p.sendMessage(text("Not everything fitted. Make some room, then tap again for the rest.")); else if (mine.size() > 1) p.sendMessage(text("There is more for you. Tap again!"));
        if (left == 0) { if (q.returned) post.delete(q); else { Player from = Bukkit.getPlayer(q.from); if (from != null) thank(from); } }
        return true;
    }
    /** Tells a sender which of their parcels have arrived. */
    public void thank(Player p) {
        for (Parcel q : new ArrayList<>(post.all())) if (q.state == State.DELIVERED && q.from.equals(p.getUniqueId())) { p.sendMessage(text(q.toName + " got your parcel!")); post.delete(q); }
    }
}
