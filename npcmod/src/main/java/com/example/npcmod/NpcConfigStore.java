package com.example.npcmod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Чтение/запись JSON-файлов NPC (по одному файлу на UUID существа). */
public final class NpcConfigStore {
    private NpcConfigStore() {}

    private static Path dir() { return NpcMod.serverDir().resolve("npcs"); }

    public static NpcConfig load(UUID id) {
        Path f = dir().resolve(id + ".json");
        try {
            if (Files.exists(f)) return NpcConfig.fromJson(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
        } catch (IOException e) {
            NpcMod.LOG.error("Cannot read NPC config {}", f, e);
        }
        return new NpcConfig().sanitize();
    }

    public static void save(UUID id, NpcConfig cfg) {
        try {
            Files.createDirectories(dir());
            Files.write(dir().resolve(id + ".json"), cfg.toPrettyJson().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            NpcMod.LOG.error("Cannot write NPC config", e);
        }
    }
}
