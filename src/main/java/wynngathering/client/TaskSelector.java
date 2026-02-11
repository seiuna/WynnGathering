package wynngathering.client;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class TaskSelector {
    private static final Logger log = LoggerFactory.getLogger(TaskSelector.class);
    public  static MinecraftAStar minecraftAStar=new MinecraftAStar();

    private static Map<String, Double> memoizationCache = new java.util.HashMap<>();

    public static double getDistance(double x1, double y1, double z1, double x2, double y2, double z2) {

       if(x1==x2&&y1==y2&&z1==z2){
           return 0;
       }
       if(memoizationCache.containsKey(x1 + "," + y1 + "," + z1 + "->" + x2 + "," + y2 + "," + z2)) {
           return memoizationCache.get(x1 + "," + y1 + "," + z1 + "->" + x2 + "," + y2 + "," + z2);
       }
        double cost=minecraftAStar.computePathCost(
                new net.minecraft.util.math.BlockPos((int) x1, (int) y1, (int) z1),
                new net.minecraft.util.math.BlockPos((int) x2, (int) y2, (int) z2)
        );
        memoizationCache.put(x1 + "," + y1 + "," + z1 + "->" + x2 + "," + y2 + "," + z2, cost);

        return cost;
    }

    public static TaskManager.GatheringTask selectNextTask(double currentX, double currentY, double currentZ, List<TaskManager.GatheringTask> allTasks, TaskManager.GatheringTask bypassTask) {
        if (allTasks == null || allTasks.isEmpty()) return null;
        List<TaskManager.GatheringTask> availableTasks = new ArrayList<>();
        List<TaskManager.GatheringTask> cooldownTasks = new ArrayList<>();
        for (TaskManager.GatheringTask t : allTasks) {
            if(t==bypassTask){
                continue;
            }
            if (t == null) continue;
            if (t.isOnCooldown()) cooldownTasks.add(t);
            else availableTasks.add(t);
        }

        // 1. 优先处理可采集的任务：直接找距离最近的
        if (!availableTasks.isEmpty()) {
            TaskManager.GatheringTask bestTask = null;
            double minDist = Double.POSITIVE_INFINITY;

            for (TaskManager.GatheringTask t : availableTasks) {
                double dist;
                try {
                    dist = getDistance(currentX, currentY, currentZ, t.getX(), t.getY(), t.getZ());

                } catch (Exception e) {
                    continue;
                }

                // 过滤无效距离
                if (Double.isNaN(dist) || Double.isInfinite(dist) || dist < 0) {
                    continue;
                }
                if(dist<t.getResource().location.toCenterPos().distanceTo(MinecraftClient.getInstance().player.getPos())){
                    dist=t.getResource().location.toCenterPos().distanceTo(MinecraftClient.getInstance().player.getPos());
                }
                // 更新最近的任务
                if (dist < minDist) {
                    minDist = dist;
                    System.out.println("switching to task at distance: " + dist);
                    bestTask = t;
                }
            }
            return bestTask;
        }

        // 2. 如果没有可采集的任务，处理冷却中的任务
        // 逻辑保持不变：优先找冷却时间剩余最短的，如果时间相同则找最近的
        if (!cooldownTasks.isEmpty()) {
            TaskManager.GatheringTask bestTask = null;
            long minRemaining = Long.MAX_VALUE;

            for (TaskManager.GatheringTask t : cooldownTasks) {
                long remaining = t.getRemainingCooldownMillis();

                if (remaining < minRemaining) {
                    minRemaining = remaining;
                    bestTask = t;
                } else if (remaining == minRemaining && bestTask != null) {
                    // 同等冷却时间下，比较距离
                    double dist = Double.POSITIVE_INFINITY;
                    double bestDist = Double.POSITIVE_INFINITY;
                    try {
                        dist = getDistance(currentX, currentY, currentZ, t.getX(), t.getY(), t.getZ());
                        bestDist = getDistance(currentX, currentY, currentZ, bestTask.getX(), bestTask.getY(), bestTask.getZ());
                    } catch (Exception ignored) {
                    }
                    if (dist < bestDist) {
                        bestTask = t;
                    }
                }
            }
            return bestTask;
        }

        return null;
    }

    /**
     * 选择一个在 lookradius 范围内的最佳采集点
     * @param task
     * @param lookRadius
     * @return
     */
    public static BlockPos findBestLocationOnTask(TaskManager.GatheringTask task, double lookRadius,List<BlockPos> blackList) {
        ResourceScanner.WynnResource res = task.getResource();
        if (res == null) return null;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return null;
        ClientPlayerEntity player = mc.player;
        net.minecraft.world.World world = mc.world;

        BlockPos targetPos = res.getLocation();
        if (targetPos == null) return null;

        Vec3d targetCenter = task.getResource().location.toCenterPos().subtract(0, 0.5, 0);
        float []offsetY=new float[]{-1,-0.8f,-1.2f};
        boolean flag=false;

        BlockPos bestPos = null;
        double minCost = Double.MAX_VALUE;

        int r = (int) 6;

        for (int x = targetPos.getX() - r; x <= targetPos.getX() + r; x++) {
            for (int z = targetPos.getZ() - r; z <= targetPos.getZ() + r; z++) {
                for (int y = targetPos.getY() - 5; y <= targetPos.getY() + 3; y++) {
                    BlockPos candidate = new BlockPos(x, y, z);
                    if(blackList.contains(candidate))continue;
//                    if(!candidate.toString().equals("BlockPos{x=-604, y=85, z=-1046}")){
//                        continue;
//                    }
                    if (!isSafeToStand(world, candidate)) {
                        continue;
                    }

                    Vec3d eyePos = new Vec3d(x + 0.5, y + player.getEyeHeight(EntityPose.STANDING), z + 0.5);

                    for (float offset : offsetY) {
                        Vec3d adjustedTargetCenter = targetCenter.add(0, offset, 0);
                        if(adjustedTargetCenter.distanceTo(eyePos)>lookRadius)continue;
                        if (canSee(world, player, eyePos, adjustedTargetCenter, targetPos)) {
                            flag=true;
                            task.setLookAt(adjustedTargetCenter);
                            break;
                        }
                    }
                    if(!flag){
                        continue;
                    }else {
                        flag=false;
                    }
                    try {
                        double cost = getDistance(player.getX(), player.getY(), player.getZ(), x, y, z);
                        if (!Double.isNaN(cost) && !Double.isInfinite(cost) && cost >= 0) {
                            if (cost <= minCost) {
                                minCost = cost;
                                bestPos = candidate;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return bestPos;
    }

    private static boolean isSafeToStand(net.minecraft.world.World world, BlockPos pos) {
        // Must have solid ground below
        if (world.getBlockState(pos.down()).getCollisionShape(world, pos.down()).isEmpty()) return false;
        // Must have space for legs (air/water/grass)
        if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) return false;
        // Must have space for head
        if (!world.getBlockState(pos.up()).getCollisionShape(world, pos.up()).isEmpty()) return false;
        List<BlockPos> blockPos=minecraftAStar.findPath(MinecraftClient.getInstance().player.getBlockPos(),pos);
        if(blockPos.isEmpty())return false;
        boolean isFence=world.getBlockState(pos.down()).getBlock().getTranslationKey().contains("fence");
        boolean isBrick=world.getBlockState(pos.down()).getBlock().getTranslationKey().contains("slab");
        if(isFence)
            return false;
        return !isBrick;
    }

    private static boolean canSee(net.minecraft.world.World world, net.minecraft.entity.Entity entity, Vec3d start, Vec3d end, BlockPos targetPos) {
        RaycastContext ctx = new RaycastContext(
                start,
                end,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                entity
        );
        BlockHitResult hit = world.raycast(ctx);

        if (hit.getType() == HitResult.Type.MISS) return true;

        if (hit.getType() == HitResult.Type.BLOCK) {
            // Visible if we hit the target block itself
            if (hit.getBlockPos().equals(targetPos)) return true;
            // Or if it's a barrier (special case handling from original code)
            if (world.getBlockState(hit.getBlockPos()).getBlock() == Blocks.BARRIER) return true;
        }
        return false;
    }
}
