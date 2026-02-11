package wynngathering.client;



import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.pathing.NavigationType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

public class MinecraftAStar {

    private static final int MAX_SEARCH_NODES = 5000; // 限制搜索步数，防止卡死服务器/客户端





    /**
     * 计算从 start 到 end 的路径代价
     * @return 如果可达，返回路径总长度；如果不可达，返回 Double.MAX_VALUE
     */
    public double computePathCost(BlockPos start, BlockPos end) {
        List<BlockPos> path = findPath(start, end);
        if (path.isEmpty()) {
            return Double.MAX_VALUE;
        }
        
        // 返回路径的实际行走距离作为代价
        // 如果你需要时间作为代价，可以在这里除以玩家的移动速度 (例如 4.3 blocks/sec)
        return calculatePathLength(path);
    }

    /**
     * A* 寻路核心逻辑
     */
    public List<BlockPos> findPath(BlockPos start, BlockPos end) {
        if (!isWalkable(end)) {
             // 如果终点本身就是石头里或者岩浆里，直接放弃
             // 注意：有些任务可能在方块上方，这里需要根据你的具体任务逻辑调整
             // 如果任务是“挖掘方块”，则终点本身是不可行走的，需要修改这里为寻找终点附近的点
        }

        PriorityQueue<PathNode> openList = new PriorityQueue<>();
        Map<BlockPos, PathNode> openSetMap = new HashMap<>(); // 用于快速查找
        Set<BlockPos> closedSet = new HashSet<>();

        PathNode startNode = new PathNode(start);
        startNode.gCost = 0;
        startNode.hCost = getHeuristic(start, end);
        startNode.calculateFCost();

        openList.add(startNode);
        openSetMap.put(start, startNode);

        int nodesSearched = 0;

        while (!openList.isEmpty()) {
            if (nodesSearched++ > MAX_SEARCH_NODES) {
                // 搜索范围过大，强制停止，视为不可达
                return Collections.emptyList();
            }

            PathNode current = openList.poll();
            openSetMap.remove(current.pos);
            closedSet.add(current.pos);

            // 到达终点 (容错距离 1 格)
            if (current.pos.getManhattanDistance(end) <= 1) {
                return retracePath(current);
            }

            for (BlockPos neighborPos : getNeighbors(current.pos)) {
                if (closedSet.contains(neighborPos) || !isWalkable(neighborPos)) {
                    continue;
                }

                double moveCost = current.pos.getSquaredDistanceFromCenter(neighborPos.getX(), neighborPos.getY(), neighborPos.getZ());
                // 平地移动 sqrt(1) = 1, 对角线 sqrt(2) ≈ 1.414
                moveCost = Math.sqrt(moveCost);
                
                // 如果是跳跃 (Y轴增加)，增加额外代价，模拟跳跃耗时
                if (neighborPos.getY() > current.pos.getY()) {
                    moveCost += 0.8; 
                }

                double newGCost = current.gCost + moveCost;

                PathNode neighborNode = openSetMap.get(neighborPos);
                if (neighborNode == null) {
                    neighborNode = new PathNode(neighborPos);
                    neighborNode.gCost = newGCost;
                    neighborNode.hCost = getHeuristic(neighborPos, end);
                    neighborNode.parent = current;
                    neighborNode.calculateFCost();
                    
                    openList.add(neighborNode);
                    openSetMap.put(neighborPos, neighborNode);
                } else if (newGCost < neighborNode.gCost) {
                    // 发现更优路径
                    openList.remove(neighborNode); // 移除旧的以触发重新排序
                    neighborNode.gCost = newGCost;
                    neighborNode.parent = current;
                    neighborNode.calculateFCost();
                    openList.add(neighborNode);
                }
            }
        }

        return Collections.emptyList(); // 没找到路径
    }

    /**
     * 【核心判断】判断某个坐标是否可站立/通行
     * 对应你要求的 "True 表示可达 False 表示不可达"
     */
    private boolean isWalkable(BlockPos pos) {
        World world = net.minecraft.client.MinecraftClient.getInstance().world;
        // 1. 获取脚下的方块状态
        BlockState feetBlock = world.getBlockState(pos);
        // 2. 获取头顶的方块状态 (防止卡头)
        BlockState headBlock = world.getBlockState(pos.up());
        // 3. 获取脚底下的方块状态 (防止掉虚空)
        BlockState groundBlock = world.getBlockState(pos.down());

        // 简单的物理碰撞检查：脚部和头部必须没有碰撞体积
        // isPathfindable 是 Minecraft 原生方法，判断该方块是否允许寻路算法通过 (例如空气、水、草丛是 true，石头是 false)
        boolean isFeetClear = feetBlock.canPathfindThrough(NavigationType.LAND);
        boolean isHeadClear = headBlock.canPathfindThrough(NavigationType.LAND);
        // 判断是否是栅栏 和 台阶
        boolean isStair=groundBlock.getBlock().getTranslationKey().contains("stair");
        boolean isFence=groundBlock.getBlock().getTranslationKey().contains("fence");

        if(isFence)return false;

        // 简单的地面检查：脚下必须是实体方块 (或者水，如果允许游泳)
        // !groundBlock.isAir() 是最简单的判断，实际可能需要更复杂的判定 (如 isSolid)
//        System.out.println(isStair);
        boolean hasGround = !groundBlock.isAir(); 

        return isFeetClear && isHeadClear && hasGround;
    }

    private List<BlockPos> getNeighbors(BlockPos pos) {
        List<BlockPos> neighbors = new ArrayList<>();
        // 简化的邻居搜索：前后左右 + 上下台阶
        // 这里只是示例，你可以添加对角线
        int[] dx = {1, -1, 0, 0};
        int[] dz = {0, 0, 1, -1};

        for (int i = 0; i < 4; i++) {
            BlockPos target = pos.add(dx[i], 0, dz[i]);
            
            // 1. 平地移动
            neighbors.add(target);
            
            // 2. 向上跳一格 (假设头顶空间足够)
            neighbors.add(target.up());
            
            // 3. 向下跳一格
            neighbors.add(target.down());
        }
        return neighbors;
    }

    private double getHeuristic(BlockPos start, BlockPos end) {
        // 使用欧几里得距离作为启发式函数
        return Math.sqrt(start.getSquaredDistanceFromCenter(end.getX(), end.getY(), end.getZ()));
    }

    private List<BlockPos> retracePath(PathNode endNode) {
        List<BlockPos> path = new ArrayList<>();
        PathNode current = endNode;
        while (current != null) {
            path.add(current.pos);
            current = current.parent;
        }
        Collections.reverse(path);
        return path;
    }
    
    private double calculatePathLength(List<BlockPos> path) {
        double totalDist = 0;
        for (int i = 0; i < path.size() - 1; i++) {
            BlockPos a = path.get(i);
            BlockPos b = path.get(i+1);
            totalDist += Math.sqrt(a.getSquaredDistanceFromCenter(b.getX(), b.getY(), b.getZ()));
        }
        return totalDist;
    }
}