package com.example.npcmod.client;

import com.example.npcmod.NpcMod;
import com.example.npcmod.NpcNet;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Клиентский кэш скинов: ключ -> динамическая текстура. Неизвестный ключ запрашивается у сервера. */
public final class NpcSkinCache {
    private NpcSkinCache() {}

    private static final Map<String, Identifier> TEX = new HashMap<>();
    private static final Set<String> PENDING = new HashSet<>();

    private static Identifier fallback(boolean slim) {
        return new Identifier("textures/entity/" + (slim ? "alex" : "steve") + ".png");
    }

    public static Identifier get(String key, boolean slim) {
        if (key == null || key.isEmpty()) return fallback(slim);
        Identifier id = TEX.get(key);
        if (id != null) return id;
        if (PENDING.add(key)) {
            PacketByteBuf b = PacketByteBufs.create();
            b.writeString(key);
            ClientPlayNetworking.send(NpcNet.REQUEST_SKIN, b);
        }
        return fallback(slim);
    }

    public static void put(String key, byte[] png) {
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            if (img.getHeight() == 32) img = convertLegacy(img);   // 64x32 -> 64x64
            stripAlpha(img, 0, 0, 32, 16);
            stripAlpha(img, 0, 16, 64, 32);
            stripAlpha(img, 16, 48, 48, 64);
            Identifier id = MinecraftClient.getInstance().getTextureManager()
                    .registerDynamicTexture("npcmod_" + key, new NativeImageBackedTexture(img));
            TEX.put(key, id);
        } catch (Exception e) {
            NpcMod.LOG.error("Bad skin texture {}", key, e);
        }
    }

    /** Как в ванили: старый формат 64x32 дополняется зеркальными левыми рукой и ногой. */
    private static NativeImage convertLegacy(NativeImage old) {
        NativeImage n = new NativeImage(64, 64, true);
        n.copyFrom(old);
        old.close();
        n.fillRect(0, 32, 64, 32, 0);
        n.copyRect(4, 16, 16, 32, 4, 4, true, false);
        n.copyRect(8, 16, 16, 32, 4, 4, true, false);
        n.copyRect(0, 20, 24, 32, 4, 12, true, false);
        n.copyRect(4, 20, 16, 32, 4, 12, true, false);
        n.copyRect(8, 20, 8, 32, 4, 12, true, false);
        n.copyRect(12, 20, 16, 32, 4, 12, true, false);
        n.copyRect(44, 16, -8, 32, 4, 4, true, false);
        n.copyRect(48, 16, -8, 32, 4, 4, true, false);
        n.copyRect(40, 20, 0, 32, 4, 12, true, false);
        n.copyRect(44, 20, -8, 32, 4, 12, true, false);
        n.copyRect(48, 20, -16, 32, 4, 12, true, false);
        n.copyRect(52, 20, -8, 32, 4, 12, true, false);
        return n;
    }

    /** Базовый слой тела должен быть непрозрачным (внешний слой — нет). */
    private static void stripAlpha(NativeImage img, int x0, int y0, int x1, int y1) {
        for (int x = x0; x < x1; x++)
            for (int y = y0; y < y1; y++)
                img.setPixelColor(x, y, img.getPixelColor(x, y) | 0xFF000000);
    }
}
