package ponypost;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.*;
import java.lang.Math;

/** An animal's body for Java players: small pieces riding one invisible anchor that follows the real, hidden animal. */
public class PonyBody {
    public static final String TAG = "ponypost_part";
    private final PonyRig rig; private final Mob mob; private final ItemDisplay anchor; private final Interaction touch;
    private final Map<String, ItemDisplay> parts = new LinkedHashMap<>();
    private Location last; private double stride = 90, speed, move, body, headYaw, headPitch; private int age;

    public PonyBody(Mob mob, PonyRig rig) {
        this.mob = mob; this.rig = rig; age = rig.small ? 0 : 400;     // so the two never twitch in step
        last = mob.getLocation(); body = last.getYaw();
        Location at = flat(last);
        anchor = at.getWorld().spawn(at, ItemDisplay.class, d -> { base(d); d.setShadowRadius(.7f); d.setShadowStrength(.8f); });
        for (PonyRig.Bone b : rig.bones) {
            if (!b.solid()) continue;
            ItemStack item = new ItemStack(Material.PAPER);
            item.editMeta(m -> m.setItemModel(new NamespacedKey("ponypost", rig.who + "_" + b.name())));
            ItemDisplay part = at.getWorld().spawn(at, ItemDisplay.class, d -> {
                base(d); d.setItemStack(item); d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                if (b.name().equals("lantern")) d.setBrightness(new Display.Brightness(15, 15));
            });
            parts.put(b.name(), part); anchor.addPassenger(part);
        }
        touch = at.getWorld().spawn(at, Interaction.class, i -> { i.setVisibleByDefault(false); i.setPersistent(false); i.setInteractionWidth(1.2f); i.setInteractionHeight(1.5f); i.setResponsive(true); i.addScoreboardTag(TAG); });
        anchor.addPassenger(touch);
        pose();
    }
    public boolean is(Entity e) { return e.equals(touch); }
    private static void base(ItemDisplay d) { d.setVisibleByDefault(false); d.setPersistent(false); d.setTeleportDuration(2); d.setInterpolationDuration(4); d.addScoreboardTag(TAG); }
    private static Location flat(Location l) { l = l.clone(); l.setYaw(0); l.setPitch(0); return l; }
    private static double wrap(double d) { return ((d % 360) + 540) % 360 - 180; }
    public void show(Plugin p, Player who) { who.showEntity(p, anchor); parts.values().forEach(d -> who.showEntity(p, d)); who.showEntity(p, touch); }
    public void hide(Plugin p, Player who) { who.hideEntity(p, touch); parts.values().forEach(d -> who.hideEntity(p, d)); who.hideEntity(p, anchor); }
    public void remove() { touch.remove(); parts.values().forEach(Entity::remove); anchor.remove(); }

    public void tick(Player watching) {
        age++;
        Location now = mob.getLocation();
        double dx = now.getX() - last.getX(), dz = now.getZ() - last.getZ(), dist = Math.hypot(dx, dz);
        speed += (dist - speed) * .4;
        boolean walking = speed > .03;                       // a nudge is not a step
        move += ((walking ? Math.min(1, speed * 20) : 0) - move) * .35;
        if (move < .02) move = 0;
        stride = move == 0 ? 90 : stride + Math.min(speed * rig.turn(), 45);
        double want = walking ? Math.toDegrees(Math.atan2(-dx, dz)) : body, hy = 0, hp = 0;
        if (!walking && watching != null) {
            Location e = watching.getEyeLocation();
            double x = e.getX() - now.getX(), y = e.getY() - now.getY() - (rig.small ? 1.1 : 1.25), z = e.getZ() - now.getZ(), look = Math.toDegrees(Math.atan2(-x, z));
            if (Math.abs(wrap(look - body)) > 65) want = look;
            hy = Math.clamp(wrap(look - body), -50, 50); hp = Math.clamp(-Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), -25, 25);
        }
        body = wrap(body + wrap(want - body) * .2);
        headYaw += (hy - headYaw) * .2; headPitch += (hp - headPitch) * .2;
        if (!now.toVector().equals(last.toVector())) anchor.teleport(flat(now));
        last = now;
        if (move > 0 || age % 2 == 0) pose();
    }
    private void pose() {
        var p = rig.pose(new PonyRig.State(age / 20.0, stride, move, body, headYaw, headPitch));
        for (var e : parts.entrySet()) {
            PonyRig.Pose q = p.get(e.getKey()); ItemDisplay d = e.getValue();
            Transformation to = new Transformation(q.pos(), q.rot(), new Vector3f(PonyRig.SCALE), new Quaternionf());
            if (to.equals(d.getTransformation())) continue;
            d.setInterpolationDuration(move > 0 ? 2 : 4); d.setInterpolationDelay(0); d.setTransformation(to);
        }
    }
}
