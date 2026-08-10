package me.javierflores.customfurnaces.macerator;

import java.util.Optional;
import java.util.function.Consumer;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelProperties;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelRegistry;
import me.javierflores.customfurnaces.macerator.recipe.MaceratorCookingRecipe;
import me.javierflores.customfurnaces.macerator.recipe.MaceratorRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;

final class Macerator implements MenuProvider {

    private static final int SLOT_INPUT = 0;
    private static final int SLOT_FUEL = 1;
    private static final int SLOT_RESULT = 2;
    private static final Component NAME = Component.literal("Macerator");

    private final FurnaceBlockEntity furnace;
    private final MaceratorFuelRegistry fuels;
    private final MaceratorRecipes recipes;
    private final Consumer<Boolean> litStateListener;
    private final ContainerData dataAccess;

    Macerator(
        FurnaceBlockEntity furnace,
        MaceratorFuelRegistry fuels,
        MaceratorRecipes recipes,
        Consumer<Boolean> litStateListener
    ) {
        this.furnace = furnace;
        this.fuels = fuels;
        this.recipes = recipes;
        this.litStateListener = litStateListener;
        this.dataAccess = MaceratorTickerBinder.dataAccess(furnace);
    }

    FurnaceBlockEntity furnace() {
        return this.furnace;
    }

    ContainerData dataAccess() {
        return this.dataAccess;
    }

    boolean acceptsFuel(ItemStack item) {
        return this.resolveFuel(item).isPresent() || this.furnace.canPlaceItem(SLOT_FUEL, item);
    }

    boolean acceptsInput(ItemStack item) {
        if (!(this.furnace.getLevel() instanceof ServerLevel level) || item.isEmpty()) {
            return false;
        }
        return this.recipes.find(new SingleRecipeInput(item), level).isPresent();
    }

    void tick(ServerLevel level, BlockPos position, BlockState state, FurnaceBlockEntity tickingFurnace) {
        if (tickingFurnace != this.furnace) {
            throw new IllegalStateException("Macerator ticker received a different furnace block entity");
        }

        var changed = false;
        var wasLit = this.furnace.litTimeRemaining > 0;
        if (wasLit) {
            this.furnace.litTimeRemaining--;
        }
        var isLit = this.furnace.litTimeRemaining > 0;

        var fuel = this.furnace.getItem(SLOT_FUEL);
        var input = this.furnace.getItem(SLOT_INPUT);
        var hasInput = !input.isEmpty();
        var hasFuel = !fuel.isEmpty();
        if (isLit || hasFuel && hasInput) {
            if (hasInput) {
                var recipe = this.recipes.find(new SingleRecipeInput(input), level).orElse(null);
                if (recipe != null && this.canCook(recipe)) {
                    if (!isLit) {
                        var burnTime = this.burnDuration(level, fuel);
                        var burnEvent = new FurnaceBurnEvent(
                            CraftBlock.at(level, position),
                            CraftItemStack.asCraftMirror(fuel),
                            burnTime
                        );
                        if (!burnEvent.callEvent()) {
                            return;
                        }

                        burnTime = burnEvent.getBurnTime();
                        this.furnace.litTimeRemaining = burnTime;
                        this.dataAccess.set(1, burnTime);
                        if (burnTime > 0 && burnEvent.isBurning()) {
                            if (burnEvent.willConsumeFuel()) {
                                this.consumeFuel(fuel);
                            }
                            isLit = true;
                            changed = true;
                        }
                    }

                    if (isLit) {
                        if (this.furnace.cookingTimer == 0) {
                            var startEvent = new FurnaceStartSmeltEvent(
                                CraftBlock.at(level, position),
                                CraftItemStack.asCraftMirror(input),
                                (org.bukkit.inventory.CookingRecipe<?>) recipe.toBukkitRecipe(),
                                this.totalCookTime(recipe)
                            );
                            startEvent.callEvent();
                            this.furnace.cookingTotalTime = startEvent.getTotalCookTime();
                        }

                        this.furnace.cookingTimer++;
                        if (this.furnace.cookingTimer >= this.furnace.cookingTotalTime) {
                            this.furnace.cookingTimer = 0;
                            this.furnace.cookingTotalTime = this.totalCookTime(recipe);
                            this.cook(recipe);
                            changed = true;
                        }
                    } else {
                        this.furnace.cookingTimer = 0;
                    }
                } else {
                    this.furnace.cookingTimer = 0;
                }
            } else {
                this.furnace.cookingTimer = 0;
            }
        } else if (this.furnace.cookingTimer > 0) {
            this.furnace.cookingTimer = Mth.clamp(
                this.furnace.cookingTimer - 2,
                0,
                this.furnace.cookingTotalTime
            );
        }

        if (wasLit != isLit) {
            changed = true;
            state = state.setValue(AbstractFurnaceBlock.LIT, isLit);
            level.setBlock(position, state, Block.UPDATE_ALL);
            MaceratorTickerBinder.bind(level, this);
            this.litStateListener.accept(isLit);
        }
        if (changed) {
            this.furnace.setChanged();
        }
    }

