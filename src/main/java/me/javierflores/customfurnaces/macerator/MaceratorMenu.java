package me.javierflores.customfurnaces.macerator;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.ItemStack;

public final class MaceratorMenu extends FurnaceMenu {

    private final MaceratorBlockEntity macerator;

    public MaceratorMenu(int containerId, Inventory inventory, MaceratorBlockEntity macerator) {
        super(containerId, inventory, macerator, macerator.dataAccess());
        this.macerator = macerator;
    }

    @Override
    protected boolean canSmelt(ItemStack item) {
        return this.macerator.acceptsInput(item);
    }

    @Override
    protected boolean isFuel(ItemStack item) {
        return this.macerator.acceptsFuel(item);
    }
}
