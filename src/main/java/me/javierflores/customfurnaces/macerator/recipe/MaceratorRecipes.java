package me.javierflores.customfurnaces.macerator.recipe;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import me.javierflores.customfurnaces.macerator.MaceratorKeys;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuel;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.RecipeChoice;

public final class MaceratorRecipes {

    private final Map<ResourceKey<Recipe<?>>, RecipeHolder<MaceratorCookingRecipe>> recipes = new LinkedHashMap<>();

    public void registerDefaults() {
        var goldDust = ItemStack.of(Material.GLOWSTONE_DUST);
        goldDust.setData(
            DataComponentTypes.CUSTOM_NAME,
            Component.text("Gold Dust", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)
        );
        this.register(
            MaceratorKeys.RAW_GOLD_RECIPE,
            new MaceratorRecipe(
                RecipeChoice.itemType(ItemType.RAW_GOLD),
                MaceratorQuantity.ONE,
                goldDust,
                new MaceratorQuantity(5, 4),
                "glowstone dust",
                200
            )
        );

        var coalDust = ItemStack.of(Material.GUNPOWDER);
        coalDust.setData(
            DataComponentTypes.CUSTOM_NAME,
            Component.text("Coal Dust", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false)
        );
        MaceratorFuel.setConstant(coalDust, 3200, 2.0F);
        this.register(
            MaceratorKeys.COAL_DUST_RECIPE,
            new MaceratorRecipe(
                RecipeChoice.itemType(ItemType.COAL),
                MaceratorQuantity.ONE,
                coalDust,
                MaceratorQuantity.ONE,
                "coal dust",
                200
            )
        );
    }

    public void register(NamespacedKey key, MaceratorRecipe recipe) {
        var recipeKey = CraftNamespacedKey.toResourceKey(Registries.RECIPE, key);
        var cookingRecipe = MaceratorCookingRecipe.from(recipe);
        this.recipes.put(recipeKey, new RecipeHolder<>(recipeKey, cookingRecipe));
    }

    public Optional<RecipeHolder<MaceratorCookingRecipe>> find(SingleRecipeInput input, Level level) {
        return this.recipes.values().stream()
            .filter(recipe -> recipe.value().matches(input, level))
            .findFirst();
    }

    public void close() {
        this.recipes.clear();
    }
}
