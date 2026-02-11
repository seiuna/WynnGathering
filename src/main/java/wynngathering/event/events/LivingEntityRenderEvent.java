package wynngathering.event.events;

import net.minecraft.entity.LivingEntity;
import wynngathering.event.Event;



public class LivingEntityRenderEvent extends Event {
    private String type;
    private LivingEntity entity;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public void setEntity(LivingEntity entity) {
        this.entity = entity;
    }

    public LivingEntityRenderEvent(String type, LivingEntity entity) {
        this.type = type;
        this.entity = entity;
    }
}
