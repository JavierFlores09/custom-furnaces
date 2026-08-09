package me.javierflores.customfurnaces.macerator;

import java.util.Optional;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelProperties;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelRegistry;
import me.javierflores.customfurnaces.macerator.recipe.MaceratorCookingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;

public final class MaceratorBlockEntity extends AbstractFurnaceBlockEntity {

    private static final Component NAME = Component.literal("Macerator");
    private final MaceratorFuelRegistry fuels;

    public MaceratorBlockEntity(BlockPos position, BlockState state, MaceratorFuelRegistry fuels) {
        super(BlockEntityTypes.FURNACE, position, state, MaceratorCookingRecipe.TYPE);
        this.fuels = fuels;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack item) {
        return switch (slot) {
            case SLOT_INPUT -> this.acceptsInput(item);
            case SLOT_FUEL -> this.acceptsFuel(item);
            default -> false;
        };
    }

    boolean acceptsFuel(ItemStack item) {
        return this.resolveFuel(item).isPresent() || super.canPlaceItem(SLOT_FUEL, item);
    }

    // TODO: needs to be revisited in 26.3, depends on Paper changes
    @Override
    protected int getBurnDuration(FuelValues fuels, ItemStack fuel) {
        var properties = this.resolveFuel(fuel);
        if (properties.isPresent()) {
            this.applySpeedMultiplier(properties.get().speedMultiplier());
            return properties.get().burnTime();
        }

        this.applySpeedMultiplier(1.0F);
        return super.getBurnDuration(fuels, fuel);
    }

    private Optional<MaceratorFuelProperties> resolveFuel(ItemStack fuel) {
        if (!(this.level instanceof ServerLevel level)) {
            return Optional.empty();
        }
        return this.fuels.resolve(fuel, level, this.worldPosition);
    }

    private void applySpeedMultiplier(float speedMultiplier) {
        // TODO: needs to be revisited in 26.3, depends on Paper changes
        var previousMultiplier = this.cookSpeedMultiplier;
        if (Double.compare(previousMultiplier, speedMultiplier) == 0) {
            return;
        }

        if (previousMultiplier > 0.0D && this.cookingTotalTime > 0 && this.cookingTimer < this.cookingTotalTime) {
            var completion = (double) this.cookingTimer / this.cookingTotalTime;
            var unscaledCookingTime = this.cookingTotalTime * previousMultiplier;
            this.cookingTotalTime = (int) Math.ceil(unscaledCookingTime / speedMultiplier);
            this.cookingTimer = (int) Math.ceil(completion * this.cookingTotalTime);
        }
        this.cookSpeedMultiplier = speedMultiplier;
    }

    boolean acceptsInput(ItemStack item) {
        if (!(this.level instanceof ServerLevel level) || item.isEmpty()) {
            return false;
        }
        return level.recipeAccess()
            .getRecipeFor(MaceratorCookingRecipe.TYPE, new SingleRecipeInput(item), level)
            .isPresent();
    }

    ContainerData dataAccess() {
        return this.dataAccess;
    }

    @Override
    protected Component getDefaultName() {
        return NAME;
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new MaceratorMenu(containerId, inventory, this);
    }
}
