package com.example.npcmod.ai;

import com.example.npcmod.NpcConfig;
import com.example.npcmod.RouteStore;
import com.example.npcmod.entity.NpcEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.util.math.BlockPos;

import java.util.EnumSet;
import java.util.List;

/** Ходит по точкам маршрута встроенным A* (EntityNavigation). Работает только в состоянии IDLE. */
public class RouteGoal extends Goal {
    private final NpcEntity npc;
    private int stuck;
    private double lastDist = Double.MAX_VALUE;

    public RouteGoal(NpcEntity npc) {
        this.npc = npc;
        setControls(EnumSet.of(Control.MOVE));
    }

    private List<BlockPos> route() {
        NpcConfig c = npc.config;
        if (!c.routeEnabled || c.routeId.isEmpty() || npc.routeDone) return null;
        List<BlockPos> p = RouteStore.get(c.routeId);
        return (p == null || p.isEmpty()) ? null : p;
    }

    @Override public boolean canStart() { return npc.state == NpcEntity.Interaction.IDLE && route() != null; }
    @Override public boolean shouldContinue() { return canStart(); }
    @Override public void start() { stuck = 0; lastDist = Double.MAX_VALUE; }
    @Override public void stop() { npc.getNavigation().stop(); }

    @Override
    public void tick() {
        List<BlockPos> pts = route();
        if (pts == null) return;
        if (npc.routeIdx >= pts.size()) npc.routeIdx = 0;
        BlockPos t = pts.get(npc.routeIdx);

        double dx = t.getX() + 0.5 - npc.getX(), dz = t.getZ() + 0.5 - npc.getZ();
        double dy = t.getY() - npc.getY();
        double h = dx * dx + dz * dz;

        if (h < 2.25 && Math.abs(dy) < 2.0) {   // дошли до точки
            advance(pts.size());
            stuck = 0;
            return;
        }

        EntityNavigation nav = npc.getNavigation();
        if (nav.isIdle() && !nav.startMovingTo(t.getX() + 0.5, t.getY(), t.getZ() + 0.5, 1.0D)) {
            stuck += 10;                         // путь не найден
        }
        if (npc.age % 20 == 0) {                 // контроль прогресса раз в секунду
            if (lastDist - h > 0.25) stuck = 0;
            lastDist = h;
        }
        if (++stuck > 200) {                     // застрял ~10 c — пропускаем точку, чтобы не зависнуть
            advance(pts.size());
            stuck = 0;
            nav.stop();
        }
    }

    private void advance(int n) {
        switch (npc.config.routeMode) {
            case LOOP:
                npc.routeIdx = (npc.routeIdx + 1) % n;
                break;
            case ONCE:
                if (npc.routeIdx >= n - 1) npc.routeDone = true; else npc.routeIdx++;
                break;
            default: // PATROL: туда-обратно
                if (n == 1) break;
                if (npc.routeIdx + npc.routeDir >= n || npc.routeIdx + npc.routeDir < 0) npc.routeDir = -npc.routeDir;
                npc.routeIdx += npc.routeDir;
        }
    }
}
