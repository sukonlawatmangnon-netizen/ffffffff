package com.herogolem.registry;

import com.herogolem.HeroGolemMod;
import com.herogolem.item.HeroSwordItem;
import com.herogolem.item.SoulOrbItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, HeroGolemMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, HeroGolemMod.MODID);

    public static final RegistryObject<Item> HERO_SWORD = ITEMS.register("hero_sword",
            () -> new HeroSwordItem(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    public static final RegistryObject<Item> SOUL_ORB = ITEMS.register("soul_orb",
            () -> new SoulOrbItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> HERO_GOLEM_SPAWN_EGG = ITEMS.register("hero_golem_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.HERO_GOLEM, 0x5B4A72, 0x7BC21F, new Item.Properties()));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("hero_golem_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.hero_golem"))
                    .icon(() -> new ItemStack(HERO_SWORD.get()))
                    .displayItems((params, out) -> {
                        out.accept(HERO_SWORD.get());
                        out.accept(SOUL_ORB.get());
                        out.accept(HERO_GOLEM_SPAWN_EGG.get());
                    })
                    .build());

    private ModItems() {}
}
