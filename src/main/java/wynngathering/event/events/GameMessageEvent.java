package wynngathering.event.events;


import net.minecraft.text.Text;
import wynngathering.event.Event;

public class GameMessageEvent extends Event {
    Text raw;
    String text;

    public GameMessageEvent(Text raw) {
        this.raw = raw;
        this.text = raw.getString();
    }

    public Text getRaw() {
        return raw;
    }

    public void setRaw(Text raw) {
        this.raw = raw;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
