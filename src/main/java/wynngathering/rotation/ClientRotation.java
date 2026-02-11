package wynngathering.rotation;




public class ClientRotation {


    public static ClientRotation instance;

    public static ClientRotation getInstance() {
        return instance;
    }


    public ClientRotation() {
        new Thread(this::update).start();
        instance = this;
    }

    private void update() {
        while (true) {
            try {
                Thread.sleep(2l);
                if (RotationFuck.getInstance() != null) {
                    RotationFuck.getInstance().onTick();
                }
                if (SmoothRotation.instance != null) {
                    SmoothRotation.instance.onTick();
                }

            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public void clientLook(Rotation rotation, int tick, Run callback) {
        RotationFuck.getInstance().smoothLook(rotation, tick, callback);
    }

    public void serverLook(Rotation rotation, int tick, Run callback) {
        SmoothRotation.instance.smoothLook(rotation, tick, callback, false);
    }

    public void cancelClientLook() {
        RotationFuck.getInstance().task = null;
    }

    public void cancelServerLook() {
        SmoothRotation.instance.running = false;
        SmoothRotation.instance.task = null;
    }

}
