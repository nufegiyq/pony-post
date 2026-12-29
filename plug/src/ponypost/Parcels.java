package ponypost;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.logging.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** The post room. Each parcel is one file, replaced in a single step, so a crash leaves either the old file or the new one. */
public class Parcels {
    /** PACKING: its sender still has the window open. WAITING: to be delivered. DELIVERED: empty, only kept until its sender has been told. */
    public enum State { PACKING, WAITING, DELIVERED }
    public static final class Parcel {
        public final UUID id; public UUID from, to; public String fromName, toName; public State state = State.PACKING; public boolean returned; public long made = System.currentTimeMillis(); public List<ItemStack> items = new ArrayList<>();
        Parcel(UUID id) { this.id = id; }
        public String shortId() { return id.toString().substring(0, 8); }
    }
    private final Path dir, log; private final Logger logger; private final Map<UUID, Parcel> all = new LinkedHashMap<>(); public int unreadable;

    public Parcels(Path base, Logger logger) throws IOException {
        this.logger = logger; dir = base.resolve("parcels"); log = base.resolve("post.log"); Files.createDirectories(dir);
        List<Parcel> found = new ArrayList<>();
        try (var files = Files.newDirectoryStream(dir, "*.yml")) {
            for (Path f : files) try { found.add(read(f)); } catch (Exception e) { unreadable++; logger.log(Level.SEVERE, "Could not read parcel " + f.getFileName() + ". The file is kept as it is.", e); }
        }
        found.sort(Comparator.comparingLong(p -> p.made));
        for (Parcel p : found) all.put(p.id, p);
        for (Parcel p : found) if (p.state == State.PACKING) {         // the server stopped while this was being packed
            if (p.items.isEmpty()) delete(p); else { giveBack(p); save(p); note("RETURNING after a stop", p); }
        }
    }
    public Parcel create(UUID from, String fromName, UUID to, String toName) { Parcel p = new Parcel(UUID.randomUUID()); p.from = from; p.fromName = fromName; p.to = to; p.toName = toName; return p; }
    public static void giveBack(Parcel p) { p.to = p.from; p.toName = p.fromName; p.returned = true; p.state = State.WAITING; }
    public Collection<Parcel> all() { return all.values(); }
    public List<Parcel> waitingFor(UUID who) { return all.values().stream().filter(p -> p.state == State.WAITING && p.to.equals(who)).toList(); }

    private Parcel read(Path f) throws Exception {
        YamlConfiguration y = new YamlConfiguration(); y.loadFromString(Files.readString(f));
        Parcel p = new Parcel(UUID.fromString(y.getString("id"))); p.from = UUID.fromString(y.getString("from")); p.to = UUID.fromString(y.getString("to")); p.fromName = y.getString("from-name"); p.toName = y.getString("to-name");
        p.state = State.valueOf(y.getString("state")); p.returned = y.getBoolean("returned"); p.made = y.getLong("made");
        String items = y.getString("items", "");
        if (!items.isEmpty()) p.items = new ArrayList<>(Arrays.asList(ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(items))));
        if (p.items.size() != y.getInt("stacks")) throw new IOException("expected " + y.getInt("stacks") + " stacks, found " + p.items.size());
        return p;
    }
    /** Saves, then reads the file back and compares, so "saved" is never a guess. */
    public void save(Parcel p) throws IOException {
        YamlConfiguration y = new YamlConfiguration();
        y.set("id", p.id.toString()); y.set("from", p.from.toString()); y.set("from-name", p.fromName); y.set("to", p.to.toString()); y.set("to-name", p.toName); y.set("state", p.state.name()); y.set("returned", p.returned); y.set("made", p.made);
        y.set("stacks", p.items.size()); y.set("items", p.items.isEmpty() ? "" : Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(p.items)));
        Path f = file(p), t = dir.resolve(p.id + ".tmp");
        try (FileChannel c = FileChannel.open(t, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) { ByteBuffer b = ByteBuffer.wrap(y.saveToString().getBytes(StandardCharsets.UTF_8)); while (b.hasRemaining()) c.write(b); c.force(true); }
        try { if (!read(t).items.equals(p.items)) throw new IOException("the saved items differ"); } catch (IOException e) { throw e; } catch (Exception e) { throw new IOException(e); }
        Files.move(t, f, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try (FileChannel d = FileChannel.open(dir, StandardOpenOption.READ)) { d.force(true); } catch (IOException ignored) { }   // not every system allows this
        all.put(p.id, p);
    }
    public void delete(Parcel p) { all.remove(p.id); try { Files.deleteIfExists(file(p)); } catch (IOException e) { logger.log(Level.WARNING, "Could not delete parcel " + p.shortId(), e); } }
    private Path file(Parcel p) { return dir.resolve(p.id + ".yml"); }

    /** A plain list of what happened to every parcel, for sorting out any argument later. */
    public void note(String what, Parcel p) {
        StringBuilder s = new StringBuilder(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS) + " " + p.shortId() + " " + what + ", from " + p.fromName + " to " + p.toName + ":");
        for (ItemStack i : p.items) s.append(' ').append(i.getAmount()).append('x').append(i.getType().getKey().getKey());
        try { Files.writeString(log, s.append('\n'), StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (IOException e) { logger.log(Level.WARNING, "Could not write post.log", e); }
    }
}
