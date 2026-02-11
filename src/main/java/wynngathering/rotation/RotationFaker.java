package wynngathering.rotation;


import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import wynngathering.event.EventTarget;
import wynngathering.event.events.*;
import wynngathering.utils.RotationUtils;

@Deprecated
public final class RotationFaker {
    private boolean fakeRotation;
    private float serverYaw;
    private float serverPitch;

    private float preServerYaw;
    private float preServerPitch;
    public float realYaw;
    public float realPitch;

    

    public static RotationFaker instance;

    public void setServerYaw(float serverYaw) {

        this.serverYaw = serverYaw;
    }

    public void setServerPitch(float serverPitch) {

        if (serverPitch > 90) {
//            System.out.println(serverPitch + " set");
        }
        this.serverPitch = serverPitch;
    }

    public RotationFaker() {
        instance = this;
    }

    @EventTarget
    public void onPreMotion(PreMotionEvent e) {

        if (!SmoothRotation.instance.running)
            return;

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        realYaw = player.getYaw();
        realPitch = player.getPitch();
        if (getServerPitch() > 90) {
            setServerPitch(89);
        }
        if (getServerPitch() < -90) {
            setServerPitch(-89);
        }

        player.setYaw(getServerYaw());
        player.setPitch(getServerPitch());
    }

    @EventTarget
    public void onTick(ClientTickEvent e) {
        if (!SmoothRotation.instance.running) {
            setServerYaw(MinecraftClient.getInstance().player.getYaw());
            setServerPitch(MinecraftClient.getInstance().player.getPitch());
        }
    }

    private float preServerYaw1;
    private float preServerPitch1;

    @EventTarget
    public void pre(UpdateTargetedEntityEvent.Pre e) {
        if (!SmoothRotation.instance.isClient()) {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            assert MinecraftClient.getInstance().player != null;
            preServerYaw1 = player.getYaw();
            preServerPitch1 = player.getPitch();
            player.setPitch(getServerPitch());
            player.setYaw(getServerYaw());
        }


    }

    @EventTarget
    public void post(UpdateTargetedEntityEvent.Post e) {

        if (!SmoothRotation.instance.isClient()) {
            assert MinecraftClient.getInstance().player != null;
            MinecraftClient.getInstance().player.setPitch(preServerPitch1);
            MinecraftClient.getInstance().player.setYaw(preServerYaw1);
        }

    }

    private float py;
    private float pp;

    @EventTarget
    public void onItem(InteractItemMEvent e) {
        if (SmoothRotation.instance.task == null || SmoothRotation.instance.task.isClient()) return;
        if (e.getType().equals("HEAD")) {
            py = MinecraftClient.getInstance().player.getYaw();
            pp = MinecraftClient.getInstance().player.getPitch();
            MinecraftClient.getInstance().player.setYaw(getServerYaw());
            MinecraftClient.getInstance().player.setPitch(getServerPitch());
        } else {
            MinecraftClient.getInstance().player.setYaw(py);
            MinecraftClient.getInstance().player.setPitch(pp);
        }
//        Vec2f vec2f = new Vec2f((float) Math.cos(Math.toRadians(SkyMatrix.mc.player.getYaw())), (float) Math.sin(Math.toRadians(SkyMatrix.mc.player.getYaw())));
//        Vec2f vec2f1 = new Vec2f((float) Math.cos(Math.toRadians(this.getServerYaw())), (float) Math.sin(Math.toRadians(this.getServerYaw())));
//        if (MathUtils.calculateAngle(vec2f1, vec2f) >= 90) {
//            SkyMatrix.mc.options.sprintKey.setPressed(false);
//        }

    }

    @EventTarget
    public void onRotation(LivingEntityRenderEvent e) {
        if (!SmoothRotation.instance.running) return;
        if (SmoothRotation.instance.task.isClient()) return;
        if (e.getEntity() == MinecraftClient.getInstance().player) {
            AbstractClientPlayerEntity entity = (AbstractClientPlayerEntity) e.getEntity();
            if (e.getType().equals("HEAD")) {

                entity.headYaw = getServerYaw();
                prePitch = entity.getPitch();
                entity.prevHeadYaw = preServerYaw;
                entity.setPitch(getServerPitch());
                entity.prevPitch = getServerPitch();
//                e.getEntity().prevBodyYaw = getServerYaw();
//                e.getEntity().bodyYaw = getServerYaw();


            } else {
                entity.setPitch(prePitch);
//                entity.prevPitch = realPitch;
//                entity.headYaw = realYaw;
//                entity.prevHeadYaw = realYaw;
            }
        }
    }

    private float preYaw;
    private float prePitch;

    @EventTarget
    public void onPostMotion(PostMotionEvent e) {
        if (!SmoothRotation.instance.running)
            return;

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        player.setYaw(realYaw);
        player.setPitch(realPitch);
        fakeRotation = false;
    }

    public void faceVectorPacket(Vec3d vec) {
        Rotation needed = RotationUtils.getNeededRotations(vec);
        faceVectorPacket(needed);
    }

    public void faceVectorClient(Vec3d vec) {
        Rotation needed = RotationUtils.getNeededRotations(vec);
        faceVectorClient(needed);
    }

    public void faceVectorPacket(Rotation rotation) {
        Rotation needed = rotation;

        if (!SmoothRotation.instance.task.isDisPitch()) {
            preServerPitch = serverPitch;
            serverPitch = needed.getPitch();
        }
        if (!SmoothRotation.instance.task.isDisYaw()) {
            preServerYaw = serverYaw;
            serverYaw = needed.getYaw();
        }
        fakeRotation = true;


    }

    public void faceVectorClient(Rotation rotation) {
        Rotation needed = rotation;

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        this.serverPitch = needed.getPitch();


        float yaw = RotationUtils.limitAngleChange(player.getYaw(), needed.getYaw());
        player.setYaw(
                yaw);
        this.serverYaw = yaw;
        player.setPitch(needed.getPitch());
    }

    public void faceVectorClientIgnorePitch(Vec3d vec) {
        Rotation needed = RotationUtils.getNeededRotations(vec);

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        MinecraftClient.getInstance().player.setYaw(
                RotationUtils.limitAngleChange(player.getYaw(), needed.getYaw()));
        MinecraftClient.getInstance().player.setPitch(0);
    }

    public synchronized float getServerYaw() {
        return ((SmoothRotation.instance.task == null || SmoothRotation.instance.task.isClient()) ? MinecraftClient.getInstance().player.getYaw() : serverYaw);
    }

    public synchronized float getServerPitch() {
        return (SmoothRotation.instance.task == null || SmoothRotation.instance.task.isClient()) ? MinecraftClient.getInstance().player.getPitch() : serverPitch;
    }

    public Vec3d getServerRotationVec3d() {
        return Vec3d.fromPolar(getServerPitch(), getServerYaw());
    }

    private boolean keepServer;

    public void release() {
        keepServer = false;
    }

    public void keepServer() {
    }
}
