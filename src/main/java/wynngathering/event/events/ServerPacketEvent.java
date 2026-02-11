package wynngathering.event.events;

import net.minecraft.network.packet.Packet;
import wynngathering.event.Event;


public class ServerPacketEvent extends Event {

    private Packet packet;

    public ServerPacketEvent(Packet packet) {
        this.packet = packet;
    }

    public Packet getPacket() {
        return packet;
    }

    public void setPacket(Packet packet) {
        this.packet = packet;
    }

}
