package wynngathering.mixin.mixins;


import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wynngathering.event.events.PostMotionEvent;
import wynngathering.event.events.PreMotionEvent;

@Mixin(ClientPlayerEntity.class)
public class MixinClientPlayerEntity {

    @Inject(at = {@At("HEAD")}, method = {"sendMovementPackets()V"})
    private void onSendMovementPacketsHEAD(CallbackInfo ci) {
        new PreMotionEvent().call();

    }

    @Inject(at = {@At("TAIL")}, method = {"sendMovementPackets()V"})
    private void onSendMovementPacketsTAIL(CallbackInfo ci) {
        new PostMotionEvent().call();
    }
}
