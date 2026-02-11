package wynngathering.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import wynngathering.event.EventTarget;
import wynngathering.event.events.ClientTickEvent;

public class PlayerController {

    private static PlayerController instance;
    public PlayerController() {
        instance = this;
    }

    public static PlayerController getInstance() {
        return instance;
    }

    public void keepRightClicking(int intervalTicks) {
        if(intervalTicks!=-1){
            this.rIntervalTicks=intervalTicks;
            rc=true;
        }else {
            rc=false;
        }
    }
    public void keepLeftClicking(int intervalTicks) {
        if(intervalTicks!=-1){
            this.lIntervalTicks=intervalTicks;
            lc=true;
        }else {
            lc=false;
        }
    }
    int lIntervalTicks;
    int rIntervalTicks;
    boolean lc;
    boolean rc;
    int tick;
    @EventTarget
    private void onTick(ClientTickEvent event){
        tick++;
        if (lc) {
            if (tick % lIntervalTicks == 0) {
                if (MinecraftClient.getInstance().targetedEntity != null) {
                    MinecraftClient.getInstance().interactionManager.attackEntity(MinecraftClient.getInstance().player, MinecraftClient.getInstance().targetedEntity);
                    MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
                } else {
                        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
                }
            }
        }

        if (rc) {
            if (tick % rIntervalTicks == 0) {
                if (!MinecraftClient.getInstance().player.isUsingItem()) {
                    MinecraftClient.getInstance().doItemUse();
                }
            }
        }

    }
}
