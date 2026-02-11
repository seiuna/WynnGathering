package wynngathering.mixin.mixins;
import net.fabricmc.fabric.mixin.client.message.ClientPlayNetworkHandlerMixin;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.NetworkThreadUtils;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.*;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wynngathering.event.events.MessageSendEvent;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class MixinClientPlayNetworkHandler {

    @Inject(method = "sendChatMessage", at= @At(value = "HEAD"), cancellable = true)
    private void onSendChatMessage(String message, CallbackInfo ci) {
        MessageSendEvent event = new MessageSendEvent(message);
        event.call();
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
