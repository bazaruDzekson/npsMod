package com.example.npcmod;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

/** Серверное хранилище скинов: файлы config/npcmod/server/skins/&lt;sha1-prefix&gt;.png. */
public final class SkinStore {
    private SkinStore() {}

    private static Path dir() { return NpcMod.serverDir().resolve("skins"); }

    /** Проверяет PNG (64x64 или 64x32), сохраняет и возвращает ключ; null — если файл некорректен. */
    public static String store(byte[] png) {
        try {
            if (png == null || png.length == 0 || png.length > 32000) return null;
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
            if (img == null || img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(png)) sb.append(String.format("%02x", b));
            String key = sb.substring(0, 16);
            Files.createDirectories(dir());
            Path f = dir().resolve(key + ".png");
            if (!Files.exists(f)) Files.write(f, png);
            return key;
        } catch (Exception e) {
            NpcMod.LOG.warn("Skin rejected: {}", e.toString());
            return null;
        }
    }

    public static byte[] load(String key) {
        try {
            if (key == null || !key.matches("[0-9a-f]{16}")) return null;
            Path f = dir().resolve(key + ".png");
            return Files.exists(f) ? Files.readAllBytes(f) : null;
        } catch (Exception e) {
            return null;
        }
    }
}
