package wynngathering.event.events;

import wynngathering.event.Event;

public class MessageSendEvent extends Event {
    private String message;
    public MessageSendEvent(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
