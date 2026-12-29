package ponypost;
import com.sun.net.httpserver.HttpServer;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.io.*;
import java.net.InetSocketAddress;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.geyser.api.GeyserApi;

/** A pony and a donkey who carry parcels between players. There is one of each, so they do one visit at a time. */
public class PonyPostPlugin extends JavaPlugin implements Listener {
    private static final UUID PACK = UUID.fromString("5e0c7d34-8b1f-4f7e-a6d2-91c3b05f7e48");
    private static final int PORT = Integer.getInteger("ponypost.port", 8775);        // only used with java-pack-url: local, and only reachable from this computer
    private final class Animal { Mob mob; PonyBody body; int rest = 40; boolean toffee; }
    private final Map<UUID, String> ids = new ConcurrentHashMap<>();
    private final Set<UUID> hasPack = new HashSet<>();
    private final List<Animal> herd = new ArrayList<>();
    private final Map<String, PonyRig> rigs = new HashMap<>();
    private final Random random = new Random();
    private HttpServer web; private byte[] pack, hash; private volatile String packUrl; private UUID friend; private boolean stay; private int ticks;
    private enum Phase { COMING, HERE, LEAVING }
    private Phase phase = Phase.HERE; private int phaseTicks, idle; private boolean kept, called;      // kept: an operator is looking at them, so they don't wander off by themselves
    private final Set<UUID> calls = new LinkedHashSet<>(); private final Map<UUID, Integer> notBefore = new HashMap<>(), lastTap = new HashMap<>();
    private Parcels post; private Counter counter;

    @Override public void onEnable() {
        saveDefaultConfig();
        try (InputStream r = getResource("rig.txt"); InputStream z = getResource("ponypost-java.zip")) {
            List<String> lines = new BufferedReader(new InputStreamReader(r)).lines().toList();
            for (String who : List.of("toffee", "thistle")) rigs.put(who, new PonyRig(who, lines));
            pack = z.readAllBytes(); hash = MessageDigest.getInstance("SHA-1").digest(pack);
            post = new Parcels(getDataFolder().toPath(), getLogger()); counter = new Counter(this, post);
        } catch (Exception e) { throw new IllegalStateException("Could not start PonyPost", e); }
        System.getProperties().put("ponypost.ids", ids);     // the Geyser extension reads this
        getServer().getPluginManager().registerEvents(this, this); getServer().getPluginManager().registerEvents(counter, this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 20, 1); checkPack();
        getLogger().info("Ready: toffee " + pieces("toffee") + " pieces, thistle " + pieces("thistle") + " pieces, " + post.all().size() + " parcels in the post room" + (post.unreadable > 0 ? ", " + post.unreadable + " UNREADABLE" : ""));
    }
    private long pieces(String w) { return rigs.get(w).bones.stream().filter(PonyRig.Bone::solid).count(); }
    @Override public void onDisable() { if (counter != null) counter.shutdown(); if (web != null) web.stop(0); remove(); System.getProperties().remove("ponypost.ids"); }

