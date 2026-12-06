package com.herogolem.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** ดาบนักรบของวีรบุรุษ - the sword the Hero throws to you with his last breath. */
public class HeroSwordItem extends SwordItem {

    public HeroSwordItem(Item.Properties props) {
        super(HeroTier.INSTANCE, 3, -2.2F, props);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    public enum HeroTier implements Tier {
        INSTANCE;

        @Override public int getUses() { return 3000; }
        @Override public float getSpeed() { return 8.0F; }
        @Override public float getAttackDamageBonus() { return 6.0F; } // 3 + 6 = 9 (+1 hand) = 10 damage
        @Override public int getLevel() { return 4; }
        @Override public int getEnchantmentValue() { return 22; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(Items.NETHERITE_INGOT); }
    }
}
