package wynngathering.client;

import net.minecraft.util.math.BlockPos;

import java.util.List;

public class DebugData {
    public static BlockPos bestTaskPos=null;
    public static TaskManager.GatheringTask bestTask=null;
    public static int cooldown=60000;
    public static List<BlockPos> lastNodes;
}
