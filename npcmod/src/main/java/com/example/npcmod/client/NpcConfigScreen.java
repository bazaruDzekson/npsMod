package com.example.npcmod.client;

import com.example.npcmod.NpcConfig;
import com.example.npcmod.NpcNet;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.LiteralText;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * GUI палочки настройки. Вкладки: Скин / Диалоги / Маршрут / Болтовня.
 * Редактирует локальную копию конфига; «Сохранить» отправляет её на сервер целиком.
 * Скин отправляется отдельным пакетом по кнопке «Применить скин».
 */
public class NpcConfigScreen extends Screen {
    private enum Tab {
        SKIN("Скин"), DIALOGUE("Диалоги"), ROUTE("Маршрут"), CHATTER("Болтовня");
        final String title;
        Tab(String t) { title = t; }
    }

    private static final class Lbl {
        final int x, y; final String s;
        Lbl(int x, int y, String s) { this.x = x; this.y = y; this.s = s; }
    }

    private static final int PW = 340, MAX_OPTS = 5, NODES_PER_PAGE = 6, MAX_BYTES = 30000;

    private final int entityId;
    private final NpcConfig cfg;
    private final List<String> routes;
    private Tab tab = Tab.SKIN;
    private final List<TextFieldWidget> fields = new ArrayList<>();
    private final List<Lbl> labels = new ArrayList<>();

    private List<Path> skinFiles = new ArrayList<>();
    private int fileIdx = -1;
    private volatile byte[] pendingSkin;
    private volatile String status = "";
    private String urlText = "", chatText = "";

    private String selected;
    private int nodePage, nodeCounter;

    public NpcConfigScreen(int entityId, NpcConfig cfg, List<String> routes) {
        super(new LiteralText("NPC"));
        this.entityId = entityId;
        this.cfg = cfg;
        this.routes = routes == null ? new ArrayList<>() : routes;
        this.selected = cfg.dialogue.nodes.containsKey(cfg.dialogue.start) ? cfg.dialogue.start : null;
        this.nodeCounter = cfg.dialogue.nodes.size();
    }

    // ---------- helpers ----------
    private ButtonWidget btn(int x, int y, int w, String label, Runnable r) {
        return addButton(new ButtonWidget(x, y, w, 20, new LiteralText(label), b -> r.run()));
    }

