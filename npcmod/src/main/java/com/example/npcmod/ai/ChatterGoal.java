package com.example.npcmod.ai;

import com.example.npcmod.entity.NpcEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Фоновая болтовня двух соседних NPC (приоритет CHATTER).
 * Цель завершается сама, как только любой из участников выходит из состояния CHATTER —
 * именно так игрок «перебивает» разговор (см. NpcEntity#beginPlayer).
 */
public class ChatterGoal extends Goal {
    private static final String[] DEFAULT = {
            "Хорошая сегодня погода, не правда ли?",
            "Слышал, в округе опять неспокойно.",
            "Как твои дела?",
            "Говорят, на севере видели странные огни.",
            "Мне скоро нужно возвращаться к делам."
    };

    private final NpcEntity npc;
    private NpcEntity partner;
    private int line, total, timer, cooldown = 100;

    public ChatterGoal(NpcEntity npc) {
        this.npc = npc;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (cooldown > 0) { cooldown--; return false; }
        if (npc.state != NpcEntity.Interaction.IDLE || npc.getRandom().nextInt(40) != 0) return false;
        List<NpcEntity> near = npc.world.getEntitiesByClass(NpcEntity.class, npc.getBoundingBox().expand(10.0),
                e -> e != npc && e.isAlive() && e.state == NpcEntity.Interaction.IDLE);
        partner = near.stream().min(Comparator.comparingDouble(npc::squaredDistanceTo)).orElse(null);
        return partner != null && npc.squaredDistanceTo(partner) <= 100.0;
    }

    @Override
    public boolean shouldContinue() {
        return npc.state == NpcEntity.Interaction.CHATTER
                && partner != null && partner.isAlive()
                && partner.state == NpcEntity.Interaction.CHATTER && partner.chatPartner == npc
                && line < total && npc.squaredDistanceTo(partner) <= 196.0;
    }

    @Override
    public void start() {
        npc.state = NpcEntity.Interaction.CHATTER;
        partner.state = NpcEntity.Interaction.CHATTER;
        npc.chatPartner = partner;
        partner.chatPartner = npc;
        line = 0;
        total = 4 + npc.getRandom().nextInt(4);
        timer = 10;
    }

    @Override
    public void tick() {
        npc.getLookControl().lookAt(partner, 30.0F, 30.0F);
        partner.getLookControl().lookAt(npc, 30.0F, 30.0F);
        if (--timer <= 0) {
            say(line % 2 == 0 ? npc : partner);
            line++;
            timer = 50 + npc.getRandom().nextInt(40);
        }
    }

    private void say(NpcEntity s) {
        List<String> pool = s.config.chatter;
        String text = pool.isEmpty() ? DEFAULT[s.getRandom().nextInt(DEFAULT.length)]
                : pool.get(s.getRandom().nextInt(pool.size()));
        Text msg = new LiteralText("<" + s.config.name + "> " + text);
        s.swingHand(Hand.MAIN_HAND);
        for (PlayerEntity p : s.world.getPlayers()) {
            if (p.squaredDistanceTo(s) < 24 * 24) p.sendMessage(msg, false);
        }
    }

    @Override
    public void stop() {
        if (npc.state == NpcEntity.Interaction.CHATTER) npc.state = NpcEntity.Interaction.IDLE;
        if (partner != null) {
            if (partner.state == NpcEntity.Interaction.CHATTER && partner.chatPartner == npc) {
                partner.state = NpcEntity.Interaction.IDLE;
            }
            if (partner.chatPartner == npc) partner.chatPartner = null;
        }
        npc.chatPartner = null;
        partner = null;
        cooldown = 400 + npc.getRandom().nextInt(400);
    }
}
