package wynngathering.event.events;

import wynngathering.event.Event;

public class ServerRotationEvent extends Event {
    private final String type;

    public ServerRotationEvent(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }
}