    private TextFieldWidget field(int x, int y, int w, String value, int max, Consumer<String> onChange) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 18, LiteralText.EMPTY);
        f.setMaxLength(max);
        f.setText(value);
        f.setChangedListener(onChange);   // после setText, чтобы не вызвать лишний раз
        fields.add(f);
        return addButton(f);
    }

    private void rebuild() { init(client, width, height); }

    private static Path skinDir() { return FabricLoader.getInstance().getConfigDir().resolve("npcmod").resolve("skins"); }

    // ---------- layout ----------
    @Override
    protected void init() {
        fields.clear();
        labels.clear();
        int x0 = (width - PW) / 2, y0 = 10;
        Tab[] ts = Tab.values();
        for (int i = 0; i < ts.length; i++) {
            final Tab t = ts[i];
            btn(x0 + i * 85, y0, 82, (t == tab ? "» " : "") + t.title, () -> { tab = t; rebuild(); });
        }
        switch (tab) {
            case SKIN: initSkin(x0, y0 + 28); break;
            case DIALOGUE: initDialogue(x0, y0 + 24); break;
            case ROUTE: initRoute(x0, y0 + 28); break;
            default: initChatter(x0, y0 + 28);
        }
        btn(x0, height - 24, 70, "Сохранить", this::save);
        btn(x0 + 74, height - 24, 70, "Закрыть", this::onClose);
    }

    private void initSkin(int x, int y) {
        String label = (fileIdx >= 0 && fileIdx < skinFiles.size()) ? skinFiles.get(fileIdx).getFileName().toString() : "(не выбран)";
        btn(x, y, PW, "PNG из config/npcmod/skins: " + label, () -> {
            skinFiles = listSkins();
            if (skinFiles.isEmpty()) { status = "Папка пуста: положите PNG в config/npcmod/skins"; return; }
            fileIdx = (fileIdx + 1) % skinFiles.size();
            readFile();
            rebuild();
        });
        btn(x, y + 24, PW, "Руки: " + (cfg.slim ? "тонкие (Alex)" : "классические (Steve)"), () -> { cfg.slim = !cfg.slim; rebuild(); });
        labels.add(new Lbl(x, y + 54, "URL (http/https, PNG до 30 КБ):"));
        field(x, y + 66, PW - 110, urlText, 512, s -> urlText = s);
        btn(x + PW - 106, y + 64, 106, "Скачать URL", this::downloadUrl);
        btn(x, y + 92, PW, "Применить скин", this::applySkin);
    }

    private void initDialogue(int x, int y) {
        NpcConfig.Dialogue d = cfg.dialogue;
        labels.add(new Lbl(x, y + 5, "Имя:"));
        field(x + 30, y, PW - 30, cfg.name, 48, s -> cfg.name = s);
        y += 24;

        List<String> ids = new ArrayList<>(d.nodes.keySet());
        int pages = Math.max(1, (ids.size() + NODES_PER_PAGE - 1) / NODES_PER_PAGE);
        nodePage = Math.min(nodePage, pages - 1);
        for (int i = 0; i < NODES_PER_PAGE; i++) {
            int k = nodePage * NODES_PER_PAGE + i;
            if (k >= ids.size()) break;
            final String id = ids.get(k);
            String prev = textRenderer.trimToWidth(d.nodes.get(id).text, 62);
            String lbl = (id.equals(selected) ? "> " : "") + (id.equals(d.start) ? "★" : "") + id + " " + prev;
            btn(x, y + i * 21, 112, textRenderer.trimToWidth(lbl, 104), () -> { selected = id; rebuild(); });
        }
        int by = y + NODES_PER_PAGE * 21;
        btn(x, by, 26, "<", () -> { if (nodePage > 0) { nodePage--; rebuild(); } });
        btn(x + 28, by, 26, ">", () -> { nodePage++; rebuild(); });
        btn(x + 56, by, 56, "+ узел", this::addNode);

        final NpcConfig.Node n = selected == null ? null : d.nodes.get(selected);
        if (n == null) return;
        int rx = x + 120;
        labels.add(new Lbl(rx, y - 11, "Реплика NPC (узел " + selected + "):"));
        field(rx, y, PW - 120, n.text, 400, s -> n.text = s);
        final String sel = selected;
        btn(rx, y + 22, 104, sel.equals(d.start) ? "★ Это старт" : "Сделать стартом", () -> { d.start = sel; rebuild(); });
        btn(rx + 108, y + 22, 112, "Удалить узел", () -> deleteNode(sel));
        labels.add(new Lbl(rx, y + 47, "Ответы игрока → куда ведут:"));
        int oy = y + 58;
        for (int i = 0; i < n.options.size(); i++) {
            final NpcConfig.Option o = n.options.get(i);
            final int idx = i;
            field(rx, oy + i * 22 + 1, 105, o.text, 120, s -> o.text = s);
            btn(rx + 107, oy + i * 22, 92, "→ " + targetLabel(o.next), () -> { cycleTarget(o); rebuild(); });
            btn(rx + 201, oy + i * 22, 19, "✕", () -> { n.options.remove(idx); rebuild(); });
        }
        if (n.options.size() < MAX_OPTS) {
            btn(rx, oy + n.options.size() * 22, 104, "+ ответ", () -> { n.options.add(new NpcConfig.Option()); rebuild(); });
        }
    }

    private void initRoute(int x, int y) {
        btn(x, y, PW, "Маршрут: " + (cfg.routeId.isEmpty() ? "(нет)" : cfg.routeId), () -> {
            List<String> opts = new ArrayList<>();
            opts.add("");
            opts.addAll(routes);
            int i = opts.indexOf(cfg.routeId);
            cfg.routeId = opts.get((i + 1) % opts.size());
            rebuild();
        });
        btn(x, y + 24, PW, "Движение: " + (cfg.routeEnabled ? "включено" : "выключено"), () -> { cfg.routeEnabled = !cfg.routeEnabled; rebuild(); });
        btn(x, y + 48, PW, "Режим: " + modeLabel(cfg.routeMode), () -> {
            NpcConfig.RouteMode[] v = NpcConfig.RouteMode.values();
            cfg.routeMode = v[(cfg.routeMode.ordinal() + 1) % v.length];
            rebuild();
        });
        labels.add(new Lbl(x, y + 80, "Маршруты создаёт «Путеводитель»: ПКМ по земле — точка,"));
        labels.add(new Lbl(x, y + 92, "Shift+ПКМ — сохранить. Имя = имя предмета (наковальня)."));
        if (routes.isEmpty()) labels.add(new Lbl(x, y + 108, "§7Сохранённых маршрутов пока нет."));
    }

    private void initChatter(int x, int y) {
        labels.add(new Lbl(x, y - 10, "Реплики для болтовни с соседними NPC (пусто = стандартные):"));
        field(x, y + 2, PW - 90, chatText, 160, s -> chatText = s);
        btn(x + PW - 86, y, 86, "Добавить", () -> {
            if (!chatText.trim().isEmpty() && cfg.chatter.size() < 64) { cfg.chatter.add(chatText.trim()); chatText = ""; rebuild(); }
        });
        for (int i = 0; i < Math.min(7, cfg.chatter.size()); i++) {
            final int idx = i;
            btn(x, y + 26 + i * 22, PW, "✕ " + textRenderer.trimToWidth(cfg.chatter.get(i), PW - 30), () -> { cfg.chatter.remove(idx); rebuild(); });
        }
    }

    // ---------- dialogue editing ----------
    private String targetLabel(String next) {
        if (next.isEmpty()) return "конец";
        if ("@back".equals(next)) return "назад";
        return next;
    }

    private void cycleTarget(NpcConfig.Option o) {
        List<String> t = new ArrayList<>();
        t.add("");
        t.add("@back");
        t.addAll(cfg.dialogue.nodes.keySet());
        int i = t.indexOf(o.next);
        o.next = t.get((i + 1) % t.size());
    }

    private void addNode() {
        String id;
        do { id = "n" + (++nodeCounter); } while (cfg.dialogue.nodes.containsKey(id));
        NpcConfig.Node n = new NpcConfig.Node();
        n.text = "Привет!";
        cfg.dialogue.nodes.put(id, n);
        if (cfg.dialogue.nodes.size() == 1) cfg.dialogue.start = id;
        selected = id;
        rebuild();
    }

    private void deleteNode(String id) {
        cfg.dialogue.nodes.remove(id);
        for (NpcConfig.Node n : cfg.dialogue.nodes.values())
            for (NpcConfig.Option o : n.options) if (id.equals(o.next)) o.next = "";
        if (id.equals(cfg.dialogue.start))
            cfg.dialogue.start = cfg.dialogue.nodes.isEmpty() ? "" : cfg.dialogue.nodes.keySet().iterator().next();
        selected = cfg.dialogue.nodes.isEmpty() ? null : cfg.dialogue.start;
        rebuild();
    }

    private static String modeLabel(NpcConfig.RouteMode m) {
        switch (m) {
            case ONCE: return "один раз";
            case LOOP: return "цикл";
            default: return "патруль (туда-обратно)";
        }
    }

    // ---------- skin ----------
    private List<Path> listSkins() {
        try {
            Files.createDirectories(skinDir());
            try (Stream<Path> s = Files.list(skinDir())) {
                return s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".png")).sorted().collect(Collectors.toList());
            }
        } catch (Exception e) {
            status = "Ошибка чтения папки: " + e.getMessage();
            return new ArrayList<>();
        }
    }

    private void readFile() {
        try {
            byte[] b = Files.readAllBytes(skinFiles.get(fileIdx));
            if (b.length > MAX_BYTES) { pendingSkin = null; status = "Файл больше 30 КБ"; return; }
            pendingSkin = b;
            status = "Файл выбран, нажмите «Применить скин»";
        } catch (Exception e) {
            status = "Ошибка: " + e.getMessage();
        }
    }

    private void downloadUrl() {
        final String u = urlText.trim();
        if (!(u.startsWith("http://") || u.startsWith("https://"))) { status = "Нужен http(s) URL"; return; }
        status = "Загрузка...";
        Thread t = new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "npcmod");
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = in.read(buf)) > 0) {
                        out.write(buf, 0, r);
                        if (out.size() > MAX_BYTES) { pendingSkin = null; status = "Файл больше 30 КБ"; return; }
                    }
                    pendingSkin = out.toByteArray();
                    status = "Скачано " + pendingSkin.length + " Б, нажмите «Применить скин»";
                }
            } catch (Exception e) {
                status = "Ошибка: " + e.getMessage();
            }
        }, "npcmod-skin-download");
        t.setDaemon(true);
        t.start();
    }

    private void applySkin() {
        byte[] data = pendingSkin;
        if (data == null) { status = "Сначала выберите файл или URL"; return; }
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(entityId);
        b.writeBoolean(cfg.slim);
        b.writeByteArray(data);
        ClientPlayNetworking.send(NpcNet.UPLOAD_SKIN, b);
        status = "Скин отправлен на сервер";
    }

    // ---------- save / lifecycle ----------
    private void save() {
        String json = cfg.toJson();
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) { status = "Конфиг слишком большой (>30 КБ)"; return; }
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(entityId);
        b.writeString(json);
        ClientPlayNetworking.send(NpcNet.SAVE_CONFIG, b);
        status = "Сохранено";
    }

    @Override
    public void tick() { for (TextFieldWidget f : fields) f.tick(); }

    @Override
    public void render(MatrixStack m, int mx, int my, float delta) {
        renderBackground(m);
        int x0 = (width - PW) / 2;
        fill(m, x0 - 6, 5, x0 + PW + 6, height - 3, 0xB0101010);
        for (Lbl l : labels) drawStringWithShadow(m, textRenderer, l.s, l.x, l.y, 0xDDDDDD);
        if (!status.isEmpty()) {
            drawStringWithShadow(m, textRenderer, textRenderer.trimToWidth(status, PW - 150), x0 + 150, height - 18, 0xFFD54F);
        }
        super.render(m, mx, my, delta);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(entityId);
        ClientPlayNetworking.send(NpcNet.END, b);   // сервер размораживает NPC
    }
}
