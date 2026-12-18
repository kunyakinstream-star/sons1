package ru.sonsofpervouralsk;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.world.item.CreativeModeTabs;

/**
 * Добавляет предметы мода во вкладку "Еда и напитки".
 * Если Fabric API переименует пакет/класс события - правится только этот файл.
 */
public final class ModCreativeTab {
    private ModCreativeTab() {}

    public static void init() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS)
                .register(output -> {
                    output.accept(ModItems.BEREZKA);
                    output.accept(ModItems.MUSKAT);
                    output.accept(ModItems.NASHE_PIVO);
                    output.accept(ModItems.CIGARETTES);
                    output.accept(ModItems.CHIPS);
                    output.accept(ModItems.CRANCH_DRINK);
                });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(output -> {
                    output.accept(ModItems.LENIN_BUST);
                    output.accept(ModItems.SHAKER);
                    output.accept(ModItems.POEM_BOOK);
                    output.accept(ModItems.EMBER);
                    output.accept(ModBlocks.COAL_PILE_ITEM);
                });
    }
}
