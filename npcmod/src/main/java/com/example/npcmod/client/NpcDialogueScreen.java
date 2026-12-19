package com.example.npcmod.client;

import com.example.npcmod.NpcConfig;
import com.example.npcmod.NpcNet;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.LiteralText;
import net.minecraft.text.OrderedText;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** Окно диалога: навигация по графу узлов локально, сервер уведомляется только о закрытии. */
public class NpcDialogueScreen extends Screen {
    private final int entityId;
    private final String npcName;
    private final NpcConfig.Dialogue d;
    private String cur;
    private final Deque<String> history = new ArrayDeque<>();
    private List<OrderedText> lines = Collections.emptyList();
    private int boxTop;

    public NpcDialogueScreen(int entityId, String npcName, NpcConfig.Dialogue d) {
        super(new LiteralText(npcName));
        this.entityId = entityId;
        this.npcName = npcName;
        this.d = d;
        this.cur = d.start;
    }

    @Override
    protected void init() {
        NpcConfig.Node n = d.nodes.get(cur);
        if (n == null) { onClose(); return; }
        int bw = Math.min(width - 40, 320), x = (width - bw) / 2;
        lines = textRenderer.wrapLines(new LiteralText(n.text), bw - 16);
        int count = Math.max(1, n.options.size());
        int top = height - 20 - count * 24;
        boxTop = top - lines.size() * 10 - 34;
        if (n.options.isEmpty()) {
            addButton(new ButtonWidget(x, top, bw, 20, new LiteralText("[Закрыть]"), b -> onClose()));
        } else {
            for (int i = 0; i < n.options.size(); i++) {
                NpcConfig.Option o = n.options.get(i);
                addButton(new ButtonWidget(x, top + i * 24, bw, 20, new LiteralText(o.text), b -> choose(o.next)));
            }
        }
    }

    private void choose(String next) {
        if (next.isEmpty()) { onClose(); return; }
        if ("@back".equals(next)) {
            if (history.isEmpty()) { onClose(); return; }
            cur = history.pop();
        } else if (!d.nodes.containsKey(next)) {
            onClose(); return;
        } else {
            history.push(cur);
            cur = next;
        }
        init(client, width, height);
    }

    @Override
    public void render(MatrixStack m, int mx, int my, float delta) {
        renderBackground(m);
        int bw = Math.min(width - 40, 320), x = (width - bw) / 2;
        fill(m, x - 4, boxTop, x + bw + 4, boxTop + lines.size() * 10 + 28, 0xC0000000);
        drawStringWithShadow(m, textRenderer, npcName, x + 4, boxTop + 5, 0xFFD54F);
        int y = boxTop + 20;
        for (OrderedText l : lines) { textRenderer.drawWithShadow(m, l, x + 4, y, 0xFFFFFF); y += 10; }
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
