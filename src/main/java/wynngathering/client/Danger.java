package wynngathering.client;

public class Danger {
    private boolean lowHealth; // below 47%
    private boolean hasMobNearby; // range 6 disappear on 5 seconds and leave away from player
    private boolean beAttacked;
    private boolean beInterrupted; // gathering interrupted and traveling interrupted

    public int getDangerLevel() {
        int level = 0;
        if (lowHealth) level += 3;
        if (hasMobNearby) level += 2;
        if (beAttacked) level += 2;
        if (beInterrupted) level += 1;
        return level;
    }




    public boolean isLowHealth() {
        return lowHealth;
    }

    public void setLowHealth(boolean lowHealth) {
        this.lowHealth = lowHealth;
    }

    public boolean isHasMobNearby() {
        return hasMobNearby;
    }

    public void setHasMobNearby(boolean hasMobNearby) {
        this.hasMobNearby = hasMobNearby;
    }

    public boolean isBeAttacked() {
        return beAttacked;
    }

    public void setBeAttacked(boolean beAttacked) {
        this.beAttacked = beAttacked;
    }

    public boolean isBeInterrupted() {
        return beInterrupted;
    }

    public void setBeInterrupted(boolean beInterrupted) {
        this.beInterrupted = beInterrupted;
    }
}
