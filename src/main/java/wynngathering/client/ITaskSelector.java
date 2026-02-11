package wynngathering.client;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

import static wynngathering.client.TaskSelector.getDistance;

public interface ITaskSelector {


    TaskManager.GatheringTask selectNextTask(double currentX, double currentY, double currentZ, java.util.List<TaskManager.GatheringTask> allTasks, TaskManager.GatheringTask bypassTask);

    /**
     * 直接根据距离选择下一个任务，不考虑任何优先级和其他因素
     */
    static TaskManager.GatheringTask directSelectNextTask(double currentX, double currentY, double currentZ, java.util.List<TaskManager.GatheringTask> allTasks, TaskManager.GatheringTask bypassTask) {
        if (allTasks == null || allTasks.isEmpty()) return null;
        List<TaskManager.GatheringTask> availableTasks = new ArrayList<>();
        List<TaskManager.GatheringTask> cooldownTasks = new ArrayList<>();
        for (TaskManager.GatheringTask t : allTasks) {
            if (t == null || t == bypassTask) continue;
            if (t.isOnCooldown()) cooldownTasks.add(t);
            else availableTasks.add(t);
        }

        // 1) 如果有可用任务，直接选路径/欧氏距离最近的任务
        if (!availableTasks.isEmpty()) {
            TaskManager.GatheringTask bestTask = null;
            double bestDist = Double.POSITIVE_INFINITY;
            for (TaskManager.GatheringTask t : availableTasks) {
                double dist;
                try {
                    dist = getDistance(currentX, currentY, currentZ, t.getX(), t.getY(), t.getZ());
                } catch (Exception ex) {
                    dist = new Vec3d(currentX, currentY, currentZ).distanceTo(new Vec3d(t.getX(), t.getY(), t.getZ()));
                }
                if (Double.isNaN(dist) || Double.isInfinite(dist) || dist < 0) continue;
                if (dist < bestDist) {
                    bestDist = dist;
                    bestTask = t;
                }
            }
            return bestTask;
        }

        // 2) 没有可用任务，则在冷却任务中选择剩余冷却时间最短的；若相等则选择距离更近的
        if (!cooldownTasks.isEmpty()) {
            TaskManager.GatheringTask bestTask = null;
            long bestRemaining = Long.MAX_VALUE;
            double bestDist = Double.POSITIVE_INFINITY;
            for (TaskManager.GatheringTask t : cooldownTasks) {
                long remaining = t.getRemainingCooldownMillis();
                if (remaining < bestRemaining) {
                    bestRemaining = remaining;
                    bestTask = t;
                    try {
                        bestDist = getDistance(currentX, currentY, currentZ, t.getX(), t.getY(), t.getZ());
                    } catch (Exception ex) {
                        bestDist = new Vec3d(currentX, currentY, currentZ).distanceTo(new Vec3d(t.getX(), t.getY(), t.getZ()));
                    }
                } else if (remaining == bestRemaining) {
                    double dist;
                    try {
                        dist = getDistance(currentX, currentY, currentZ, t.getX(), t.getY(), t.getZ());
                    } catch (Exception ex) {
                        dist = new Vec3d(currentX, currentY, currentZ).distanceTo(new Vec3d(t.getX(), t.getY(), t.getZ()));
                    }
                    if (!Double.isNaN(dist) && !Double.isInfinite(dist) && dist >= 0 && dist < bestDist) {
                        bestDist = dist;
                        bestTask = t;
                    }
                }
            }
            return bestTask;
        }

        return null;
    }



}
