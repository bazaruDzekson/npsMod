package com.example.npcmod.client;

import com.example.npcmod.NpcConfig;
import com.example.npcmod.NpcMod;
import com.example.npcmod.NpcNet;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendereregistry.v1.EntityRendererRegistry;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class NpcClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.INSTANCE.register(NpcMod.NPC, (dispatcher, ctx) -> new NpcRenderer(dispatcher));

        ClientPlayNetworking.registerGlobalReceiver(NpcNet.OPEN_CONFIG, (client, handler, buf, rs) -> {
            int id = buf.readVarInt();
            String json = buf.readString(32767);
            String routesJson = buf.readString(32767);
            client.execute(() -> {
                List<String> routes = new Gson().fromJson(routesJson, new TypeToken<ArrayList<String>>() {}.getType());
                client.openScreen(new NpcConfigScreen(id, NpcConfig.fromJson(json), routes));
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(NpcNet.OPEN_DIALOGUE, (client, handler, buf, rs) -> {
            int id = buf.readVarInt();
            String name = buf.readString(256);
            String json = buf.readString(32767);
            client.execute(() -> {
                NpcConfig.Dialogue d = NpcConfig.GSON.fromJson(json, NpcConfig.Dialogue.class);
                if (d != null && d.isUsable()) client.openScreen(new NpcDialogueScreen(id, name, d));
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(NpcNet.SKIN_DATA, (client, handler, buf, rs) -> {
            String key = buf.readString(64);
            byte[] data = buf.readByteArray();
            client.execute(() -> NpcSkinCache.put(key, data));
        });
    }
}
