package com.herogolem.client;

import com.herogolem.entity.HeroGolemEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Renders the Hero Sword in the golem's right hand - or the poppy he holds out in his final moments.
 * The offsets may need a little fine-tuning once you see it in game.
 */
public class HeroHandItemLayer extends RenderLayer<HeroGolemEntity, IronGolemModel<HeroGolemEntity>> {
    private final ItemRenderer itemRenderer;

    public HeroHandItemLayer(RenderLayerParent<HeroGolemEntity, IronGolemModel<HeroGolemEntity>> parent, ItemRenderer itemRenderer) {
        super(parent);
        this.itemRenderer = itemRenderer;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, HeroGolemEntity hero,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        boolean flower = hero.getOfferFlowerTick() > 0;
        ItemStack stack = flower ? new ItemStack(Items.POPPY) : hero.getMainHandItem();
        if (stack.isEmpty()) return;

        pose.pushPose();
        this.getParentModel().getFlowerHoldingArm().translateAndRotate(pose);
        pose.translate(-0.6875D, 1.45D, 0.0D);           // down the right arm, to the fist
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.translate(0.0625D, 0.125D, -0.625D);
        float s = flower ? 1.2F : 2.2F;
        pose.scale(s, s, s);
        this.itemRenderer.renderStatic(hero, stack,
                flower ? ItemDisplayContext.GROUND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                false, pose, buffer, hero.level(), light, OverlayTexture.NO_OVERLAY, hero.getId());
        pose.popPose();
    }
}
