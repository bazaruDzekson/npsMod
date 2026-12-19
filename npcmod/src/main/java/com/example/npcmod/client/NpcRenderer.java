package com.example.npcmod.client;

import com.example.npcmod.entity.NpcEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Рендерит NPC моделью игрока; для каждого кадра выбирает модель «classic» (Steve) или «slim» (Alex). */
@Environment(EnvType.CLIENT)
public class NpcRenderer extends MobEntityRenderer<NpcEntity, PlayerEntityModel<NpcEntity>> {
    private final PlayerEntityModel<NpcEntity> wide = new PlayerEntityModel<>(0.0F, false);
    private final PlayerEntityModel<NpcEntity> slim = new PlayerEntityModel<>(0.0F, true);

    public NpcRenderer(EntityRenderDispatcher dispatcher) {
        super(dispatcher, new PlayerEntityModel<>(0.0F, false), 0.5F);
        addFeature(new HeldItemFeatureRenderer<>(this));
    }

    @Override
    public void render(NpcEntity e, float yaw, float tickDelta, MatrixStack m, VertexConsumerProvider vcp, int light) {
        this.model = e.isSlim() ? slim : wide;
        super.render(e, yaw, tickDelta, m, vcp, light);
    }

    @Override
    public Identifier getTexture(NpcEntity e) {
        return NpcSkinCache.get(e.getSkinKey(), e.isSlim());
    }
}
