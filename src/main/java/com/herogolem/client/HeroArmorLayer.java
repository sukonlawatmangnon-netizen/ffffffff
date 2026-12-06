package com.herogolem.client;

import com.herogolem.HeroGolemMod;
import com.herogolem.entity.HeroGolemEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * Draws plate armour over the golem body. Each equipped armour piece is rendered as a tinted plate
 * texture over the matching body parts (helmet -> head, chestplate -> torso + arms, leggings/boots -> legs).
 * The tint colour comes from the armour material (leather, iron, gold, diamond, netherite...).
 */
public class HeroArmorLayer extends RenderLayer<HeroGolemEntity, IronGolemModel<HeroGolemEntity>> {
    private static final ResourceLocation PLATES =
            new ResourceLocation(HeroGolemMod.MODID, "textures/entity/hero_golem_armor.png");
    private static final String[] PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};

    public HeroArmorLayer(RenderLayerParent<HeroGolemEntity, IronGolemModel<HeroGolemEntity>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, HeroGolemEntity hero,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (hero.isInvisible()) return;
        IronGolemModel<HeroGolemEntity> model = this.getParentModel();

        ItemStack head = hero.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack chest = hero.getItemBySlot(EquipmentSlot.CHEST);
        ItemStack legs = hero.getItemBySlot(EquipmentSlot.LEGS);
        ItemStack feet = hero.getItemBySlot(EquipmentSlot.FEET);
        ItemStack legPiece = !legs.isEmpty() ? legs : feet;

        renderGroup(model, pose, buffer, light, hero, head, "head");
        renderGroup(model, pose, buffer, light, hero, chest, "body", "right_arm", "left_arm");
        renderGroup(model, pose, buffer, light, hero, legPiece, "right_leg", "left_leg");
    }

    private void renderGroup(IronGolemModel<HeroGolemEntity> model, PoseStack pose, MultiBufferSource buffer,
                             int light, HeroGolemEntity hero, ItemStack stack, String... visible) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armor)) return;
        int rgb = tint(armor.getMaterial().getName());
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        ModelPart root = model.root();
        for (String p : PARTS) root.getChild(p).visible = false;
        for (String p : visible) root.getChild(p).visible = true;
        renderColoredCutoutModel(model, PLATES, pose, buffer, light, hero, r, g, b);
        for (String p : PARTS) root.getChild(p).visible = true;
    }

    private static int tint(String material) {
        // material names look like "leather", "chainmail", "iron", "gold", "diamond", "turtle", "netherite"
        String n = material.contains(":") ? material.substring(material.indexOf(':') + 1) : material;
        return switch (n) {
            case "leather" -> 0xA06540;
            case "chainmail" -> 0x9A9AA6;
            case "iron" -> 0xE6E6E6;
            case "gold" -> 0xFFD84A;
            case "diamond" -> 0x4AEDD9;
            case "turtle" -> 0x4FA64F;
            case "netherite" -> 0x5A4F66;
            default -> 0xC8C8C8;
        };
    }
}
