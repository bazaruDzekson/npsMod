package com.example.npcmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.util.*;

/**
 * Полная конфигурация одного NPC. Хранится в config/npcmod/server/npcs/&lt;uuid&gt;.json.
 * Диалог — ориентированный граф: узел (реплика) + ответы, каждый ответ указывает id следующего узла.
 * Циклы и возвраты получаются сами собой (ответ может вести на любой узел);
 * спец-значение "@back" возвращает на предыдущий узел, "" завершает диалог.
 */
public class NpcConfig {
    public enum RouteMode { PATROL, ONCE, LOOP }

    public static class Option {
        public String text = "Ответ";
        public String next = "";
    }

    public static class Node {
        public String text = "";
        public List<Option> options = new ArrayList<>();
    }

    public static class Dialogue {
        public String start = "";
        public Map<String, Node> nodes = new LinkedHashMap<>();

        public boolean isUsable() {
            return start != null && nodes != null && nodes.containsKey(start);
        }
    }

    public String name = "NPC";
    public String skin = "";          // ключ скина (16 hex), выставляется только сервером
    public boolean slim = false;      // true = тонкие руки (Alex)
    public Dialogue dialogue = new Dialogue();
    public List<String> chatter = new ArrayList<>();
    public String routeId = "";
    public boolean routeEnabled = false;
    public RouteMode routeMode = RouteMode.PATROL;

    private static final Gson WIRE = new Gson();
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public String toJson() { return WIRE.toJson(this); }
    public String toPrettyJson() { return GSON.toJson(this); }

    public static NpcConfig fromJson(String json) {
        try {
            NpcConfig c = WIRE.fromJson(json, NpcConfig.class);
            return (c == null ? new NpcConfig() : c).sanitize();
        } catch (JsonParseException e) {
            return new NpcConfig().sanitize();
        }
    }

    /** Приводит конфиг в безопасное состояние (данные могут прийти от клиента или из руками правленого файла). */
    public NpcConfig sanitize() {
        if (name == null || name.trim().isEmpty()) name = "NPC";
        if (name.length() > 48) name = name.substring(0, 48);
        if (skin == null || !skin.matches("[0-9a-f]{16}")) skin = "";
        if (dialogue == null) dialogue = new Dialogue();
        if (dialogue.nodes == null) dialogue.nodes = new LinkedHashMap<>();
        dialogue.nodes.values().removeIf(Objects::isNull);
        for (Node n : dialogue.nodes.values()) {
            if (n.text == null) n.text = "";
            if (n.options == null) n.options = new ArrayList<>();
            n.options.removeIf(Objects::isNull);
            for (Option o : n.options) {
                if (o.text == null) o.text = "";
                if (o.next == null) o.next = "";
            }
            if (n.options.size() > 8) n.options.subList(8, n.options.size()).clear();
        }
        if (dialogue.start == null || !dialogue.nodes.containsKey(dialogue.start)) {
            dialogue.start = dialogue.nodes.isEmpty() ? "" : dialogue.nodes.keySet().iterator().next();
        }
        if (chatter == null) chatter = new ArrayList<>();
        chatter.removeIf(s -> s == null || s.trim().isEmpty());
        if (chatter.size() > 64) chatter.subList(64, chatter.size()).clear();
        if (routeId == null) routeId = "";
        if (routeMode == null) routeMode = RouteMode.PATROL;
        return this;
    }
}
