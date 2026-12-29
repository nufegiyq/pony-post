package ponypost;
import java.util.Map;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.Identifier;

/** Shows Bedrock players the pony's and donkey's own bodies. Every other animal is left alone. */
public class PonyPostExtension implements Extension {
    private final Map<String, CustomEntityDefinition> bodies = Map.of("toffee", CustomEntityDefinition.of(Identifier.of("ponypost:toffee")), "thistle", CustomEntityDefinition.of(Identifier.of("ponypost:thistle")));
    @Subscribe public void onDefine(GeyserDefineEntitiesEvent event) { bodies.values().forEach(event::register); logger().info("Pony and donkey bodies registered"); }
    @Subscribe public void onSpawn(ServerSpawnEntityEvent event) {
        if (!(System.getProperties().get("ponypost.ids") instanceof Map<?, ?> ids) || !(ids.get(event.uuid()) instanceof String who)) return;
        event.definition(bodies.get(who));
        logger().info("Showing " + who + " to a Bedrock player");
    }
}
