package wynngathering.event.events;

import wynngathering.event.Event;

public class ClientSettingEvent extends Event {
    String type;

    public ClientSettingEvent(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }
}
