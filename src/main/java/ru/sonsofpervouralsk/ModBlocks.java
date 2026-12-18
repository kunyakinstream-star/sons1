package ru.sonsofpervouralsk;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import ru.sonsofpervouralsk.block.CoalPileBlock;

public final class ModBlocks {
    private ModBlocks() {}

    public static final Block COAL_PILE;
    public static final Item COAL_PILE_ITEM;

    static {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, Net.id("coal_pile"));
        COAL_PILE = Registry.register(BuiltInRegistries.BLOCK, blockKey,
                new CoalPileBlock(BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .strength(0.4f)
                        .sound(SoundType.GRAVEL)
                        .noCollision()
                        .noOcclusion()
                        .lightLevel(state -> 8)));

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Net.id("coal_pile"));
        COAL_PILE_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey,
                new BlockItem(COAL_PILE, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
    }

    public static void init() {
        // статическая инициализация класса регистрирует блок
    }
}