    private void remove() { friend = null; kept = called = false; for (Animal a : herd) { a.body.remove(); ids.remove(a.mob.getUniqueId()); a.mob.remove(); } herd.clear(); }
    /** Brings both of them to a player, from a little way off. */
    private boolean come(Player p, int from) {
        List<Location> spots = new ArrayList<>();
        double f = Math.toRadians(p.getLocation().getYaw() + 90);
        for (int away = from; away >= 3 && spots.size() < 2; away -= 2) for (double turn = 0; turn < 6.3 && spots.size() < 2; turn += .5) {
            double at = f + (((int) (turn * 2)) % 2 == 0 ? turn / 2 : -turn / 2) + .35;
            Location g = ground(p.getLocation().add(Math.cos(at) * away, 0, Math.sin(at) * away), 6);
            if (g != null && spots.stream().noneMatch(s -> s.distanceSquared(g) < 4)) spots.add(g);
        }
        if (spots.size() < 2) return false;
        remove(); friend = p.getUniqueId(); stay = false; idle = 0; go(from > 5 ? Phase.COMING : Phase.HERE);
        herd.add(make(spots.get(0), true, p)); herd.add(make(spots.get(1), false, p));
        Bukkit.getOnlinePlayers().forEach(this::reveal);
        for (Animal a : herd) a.mob.getWorld().playSound(a.mob.getLocation(), Sound.BLOCK_BELL_USE, .35f, 1.9f);
        return true;
    }
    private void go(Phase p) { phase = p; phaseTicks = 0; }
    private void poof() { for (Animal a : herd) a.mob.getWorld().spawnParticle(Particle.POOF, a.mob.getLocation().add(0, .8, 0), 12, .4, .4, .4, .02); remove(); }
    private Animal make(Location at, boolean toffee, Player p) {
        Animal a = new Animal(); a.toffee = toffee;
        at.setDirection(p.getLocation().toVector().subtract(at.toVector())); at.setPitch(0);
        java.util.function.Consumer<AbstractHorse> set = h -> {
            ids.put(h.getUniqueId(), toffee ? "toffee" : "thistle");       // before any player is told about it
            h.setVisibleByDefault(false); h.setAdult(); h.setPersistent(false); h.setRemoveWhenFarAway(false); h.setSilent(true); h.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).setBaseValue(.225); h.addScoreboardTag("ponypost_animal");
        };
        a.mob = toffee ? at.getWorld().spawn(at, Horse.class, h -> { set.accept(h); h.setColor(Horse.Color.BROWN); h.setStyle(Horse.Style.NONE); }) : at.getWorld().spawn(at, Donkey.class, set::accept);
        Bukkit.getMobGoals().removeAllGoals(a.mob);
        a.body = new PonyBody(a.mob, rigs.get(toffee ? "toffee" : "thistle"));
        return a;
    }

    // ---- who sees which body ----
    private static boolean bedrock(Player p) { return Bukkit.getPluginManager().isPluginEnabled("Geyser-Spigot") && Phone.uses(p); }
    private static final class Phone { static boolean uses(Player p) { return GeyserApi.api().connectionByUuid(p.getUniqueId()) != null; } }
    private void reveal(Player p) {
        boolean pieces = !bedrock(p) && hasPack.contains(p.getUniqueId());
        for (Animal a : herd) if (pieces) { p.hideEntity(this, a.mob); a.body.show(this, p); } else { a.body.hide(this, p); p.showEntity(this, a.mob); }
    }
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer(); hasPack.remove(p.getUniqueId()); reveal(p); notBefore.put(p.getUniqueId(), ticks + 200);
        getServer().getScheduler().runTaskLater(this, () -> { if (p.isOnline()) counter.thank(p); }, 100);
        offerPack(p);
    }
    private void offerPack(Player p) { String url = packUrl; if (url != null && !bedrock(p)) p.addResourcePack(PACK, url, hash, "This lets you see Toffee the pony and Thistle the donkey properly.", false); }
    /** Java players are only sent to the address if it holds exactly the pack this plugin was built with. Until then they see a plain horse and donkey. */
    private void checkPack() {
        String set = getConfig().getString("java-pack-url"), url = set == null ? "" : set.trim(); packUrl = null;
        if (web != null) { web.stop(0); web = null; }
        if (url.isEmpty()) { getLogger().info("No java-pack-url, so Java players see a plain horse and donkey"); return; }
        if (url.equals("local")) try {
            web = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 0);
            web.createContext("/ponypost.zip", x -> { x.getResponseHeaders().set("Content-Type", "application/zip"); x.sendResponseHeaders(200, pack.length); try (OutputStream o = x.getResponseBody()) { o.write(pack); } }); web.start();
            url = "http://127.0.0.1:" + PORT + "/ponypost.zip";
        } catch (IOException e) { getLogger().warning("Could not serve the Java pack: " + e.getMessage()); return; }
        String at = url;
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            String wrong;
            try (var http = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(15)).build()) {
                var r = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(at)).timeout(java.time.Duration.ofSeconds(30)).build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
                wrong = r.statusCode() != 200 ? "it answered " + r.statusCode() : Arrays.equals(r.body(), pack) ? null : "it holds a different file";
            } catch (Exception e) { wrong = e.getClass().getSimpleName() + " " + e.getMessage(); }
            String why = wrong; if (!isEnabled()) return;
            getServer().getScheduler().runTask(this, () -> {
                if (why == null) { packUrl = at; getLogger().info("Java pack checked and ready"); Bukkit.getOnlinePlayers().stream().filter(p -> !hasPack.contains(p.getUniqueId())).forEach(this::offerPack); }
                else getLogger().warning("Java pack not used: " + why + ". Java players see a plain horse and donkey. Fix it, then type: ponies pack");
            });
        });
    }
    @EventHandler public void onPack(PlayerResourcePackStatusEvent e) {
        if (!PACK.equals(e.getID())) return;
        getLogger().info("Java pack: " + e.getStatus());
        if (e.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) { hasPack.add(e.getPlayer().getUniqueId()); reveal(e.getPlayer()); }
    }

    // ---- every tick ----
    private void tick() {
        ticks++;
        if (ticks % 20 == 0) dispatch();
        if (herd.isEmpty()) return;
        if (herd.stream().anyMatch(a -> !a.mob.isValid())) { getLogger().info("One of them is gone, so both leave"); remove(); return; }
        Player p = friend == null ? null : Bukkit.getPlayer(friend); phaseTicks++; idle++;
        if (p == null || p.getWorld() != herd.get(0).mob.getWorld()) { poof(); return; }
        for (Animal a : herd) {
            Player near = null; double best = 14 * 14;
            for (Player q : a.mob.getWorld().getPlayers()) { double d = q.getLocation().distanceSquared(a.mob.getLocation()); if (d < best && q.getGameMode() != GameMode.SPECTATOR) { best = d; near = q; } }
            boolean moving = a.mob.getPathfinder().hasPath();
            a.body.tick(near);
            if (!moving && near != null && ticks % 2 == 0) a.mob.lookAt(near);
            if (random.nextInt(900) == 0) voice(a, .5f);
            if (phase == Phase.HERE) potter(a, p, moving);
        }
        if (phase == Phase.COMING) coming(p);
        else if (phase == Phase.LEAVING) { if (phaseTicks > 140 || phaseTicks > 20 && herd.stream().noneMatch(a -> a.mob.getPathfinder().hasPath())) poof(); }
        else if (!stay && !counter.busy() && ticks % 20 == 0) {
            boolean forFriend = !post.waitingFor(friend).isEmpty();
            if (!kept && idle > (forFriend ? 2400 : 1800) || idle > 400 && !forFriend && next() != null) leave(p);
        }
    }
    private void coming(Player p) {
        boolean all = true;
        for (Animal a : herd) {
            double d = a.mob.getLocation().distance(p.getLocation());
            if (d < 3.5) { a.mob.getPathfinder().stopPathfinding(); continue; }
            all = false;
            if (phaseTicks % 15 == 1) a.mob.getPathfinder().moveTo(p.getLocation(), 1.35);
        }
        if (!all && phaseTicks < 260) return;
        for (Animal a : herd) if (a.mob.getLocation().distance(p.getLocation()) > 7) for (int i = 0; i < 16; i++) {      // no way through on foot
            Location g = ground(p.getLocation().add(Math.cos(i * .8) * 3, 0, Math.sin(i * .8) * 3), 4);
            if (g != null && herd.stream().noneMatch(o -> o != a && o.mob.getLocation().distanceSquared(g) < 3)) { a.mob.teleport(g); break; }
        }
        go(Phase.HERE); idle = 0; greet(p);
    }
    private void greet(Player p) {
        List<Parcels.Parcel> mine = post.waitingFor(p.getUniqueId());
        for (Animal a : herd) voice(a, .8f);
        if (!mine.isEmpty()) p.sendMessage(Counter.text(mine.get(0).returned ? "Toffee and Thistle have brought your things back. Tap either of them to take them." : (mine.size() > 1 ? mine.size() + " parcels for you! The first is" : "A parcel for you,") + " from " + mine.get(0).fromName + ". Tap either of them to take it."));
        else if (called) p.sendMessage(Counter.text("Sending something? Hold any item and tap Toffee the pony for a small parcel, or Thistle the donkey for a big one."));
    }
    private void potter(Animal a, Player p, boolean moving) {
        if (moving || stay || --a.rest > 0) return;
        double d = p.getLocation().distance(a.mob.getLocation());
        boolean close = idle < 600 && called || !post.waitingFor(friend).isEmpty();       // someone wants to reach them, so they stay put
        if (close && d < 5) { a.rest = 20; return; }
        a.rest = d > 9 || close ? 10 : 80 + random.nextInt(120);
        for (int i = 0; i < 8; i++) {                    // a stroll to somewhere near their friend, but not on top of them
            double g = random.nextDouble() * Math.PI * 2, r = close ? 2.2 + random.nextDouble() : 3 + random.nextDouble() * 4;
            Location to = ground(p.getLocation().add(Math.cos(g) * r, 0, Math.sin(g) * r), 5);
            if (to == null || herd.stream().anyMatch(o -> o != a && o.mob.getLocation().distanceSquared(to) < 6)) continue;
            if (a.mob.getPathfinder().moveTo(to, d > 9 ? 1.05 : a.toffee ? .86 : .94)) break;
        }
    }
    private void leave(Player p) {
        notBefore.put(friend, ticks + 6000); go(Phase.LEAVING);          // anything not taken is offered again in five minutes
        double g = random.nextDouble() * Math.PI * 2;
        for (Animal a : herd) for (int i = 0; i < 12; i++) {
            Location to = ground(p.getLocation().add(Math.cos(g + i * .5) * 14, 0, Math.sin(g + i * .5) * 14), 6);
            if (to != null && a.mob.getPathfinder().moveTo(to, 1.3)) break;
        }
    }

    // ---- whose turn is it? ----
    private boolean ready(Player p) { return !p.isDead() && !p.isSleeping() && p.getGameMode() != GameMode.SPECTATOR; }
    private Player next() {
        for (UUID u : calls) { Player p = Bukkit.getPlayer(u); if (p != null && !u.equals(friend) && ready(p)) return p; }
        for (Parcels.Parcel q : post.all()) { Player p = q.state == Parcels.State.WAITING && !q.to.equals(friend) ? Bukkit.getPlayer(q.to) : null; if (p != null && ready(p) && ticks >= notBefore.getOrDefault(q.to, 0)) return p; }
        return null;
    }
    private void dispatch() {
        if (!herd.isEmpty()) return;
        Player p = next();
        if (p == null) return;
        boolean call = calls.remove(p.getUniqueId());
        if (come(p, 11)) { called = call; return; }
        notBefore.put(p.getUniqueId(), ticks + 600);
        p.sendMessage(Counter.text(call ? "Toffee and Thistle can't reach you here. Try /post again somewhere with open ground." : "There's a parcel waiting for you, but Toffee and Thistle can't reach you here. Come out into the open."));
    }
    /** A parcel was just closed: a happy noise, and soon they set off with it. */
    void packed(Player p) {
        for (Animal a : herd) { voice(a, .9f); a.mob.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, a.mob.getLocation().add(0, 1.4, 0), 6, .4, .3, .4, 0); }
        if (!herd.isEmpty()) { a0().getWorld().playSound(a0().getLocation(), Sound.ITEM_BUNDLE_INSERT, .9f, 1f); called = false; idle = Math.max(idle, 300); }
    }
    private Mob a0() { return herd.get(0).mob; }
    private void voice(Animal a, float loud) { a.mob.getWorld().playSound(a.mob.getLocation(), a.toffee ? Sound.ENTITY_HORSE_BREATHE : Sound.ENTITY_DONKEY_AMBIENT, loud, a.toffee ? 1.25f : 1.1f); }
    private static Location ground(Location l, int reach) {
        World w = l.getWorld();
        if (!w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return null;
        for (int i = 0; i <= reach * 2; i++) {
            Block b = l.getBlock().getRelative(0, i % 2 == 0 ? -i / 2 : (i + 1) / 2, 0), up = b.getRelative(0, 1, 0), down = b.getRelative(0, -1, 0);
            if (b.isPassable() && !b.isLiquid() && up.isPassable() && !up.isLiquid() && down.isSolid() && !Tag.LEAVES.isTagged(down.getType())) return b.getLocation().add(.5, 0, .5);
        }
        return null;
    }

    // ---- being petted, and never being hurt ----
    private Animal which(Entity e) { return herd.stream().filter(a -> a.mob.equals(e) || a.body.is(e)).findFirst().orElse(null); }
    @EventHandler public void onHit(PrePlayerAttackEntityEvent e) { if (which(e.getAttacked()) != null) e.setCancelled(true); }
    @EventHandler public void onDamage(EntityDamageEvent e) { if (which(e.getEntity()) != null) e.setCancelled(true); }
    @EventHandler public void onPet(PlayerInteractEntityEvent e) {
        Animal a = which(e.getRightClicked());
        if (a == null) return;
        e.setCancelled(true);                                // no riding, feeding, leading or opening bags
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Player p = e.getPlayer(); Integer was = lastTap.put(p.getUniqueId(), Bukkit.getCurrentTick());
        if (was != null && Bukkit.getCurrentTick() - was < 6) return;          // one tap can arrive twice
        idle = 0; if (phase == Phase.LEAVING) { go(Phase.HERE); herd.forEach(x -> x.mob.getPathfinder().stopPathfinding()); }
        boolean holding = !p.getInventory().getItemInMainHand().isEmpty();
        getServer().getScheduler().runTask(this, () -> {
            if (!p.isOnline() || p.isDead() || !a.mob.isValid()) return;
            if (counter.receive(p)) { a.mob.getWorld().playSound(a.mob.getLocation(), Sound.ITEM_BUNDLE_DROP_CONTENTS, .9f, 1f); heart(a); }
            else if (holding) counter.choose(p, a.toffee ? 9 : 27);
            else { heart(a); voice(a, .9f); }
        });
    }
    private void heart(Animal a) { a.mob.getWorld().spawnParticle(Particle.HEART, a.mob.getLocation().add(0, a.toffee ? 1.9 : 2.3, 0), 1, .2, .1, .2, 0); }
    @EventHandler public void onQuit(PlayerQuitEvent e) { UUID u = e.getPlayer().getUniqueId(); calls.remove(u); lastTap.remove(u); hasPack.remove(u); }

    @Override public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equals("post")) return post(s, a);
        String what = a.length == 0 ? "come" : a[0].toLowerCase(Locale.ROOT);
        Player p = s instanceof Player me ? me : a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
        switch (what) {
            case "come" -> { if (p == null) s.sendMessage("Name a player"); else { boolean ok = come(p, 5); kept = ok; s.sendMessage(ok ? "Here they come" : "No open ground here. Try somewhere outside"); } }
            case "stay" -> { stay = true; herd.forEach(x -> x.mob.getPathfinder().stopPathfinding()); s.sendMessage("They will stand still"); }
            case "walk" -> { stay = false; herd.forEach(x -> x.rest = 0); s.sendMessage("They will wander about"); }
            case "remove" -> { remove(); s.sendMessage("They have gone home"); }
            case "pack" -> { reloadConfig(); checkPack(); s.sendMessage("Checking the Java pack again. The server log says how it went"); }
            default -> { return false; }
        }
        return true;
    }
    private boolean post(CommandSender s, String[] a) {
        if (a.length == 0) {
            if (!(s instanceof Player p)) { s.sendMessage("Only a player can call them"); return true; }
            if (p.getUniqueId().equals(friend) && phase != Phase.LEAVING) { idle = 0; called = true; greet(p); return true; }
            calls.add(p.getUniqueId()); boolean busy = !herd.isEmpty();
            p.sendMessage(Counter.text(busy ? "Toffee and Thistle are out on a visit. They'll come to you as soon as they can." : "Toffee and Thistle are on their way!"));
            return true;
        }
        if (!s.hasPermission("ponypost.admin")) return false;
        if (a[0].equals("list")) { s.sendMessage(post.all().size() + " parcels in the post room"); for (Parcels.Parcel q : post.all()) s.sendMessage(q.shortId() + " " + q.state + " from " + q.fromName + " to " + q.toName + ", " + q.items.size() + " stacks"); return true; }
        if (a[0].equals("return") && a.length > 1) {
            Parcels.Parcel q = post.all().stream().filter(x -> x.state == Parcels.State.WAITING && x.shortId().equals(a[1])).findFirst().orElse(null);
            if (q == null) { s.sendMessage("No waiting parcel with that number"); return true; }
            Parcels.giveBack(q);
            try { post.save(q); post.note("RETURNING, asked by an operator", q); s.sendMessage("It will go back to " + q.fromName); } catch (java.io.IOException x) { s.sendMessage("Could not save that: " + x.getMessage()); }
            return true;
        }
        return false;
    }
}
