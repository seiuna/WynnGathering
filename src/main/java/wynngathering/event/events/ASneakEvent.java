package wynngathering.event.events;
import wynngathering.event.Event;


public class ASneakEvent extends Event {
    boolean flag;

    public ASneakEvent(boolean flag) {
        this.flag = flag;
    }

    public boolean isFlag() {
        return flag;
    }

    public void setFlag(boolean flag) {
        this.flag = flag;
    }
}
