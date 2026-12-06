package com.herogolem.client;

import com.herogolem.HeroGolemMod;
import com.herogolem.entity.HeroGolemEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Uses the vanilla iron-golem model (so all vanilla animations work) with custom textures,
 * a sword in the hand and tinted armour plating for every equipped armour piece.
 */
public class HeroGolemRenderer extends MobRenderer<HeroGolemEntity, IronGolemModel<HeroGolemEntity>> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(HeroGolemMod.MODID, "textures/entity/hero_golem.png");
    private static final ResourceLocation TEXTURE_ULTIMATE =
            new ResourceLocation(HeroGolemMod.MODID, "textures/entity/hero_golem_ultimate.png");

    public HeroGolemRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new IronGolemModel<>(ctx.bakeLayer(ModelLayers.IRON_GOLEM)), 0.7F);
        this.addLayer(new HeroArmorLayer(this));
        this.addLayer(new HeroHandItemLayer(this, ctx.getItemRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(HeroGolemEntity entity) {
        return entity.isUltimate() ? TEXTURE_ULTIMATE : TEXTURE;
    }

    @Override
    protected void scale(HeroGolemEntity entity, PoseStack poseStack, float partialTick) {
        float s = entity.isUltimate() ? 1.12F : 1.0F;
        poseStack.scale(s, s, s);
    }
}
