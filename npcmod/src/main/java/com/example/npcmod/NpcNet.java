package com.example.npcmod;

import com.example.npcmod.entity.NpcEntity;
import com.google.gson.Gson;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;

/**
 * Сетевой протокол. Лимит пакета клиент->сервер в 1.16.5 — 32767 байт,
 * поэтому скины и конфиги ограничены ~30 КБ.
 *   S2C: OPEN_CONFIG(id, configJson, routesJson), OPEN_DIALOGUE(id, name, dialogueJson), SKIN_DATA(key, png)
 *   C2S: SAVE_CONFIG(id, json), UPLOAD_SKIN(id, slim, png), REQUEST_SKIN(key), END(id)
 */
public final class NpcNet {
    private NpcNet() {}

    public static final Identifier OPEN_CONFIG = NpcMod.id("open_config");
    public static final Identifier OPEN_DIALOGUE = NpcMod.id("open_dialogue");
    public static final Identifier SKIN_DATA = NpcMod.id("skin_data");
    public static final Identifier SAVE_CONFIG = NpcMod.id("save_config");
    public static final Identifier UPLOAD_SKIN = NpcMod.id("upload_skin");
    public static final Identifier REQUEST_SKIN = NpcMod.id("request_skin");
    public static final Identifier END = NpcMod.id("end");

    private static NpcEntity find(ServerPlayerEntity p, int id) {
        Entity e = p.world.getEntityById(id);
        return (e instanceof NpcEntity && e.squaredDistanceTo(p) < 64 * 64) ? (NpcEntity) e : null;
    }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(SAVE_CONFIG, (server, player, handler, buf, rs) -> {
            int id = buf.readVarInt();
            String json = buf.readString(32767);
            server.execute(() -> {
                NpcEntity e = find(player, id);
                if (e != null && NpcMod.canEdit(player)) e.applyClientConfig(NpcConfig.fromJson(json));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(UPLOAD_SKIN, (server, player, handler, buf, rs) -> {
            int id = buf.readVarInt();
            boolean slim = buf.readBoolean();
            byte[] data = buf.readByteArray(32768);
            server.execute(() -> {
                NpcEntity e = find(player, id);
                if (e == null || !NpcMod.canEdit(player)) return;
                String key = SkinStore.store(data);
                if (key == null) player.sendMessage(new LiteralText("§cНеверный PNG: нужен 64x64 или 64x32, до 30 КБ"), false);
                else e.setSkin(key, slim);
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(REQUEST_SKIN, (server, player, handler, buf, rs) -> {
            String key = buf.readString(64);
            server.execute(() -> {
                byte[] d = SkinStore.load(key);
                if (d == null) return;
                PacketByteBuf out = PacketByteBufs.create();
                out.writeString(key);
                out.writeByteArray(d);
                ServerPlayNetworking.send(player, SKIN_DATA, out);
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(END, (server, player, handler, buf, rs) -> {
            int id = buf.readVarInt();
            server.execute(() -> {
                NpcEntity e = find(player, id);
                if (e != null) e.endPlayer(player);
            });
        });
    }

    public static void sendOpenConfig(ServerPlayerEntity p, NpcEntity npc) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(npc.getEntityId());
        b.writeString(npc.config.toJson());
        b.writeString(new Gson().toJson(RouteStore.names()));
        ServerPlayNetworking.send(p, OPEN_CONFIG, b);
    }

    public static void sendDialogue(ServerPlayerEntity p, NpcEntity npc) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(npc.getEntityId());
        b.writeString(npc.config.name);
        b.writeString(new Gson().toJson(npc.config.dialogue));
        ServerPlayNetworking.send(p, OPEN_DIALOGUE, b);
    }
}
