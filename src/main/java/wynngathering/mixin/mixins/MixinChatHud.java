package wynngathering.mixin.mixins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wynngathering.client.ChatOverride;

@Mixin(ChatHud.class)
public class MixinChatHud {


//    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
//    private void render(DrawContext context, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
//        ChatOverride.getInstance().onRenderPre();
//    }
//
//    @Inject(method = "render", at = @At("RETURN"), cancellable = true)
//    private void renderRt(DrawContext context, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
//        ChatOverride.getInstance().onRenderPost();
//    }
    //INVOKEINTERFACE java/util/List.add (ILjava/lang/Object;)V (itf)
    @Inject(
            method = "addVisibleMessage",
            at = @At(value = "INVOKE",
                    target = "java/util/List.add (ILjava/lang/Object;)V",
                    shift = At.Shift.BEFORE
    ))
    private void add(ChatHudLine message, CallbackInfo ci) {
        ChatOverride.getInstance().onRenderPre();
    }

    @Inject(
            method = "addVisibleMessage",
            at = @At(value = "INVOKE",
                    target = "java/util/List.add (ILjava/lang/Object;)V",
                    shift = At.Shift.AFTER
            ))
    private void addAfter(ChatHudLine message, CallbackInfo ci) {
        ChatOverride.getInstance().onRenderPost();
    }
}
