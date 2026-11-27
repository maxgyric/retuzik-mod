package com.retuzik.navigation;

import com.retuzik.entity.RetuzikEntity;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.jetbrains.annotations.Nullable;

/**
 * Оцінювач вузлів для A* (сам A* — ванільний PathFinder). Поверх звичайної ходьби додає:
 *  - драбини й ліани: вертикальні кроки вгору/вниз, якщо Ретузік стоїть у блоці, по якому можна лізти;
 *  - штраф за «складні місця» з NavigationMemory (там, де він уже застрягав).
 * Решту правил (двері, вода, вогонь, лава, обриви, ступеньки, неповні блоки) дає WalkNodeEvaluator,
 * а ціни небезпек задаються в RetuzikEntity через setPathfindingMalus.
 */
public class RetuzikNodeEvaluator extends WalkNodeEvaluator {
    @Nullable
    private NavigationMemory memory;
    private final IntOpenHashSet penalized = new IntOpenHashSet();

    @Override
    public void prepare(PathNavigationRegion region, Mob mob) {
        super.prepare(region, mob);
        this.memory = mob instanceof RetuzikEntity cat ? cat.getNavMemory() : null;
        this.penalized.clear();
    }

    @Override
    public void done() {
        super.done();
        this.memory = null;
        this.penalized.clear();
    }

    @Override
    public int getNeighbors(Node[] out, Node node) {
        int n = super.getNeighbors(out, node);
        n = this.addClimbNeighbors(out, n, node);
        if (this.memory != null) {
            for (int i = 0; i < n; i++) {
                Node nb = out[i];
                if (nb.costMalus < 0) continue;
                int hash = Node.createHash(nb.x, nb.y, nb.z);
                if (this.penalized.add(hash)) {
                    nb.costMalus += this.memory.malusAt(nb.x, nb.y, nb.z);
                }
            }
        }
        return n;
    }

    private int addClimbNeighbors(Node[] out, int n, Node node) {
        BlockPos here = new BlockPos(node.x, node.y, node.z);
        if (!this.isClimbable(here)) return n;
        for (int dy : new int[]{1, -1}) {
            if (n >= out.length) break;
            BlockPos p = here.offset(0, dy, 0);
            boolean ok;
            if (this.isClimbable(p)) {
                ok = true;
            } else if (dy > 0) {
                // вершина драбини: над нею має бути вільно
                PathType t = this.getPathType(this.currentContext, p.getX(), p.getY(), p.getZ());
                ok = t == PathType.OPEN || t == PathType.WALKABLE;
            } else {
                PathType t = this.getPathType(this.currentContext, p.getX(), p.getY(), p.getZ());
                ok = t == PathType.WALKABLE;
            }
            if (!ok) continue;
            Node nb = this.getNode(p.getX(), p.getY(), p.getZ());
            if (nb.closed) continue;
            if (nb.type == null || nb.type == PathType.BLOCKED || nb.type == PathType.OPEN) {
                nb.type = PathType.WALKABLE;
            }
            nb.costMalus = Math.max(nb.costMalus, 0.5f); // лізти трохи повільніше, ніж іти
            boolean dup = false;
            for (int i = 0; i < n; i++) {
                if (out[i] == nb) {
                    dup = true;
                    break;
                }
            }
            if (!dup) out[n++] = nb;
        }
        return n;
    }

    private boolean isClimbable(BlockPos pos) {
        BlockState st = this.currentContext.getBlockState(pos);
        return st.is(BlockTags.CLIMBABLE);
    }
}
