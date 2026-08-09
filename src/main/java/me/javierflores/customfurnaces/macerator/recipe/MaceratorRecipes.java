package me.javierflores.customfurnaces.macerator.recipe;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.LinkedHashSet;
import java.util.Set;
import me.javierflores.customfurnaces.macerator.MaceratorKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.RecipeChoice;

public final class MaceratorRecipes {

    private final Set<ResourceKey<Recipe<?>>> registeredRecipes = new LinkedHashSet<>();

    public void registerDefaults() {
        var result = ItemStack.of(Material.GLOWSTONE_DUST);
        result.setData(
            DataComponentTypes.CUSTOM_NAME,
            Component.text("Gold Dust", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)
        );
        this.register(
            MaceratorKeys.RAW_GOLD_RECIPE,
            new MaceratorRecipe(
                RecipeChoice.itemType(ItemType.RAW_GOLD),
                MaceratorQuantity.ONE,
                result,
                new MaceratorQuantity(5, 4),
                "glowstone dust",
                200
            )
        );
    }

    public void register(NamespacedKey key, MaceratorRecipe recipe) {
        var recipeKey = CraftNamespacedKey.toResourceKey(Registries.RECIPE, key);
        var recipeManager = MinecraftServer.getServer().getRecipeManager();
        var cookingRecipe = MaceratorCookingRecipe.from(recipe);
        // TODO: needs to be revisited in 26.3, depends on Paper changes
        recipeManager.addRecipe(new RecipeHolder<>(recipeKey, cookingRecipe));
        this.registeredRecipes.add(recipeKey);
    }

    public void close() {
        var recipeManager = MinecraftServer.getServer().getRecipeManager();
        // TODO: needs to be revisited in 26.3, depends on Paper changes
        for (var key : this.registeredRecipes) {
            recipeManager.removeRecipe(key);
        }
        this.registeredRecipes.clear();
    }
}
