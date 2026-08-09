package me.javierflores.customfurnaces.macerator.recipe;

import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;

public record MaceratorRecipe(
    RecipeChoice input,
    MaceratorQuantity inputQuantity,
    ItemStack result,
    MaceratorQuantity outputQuantity,
    String outputUnit,
    int cookingTime
) {

    public MaceratorRecipe {
        input = Objects.requireNonNull(input, "input").clone();
        inputQuantity = Objects.requireNonNull(inputQuantity, "inputQuantity");
        result = Objects.requireNonNull(result, "result").clone();
        outputQuantity = Objects.requireNonNull(outputQuantity, "outputQuantity");
        outputUnit = Objects.requireNonNull(outputUnit, "outputUnit");
        if (input == RecipeChoice.empty()) {
            throw new IllegalArgumentException("input must not be empty");
        }
        if (result.getType() == Material.AIR) {
            throw new IllegalArgumentException("result must not be air");
        }
        if (outputUnit.isBlank()) {
            throw new IllegalArgumentException("outputUnit must not be blank");
        }
        if (cookingTime <= 0) {
            throw new IllegalArgumentException("cookingTime must be positive");
        }
        result.setAmount(1);
    }

    @Override
    public RecipeChoice input() {
        return this.input.clone();
    }

    @Override
    public ItemStack result() {
        return this.result.clone();
    }
}
