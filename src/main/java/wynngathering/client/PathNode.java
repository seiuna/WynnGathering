package wynngathering.client;

import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.NotNull;

public class PathNode implements Comparable<PathNode> {
    public final BlockPos pos;
    public PathNode parent;
    
    public double gCost; // 离起点的真实代价
    public double hCost; // 离终点的预估代价 (Heuristic)
    public double fCost; // 总代价 G + H

    public PathNode(BlockPos pos) {
        this.pos = pos;
    }

    public void calculateFCost() {
        this.fCost = this.gCost + this.hCost;
    }

    @Override
    public int compareTo(@NotNull PathNode other) {
        return Double.compare(this.fCost, other.fCost);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PathNode pathNode = (PathNode) o;
        return pos.equals(pathNode.pos);
    }

    @Override
    public int hashCode() {
        return pos.hashCode();
    }
}