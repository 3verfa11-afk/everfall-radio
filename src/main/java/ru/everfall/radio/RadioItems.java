package ru.everfall.radio;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/**
 * The radio is a vanilla jukebox item marked with custom data, so vanilla clients need nothing.
 * The same marker is used by data/everfallradio/recipe/radio.json.
 */
public final class RadioItems {
    public static final String MARKER = "everfall_radio";

    private RadioItems() {}

    public static ItemStack radio() {
        ItemStack stack = new ItemStack(Items.JUKEBOX);
        NbtCompound tag = new NbtCompound();
        tag.putBoolean(MARKER, true);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(tag));
        stack.set(DataComponentTypes.ITEM_NAME, Text.literal("Радио"));
        return stack;
    }

    public static boolean isRadio(ItemStack stack) {
        if (!stack.isOf(Items.JUKEBOX)) return false;
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        return data != null && data.contains(MARKER);
    }

    /**
     * A burnt radio. Must be an item players cannot normally obtain, because the furnace recipe
     * (burnt radio -> netherite ingot) is matched by item type only in 1.21.1.
     */
    public static ItemStack burnt() {
        ItemStack stack = new ItemStack(Items.STRUCTURE_VOID);
        stack.set(DataComponentTypes.ITEM_NAME, Text.literal("Сгоревшее радио"));
        return stack;
    }
}
