package com.example.npcmod.entity;

import com.example.npcmod.NpcConfig;
import com.example.npcmod.NpcConfigStore;
import com.example.npcmod.NpcMod;
import com.example.npcmod.NpcNet;
import com.example.npcmod.ai.ChatterGoal;
import com.example.npcmod.ai.RouteGoal;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * NPC. Состояние взаимодействия (приоритеты): IDLE(0) < CHATTER(1) < PLAYER(2).
 * Игрок всегда «перебивает» болтовню: см. {@link #beginPlayer}.
 */
public class NpcEntity extends PathAwareEntity {
    private static final TrackedData<String> SKIN = DataTracker.registerData(NpcEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Boolean> SLIM = DataTracker.registerData(NpcEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    public enum Interaction { IDLE, CHATTER, PLAYER }

    // --- серверное состояние ---
    public Interaction state = Interaction.IDLE;
    public NpcEntity chatPartner;
    public NpcConfig config = new NpcConfig();
    public int routeIdx = 0, routeDir = 1;
    public boolean routeDone = false;
    private UUID talker;
    private int holdTicks;
    private boolean loaded;
    private PlayerEntity lookTarget;
    private int lookTicks;

    public NpcEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setInvulnerable(true);
        setPersistent();
        ((MobNavigation) getNavigation()).setCanPathThroughDoors(true);
        setPathfindingPenalty(PathNodeType.LAVA, -1.0F);      // лава — непроходима
        setPathfindingPenalty(PathNodeType.DANGER_FIRE, -1.0F);
        setPathfindingPenalty(PathNodeType.DAMAGE_FIRE, -1.0F);
    }

    public static DefaultAttributeContainer.Builder createNpcAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64.0D); // дальность A* (по умолчанию 16)
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(SKIN, "");
        dataTracker.startTracking(SLIM, false);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new RouteGoal(this));
        goalSelector.add(2, new ChatterGoal(this));
        goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 6.0F) {
            @Override public boolean canStart() { return state == Interaction.IDLE && super.canStart(); }
        });
        goalSelector.add(4, new LookAroundGoal(this) {
            @Override public boolean canStart() { return state == Interaction.IDLE && super.canStart(); }
        });
    }

    @Override public boolean canImmediatelyDespawn(double d) { return false; }

    // --- клиентские геттеры (tracked data) ---
    public String getSkinKey() { return dataTracker.get(SKIN); }
    public boolean isSlim() { return dataTracker.get(SLIM); }

    // --- конфиг ---
    private void ensureLoaded() {
        if (loaded || world.isClient) return;
        loaded = true;
        config = NpcConfigStore.load(getUuid());
        applyConfig();
    }

    private void applyConfig() {
        setCustomName(new LiteralText(config.name));
        setCustomNameVisible(true);
        dataTracker.set(SKIN, config.skin);
        dataTracker.set(SLIM, config.slim);
    }

    public void applyClientConfig(NpcConfig in) {
        in.skin = config.skin; // скин меняется только через UPLOAD_SKIN
        config = in.sanitize();
        routeIdx = 0; routeDir = 1; routeDone = false;
        NpcConfigStore.save(getUuid(), config);
        applyConfig();
    }

    public void setSkin(String key, boolean slim) {
        config.skin = key;
        config.slim = slim;
        NpcConfigStore.save(getUuid(), config);
        applyConfig();
    }

    // --- взаимодействие ---
    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (world.isClient) return ActionResult.SUCCESS;
        ensureLoaded();
        ServerPlayerEntity sp = (ServerPlayerEntity) player;
        net.minecraft.item.Item held = player.getMainHandStack().getItem();

        if (held == NpcMod.WAND) {
            if (!NpcMod.canEdit(sp)) {
                sp.sendMessage(new LiteralText("§cНет прав на настройку NPC"), true);
                return ActionResult.FAIL;
            }
            beginPlayer(sp, 20 * 120);     // замораживаем NPC на время настройки
            NpcNet.sendOpenConfig(sp, this);
            return ActionResult.SUCCESS;
        }
        if (held == NpcMod.PATHFINDER) return ActionResult.PASS;

        if (config.dialogue.isUsable()) {
            beginPlayer(sp, 20 * 120);
            NpcNet.sendDialogue(sp, this);
        } else {
            beginPlayer(sp, 60);
            sp.sendMessage(new LiteralText("<" + config.name + "> ..."), false);
        }
        return ActionResult.SUCCESS;
    }

    /** Игрок «перебивает» всё: обрывает болтовню (у обоих NPC) и забирает внимание на себя. */
    public void beginPlayer(ServerPlayerEntity p, int hold) {
        if (chatPartner != null) {
            NpcEntity o = chatPartner;
            chatPartner = null;
            o.chatPartner = null;
            if (o.state == Interaction.CHATTER) {
                o.state = Interaction.IDLE;
                o.lookTarget = p;      // собеседник тоже смотрит на игрока
                o.lookTicks = 60;
            }
        }
        state = Interaction.PLAYER;
        talker = p.getUuid();
        holdTicks = hold;
    }

    public void endPlayer(ServerPlayerEntity p) {
        if (state == Interaction.PLAYER && p.getUuid().equals(talker)) endPlayer();
    }

    private void endPlayer() {
        if (state == Interaction.PLAYER) { state = Interaction.IDLE; talker = null; }
    }

    @Override
    protected void mobTick() {
        if (world.isClient) return;
        super.mobTick();
        ensureLoaded();

        if (state == Interaction.PLAYER) {
            PlayerEntity p = talker == null ? null : world.getPlayerByUuid(talker);
            if (p == null || --holdTicks <= 0 || squaredDistanceTo(p) > 144) {
                endPlayer();
            } else {
                freeze();
                getLookControl().lookAt(p, 30.0F, 30.0F);
            }
        } else if (state == Interaction.CHATTER) {
            freeze();
        } else if (lookTicks > 0 && lookTarget != null) {
            lookTicks--;
            getLookControl().lookAt(lookTarget, 30.0F, 30.0F);
        }
    }

    /** Полная остановка: путь сбрасывается, MoveControl получает цель «на месте». */
    private void freeze() {
        getNavigation().stop();
        setForwardSpeed(0);
        setSidewaysSpeed(0);
        getMoveControl().moveTo(getX(), getY(), getZ(), 0.0D);
    }
}
