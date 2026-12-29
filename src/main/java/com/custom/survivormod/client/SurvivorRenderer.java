package com.custom.survivormod.client;

import com.custom.survivormod.SurvivorEntity;
import com.custom.survivormod.SurvivorMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SurvivorRenderer extends HumanoidMobRenderer<SurvivorEntity, PlayerModel<SurvivorEntity>> {
    private static final ResourceLocation[] SKINS = new ResourceLocation[] {
            new ResourceLocation(SurvivorMod.MOD_ID, "textures/entity/survivor/skin_0.png"),
            new ResourceLocation(SurvivorMod.MOD_ID, "textures/entity/survivor/skin_1.png"),
            new ResourceLocation(SurvivorMod.MOD_ID, "textures/entity/survivor/skin_2.png"),
            new ResourceLocation(SurvivorMod.MOD_ID, "textures/entity/survivor/skin_3.png"),
            new ResourceLocation(SurvivorMod.MOD_ID, "textures/entity/survivor/skin_4.png"),
            new ResourceLocation(SurvivorMod.MOD_ID, "textures/entity/survivor/skin_5.png")
    };

    private final PlayerModel<SurvivorEntity> classicModel;
    private final PlayerModel<SurvivorEntity> slimModel;

    public SurvivorRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.classicModel = this.model;
        this.slimModel = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(SurvivorEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        this.model = entity.isSlim() ? this.slimModel : this.classicModel;
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    protected void scale(SurvivorEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    public ResourceLocation getTextureLocation(SurvivorEntity entity) {
        int index = Math.floorMod(entity.getSkinVariant(), SKINS.length);
        return SKINS[index];
    }
}
