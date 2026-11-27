package com.gunmod;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.function.Function;

public class ModItems {
    // Патрон (крафт: медный слиток + порох = 8 штук)
    public static final Item BULLET = register("bullet", Item::new, new Item.Settings());

    // Пистолет: урон 6, перезарядка 8 тиков, дальность 64
    public static final Item PISTOL = register("pistol",
            s -> new GunItem(s, 6.0f, 8, 1, 0.01, 64.0, 1,
                    SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.7f),
            new Item.Settings().maxCount(1));

    // Автомат: урон 5, 4 тика (зажми ПКМ — стреляет очередью), дальность 96
    public static final Item RIFLE = register("rifle",
            s -> new GunItem(s, 5.0f, 4, 1, 0.015, 96.0, 1,
                    SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.4f),
            new Item.Settings().maxCount(1));

    // Дробовик: 8 дробинок по 3 урона, 30 тиков, тратит 2 патрона, дальность 24
    public static final Item SHOTGUN = register("shotgun",
            s -> new GunItem(s, 3.0f, 30, 8, 0.08, 24.0, 2,
                    SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.8f),
            new Item.Settings().maxCount(1));

    private static Item register(String name, Function<Item.Settings, Item> factory, Item.Settings settings) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(GunMod.MOD_ID, name));
        Item item = factory.apply(settings.registryKey(key));
        return Registry.register(Registries.ITEM, key, item);
    }

    public static void register() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(PISTOL);
            entries.add(RIFLE);
            entries.add(SHOTGUN);
            entries.add(BULLET);
        });
    }
}
