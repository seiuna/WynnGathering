package wynngathering.event.events;

import net.minecraft.client.world.ClientWorld;
import wynngathering.event.Event;


public class WorldChangeEvent extends Event {
    private ClientWorld clientWorld;

    public WorldChangeEvent(ClientWorld world) {
        clientWorld = world;
    }
}