    private int burnDuration(ServerLevel level, ItemStack fuel) {
        var properties = this.resolveFuel(fuel);
        if (properties.isPresent()) {
            this.applySpeedMultiplier(properties.get().speedMultiplier());
            return properties.get().burnTime();
        }

        this.applySpeedMultiplier(1.0F);
        return level.fuelValues().burnDuration(fuel);
    }

    private Optional<MaceratorFuelProperties> resolveFuel(ItemStack fuel) {
        if (!(this.furnace.getLevel() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        return this.fuels.resolve(fuel, level, this.furnace.getBlockPos());
    }

    private void applySpeedMultiplier(float speedMultiplier) {
        var previousMultiplier = this.furnace.cookSpeedMultiplier;
        if (Double.compare(previousMultiplier, speedMultiplier) == 0) {
            return;
        }

        if (previousMultiplier > 0.0D
            && this.furnace.cookingTotalTime > 0
            && this.furnace.cookingTimer < this.furnace.cookingTotalTime) {
            var completion = (double) this.furnace.cookingTimer / this.furnace.cookingTotalTime;
            var unscaledCookingTime = this.furnace.cookingTotalTime * previousMultiplier;
            this.furnace.cookingTotalTime = (int) Math.ceil(unscaledCookingTime / speedMultiplier);
            this.furnace.cookingTimer = (int) Math.ceil(completion * this.furnace.cookingTotalTime);
        }
        this.furnace.cookSpeedMultiplier = speedMultiplier;
    }

    private boolean canCook(RecipeHolder<MaceratorCookingRecipe> recipe) {
        var output = this.furnace.getItem(SLOT_RESULT);
        var previousQuantity = output.isEmpty()
            ? null
            : MaceratorCookingRecipe.readQuantity(output);
        if (!output.isEmpty() && previousQuantity == null) {
            return false;
        }
        if (previousQuantity != null
            && !ItemStack.isSameItemSameComponents(output, recipe.value().withQuantity(previousQuantity))) {
            return false;
        }

        var quantity = previousQuantity == null
            ? recipe.value().outputQuantity()
            : previousQuantity.add(recipe.value().outputQuantity());
        var maxStackSize = Math.min(this.furnace.getMaxStackSize(), recipe.value().resultMaxStackSize());
        return quantity.itemCount() <= maxStackSize;
    }

    private boolean cook(RecipeHolder<MaceratorCookingRecipe> recipe) {
        if (!this.canCook(recipe)) {
            return false;
        }

        var input = this.furnace.getItem(SLOT_INPUT);
        var output = this.furnace.getItem(SLOT_RESULT);
        var previousQuantity = output.isEmpty()
            ? null
            : MaceratorCookingRecipe.readQuantity(output);
        var quantity = previousQuantity == null
            ? recipe.value().outputQuantity()
            : previousQuantity.add(recipe.value().outputQuantity());
        var aggregate = recipe.value().withQuantity(quantity);
        aggregate.setCount(quantity.itemCount());
        this.furnace.setItem(SLOT_RESULT, aggregate);

        var fuel = this.furnace.getItem(SLOT_FUEL);
        if (input.is(Items.WET_SPONGE) && fuel.is(Items.BUCKET)) {
            this.furnace.setItem(SLOT_FUEL, new ItemStack(Items.WATER_BUCKET));
        }
        input.shrink(1);
        return true;
    }

    private void consumeFuel(ItemStack fuel) {
        var fuelItem = fuel.getItem();
        fuel.shrink(1);
        if (fuel.isEmpty()) {
            var remainder = fuelItem.getCraftingRemainder();
            this.furnace.setItem(SLOT_FUEL, remainder != null ? remainder.create() : ItemStack.EMPTY);
        }
    }

    private int totalCookTime(RecipeHolder<MaceratorCookingRecipe> recipe) {
        return (int) Math.ceil(recipe.value().cookingTime() / this.furnace.cookSpeedMultiplier);
    }

    @Override
    public Component getDisplayName() {
        return NAME;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MaceratorMenu(containerId, inventory, this);
    }
}
