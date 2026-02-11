package wynngathering.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.text.Text;
import wynngathering.event.EventTarget;
import wynngathering.event.events.ClientTickEvent;
import wynngathering.event.events.MessageSendEvent;

import java.util.HashMap;
import java.util.List;


public class ChatOverride {
    private static ChatOverride instance;
    private HashMap<String, MessageSet> messageSets = new HashMap<>();
    public ChatOverride() {
        instance = this;
    }

    public static ChatOverride getInstance() {
        return instance;
    }

    public void addOrUpdateMessageSet(String key, MessageSet set) {
        messageSets.put(key, set);
        updateMessages();
    }
    public void removeMessageSet(String key) {
        messageSets.remove(key);
        removeMessages();
        updateMessages();
    }

    int count=0;
    public void onRenderPre() {
        removeMessages();
    }

    public void updateMessages() {
        if(suggestion!=null){
            MinecraftClient.getInstance().inGameHud.getChatHud().visibleMessages.addFirst(new ChatHudLine.Visible(200000, suggestion.asOrderedText(), MessageIndicator.system(), false));
            count++;
            return;
        }
        removeMessages();
        if (messageSets.isEmpty()|| MinecraftClient.getInstance().world==null) return;
        for (MessageSet set : messageSets.values()) {
            for (Text msg : set.getMessages()) {
                MinecraftClient.getInstance().inGameHud.getChatHud().visibleMessages.addFirst(new ChatHudLine.Visible(200000, msg.asOrderedText(), MessageIndicator.system(), false));
                count++;
            }
        }
    }
    private void removeMessages() {
        List messages=MinecraftClient.getInstance().inGameHud.getChatHud().visibleMessages;
        if (count == 0||messages.size()<count){
            count=0;
            return;
        }
        for (int i = 0; i < count; i++) {
            MinecraftClient.getInstance().inGameHud.getChatHud().visibleMessages.removeFirst();
        }
        count = 0;
    }

    public void onRenderPost() {
        updateMessages();
    }

    public interface MessageSet{
        List<Text> getMessages();
    }
    @EventTarget
    public void onTick(ClientTickEvent event) {
        updateMessages();
    }
    private ChatCollect chatCollect;
    private Text suggestion;

    /**
     * Collect a text input from the user via chat.
     * @param suggestion
     * @param chatCollect
     */
    public void collectText(Text suggestion,ChatCollect chatCollect) {
        this.chatCollect = chatCollect;
        this.removeMessages();
        this.suggestion = suggestion;
    }

    @EventTarget
    public void onMessageSendEvent(MessageSendEvent event) {
        if (chatCollect != null) {
            chatCollect.callback(event.getMessage());
            chatCollect = null;
            suggestion = null;
        }
    }

    public  interface ChatCollect{
        void callback(String message);
    }

}
