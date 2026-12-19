package com.example.npcmod;

import com.google.gson.reflect.TypeToken;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Глобальное хранилище маршрутов: config/npcmod/server/routes.json (имя -> список [x,y,z]). */
public final class RouteStore {
    private RouteStore() {}

    private static final Type TYPE = new TypeToken<TreeMap<String, List<int[]>>>() {}.getType();
    private static Map<String, List<int[]>> routes = new TreeMap<>();

    private static Path file() { return NpcMod.serverDir().resolve("routes.json"); }

    public static synchronized void load() {
        try {
            if (Files.exists(file())) {
                Map<String, List<int[]>> m = NpcConfig.GSON.fromJson(
                        new String(Files.readAllBytes(file()), StandardCharsets.UTF_8), TYPE);
                if (m != null) routes = m;
            }
        } catch (Exception e) {
            NpcMod.LOG.error("Cannot read routes", e);
        }
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), NpcConfig.GSON.toJson(routes, TYPE).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            NpcMod.LOG.error("Cannot write routes", e);
        }
    }

    public static synchronized void put(String name, List<int[]> pts) { routes.put(name, pts); save(); }
    public static synchronized boolean has(String name) { return routes.containsKey(name); }
    public static synchronized List<String> names() { return new ArrayList<>(routes.keySet()); }

    public static synchronized List<BlockPos> get(String name) {
        List<int[]> l = routes.get(name);
        if (l == null) return null;
        List<BlockPos> out = new ArrayList<>(l.size());
        for (int[] a : l) if (a != null && a.length == 3) out.add(new BlockPos(a[0], a[1], a[2]));
        return out;
    }
}
