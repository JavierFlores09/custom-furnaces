package me.javierflores.customfurnaces.macerator.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import java.util.ArrayList;
import java.util.List;
import me.javierflores.customfurnaces.macerator.MaceratorKeys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftFurnaceRecipe;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.inventory.CraftRecipe;
import org.bukkit.persistence.PersistentDataType;

public final class MaceratorCookingRecipe extends AbstractCookingRecipe {

    // TODO: needs to be revisited in 26.3, depends on Paper changes
    public static final RecipeType<MaceratorCookingRecipe> TYPE = new RecipeType<>() {
        @Override
        public String toString() {
            return "testplugin:macerating";
        }
    };
    private static final MapCodec<MaceratorCookingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
        AbstractCookingRecipe.CookingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
        Ingredient.CODEC.fieldOf("ingredient").forGetter(MaceratorCookingRecipe::input),
        MaceratorQuantity.CODEC.fieldOf("input_quantity").forGetter(MaceratorCookingRecipe::inputQuantity),
        ItemStackTemplate.CODEC.fieldOf("result").forGetter(MaceratorCookingRecipe::resultPrototype),
        MaceratorQuantity.CODEC.fieldOf("output_quantity").forGetter(MaceratorCookingRecipe::outputQuantity),
        Codec.STRING.fieldOf("output_unit").forGetter(MaceratorCookingRecipe::outputUnit),
        Codec.INT.fieldOf("cookingtime").forGetter(MaceratorCookingRecipe::cookingTime)
    ).apply(instance, MaceratorCookingRecipe::new));
    private static final StreamCodec<RegistryFriendlyByteBuf, MaceratorCookingRecipe> STREAM_CODEC =
        ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
    private static final RecipeSerializer<MaceratorCookingRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    private final MaceratorQuantity inputQuantity;
    private final ItemStackTemplate resultPrototype;
    private final MaceratorQuantity outputQuantity;
    private final String outputUnit;

    private MaceratorCookingRecipe(
        Recipe.CommonInfo commonInfo,
        AbstractCookingRecipe.CookingBookInfo bookInfo,
        Ingredient input,
        MaceratorQuantity inputQuantity,
        ItemStackTemplate result,
        MaceratorQuantity outputQuantity,
        String outputUnit,
        int cookingTime
    ) {
        super(commonInfo, bookInfo, input, withQuantity(result, outputQuantity, outputUnit), 0.0F, cookingTime);
        this.inputQuantity = inputQuantity;
        this.resultPrototype = result;
        this.outputQuantity = outputQuantity;
        this.outputUnit = outputUnit;
    }

    static MaceratorCookingRecipe from(MaceratorRecipe recipe) {
        return new MaceratorCookingRecipe(
            new Recipe.CommonInfo(false),
            new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, ""),
            CraftRecipe.toIngredient(recipe.input(), true),
            recipe.inputQuantity(),
            ItemStackTemplate.fromNonEmptyStack(CraftItemStack.asNMSCopy(recipe.result())),
            recipe.outputQuantity(),
            recipe.outputUnit(),
            recipe.cookingTime()
        );
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        var quantity = readQuantity(input.item());
        return quantity != null && super.matches(input, level) && quantity.equals(this.inputQuantity);
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    /* TODO: figure out if displaying recipes in book is worth it
    it is doable right now but I am not sure whether we actually want
    */
    @Override
    public List<RecipeDisplay> display() {
        return List.of();
    }

    @Override
    protected Item furnaceIcon() {
        return Items.FURNACE;
    }

    @Override
    public RecipeSerializer<MaceratorCookingRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public RecipeType<MaceratorCookingRecipe> getType() {
        return TYPE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.FURNACE_MISC;
    }

    @Override
    public org.bukkit.inventory.Recipe toBukkitRecipe(NamespacedKey key) {
        var recipe = new CraftFurnaceRecipe(
            key,
            CraftItemStack.asCraftMirror(this.result().create()),
            CraftRecipe.toChoice(this.input()),
            this.experience(),
            this.cookingTime()
        );
        recipe.setGroup(this.group());
        return recipe;
    }

    MaceratorQuantity inputQuantity() {
        return this.inputQuantity;
    }

    public MaceratorQuantity outputQuantity() {
        return this.outputQuantity;
    }

    private ItemStackTemplate resultPrototype() {
        return this.resultPrototype;
    }

    public String outputUnit() {
        return this.outputUnit;
    }

    public ItemStack withQuantity(MaceratorQuantity quantity) {
        return withQuantity(
            this.resultPrototype,
            quantity,
            this.outputUnit
        ).create();
    }

    public int resultMaxStackSize() {
        return this.resultPrototype.create().getMaxStackSize();
    }

    private static ItemStackTemplate withQuantity(
        ItemStackTemplate result,
        MaceratorQuantity quantity,
        String outputUnit
    ) {
        var item = CraftItemStack.asCraftMirror(result.create());
        item.editPersistentDataContainer(container -> {
            container.set(MaceratorKeys.QUANTITY_NUMERATOR, PersistentDataType.INTEGER, quantity.numerator());
            container.set(MaceratorKeys.QUANTITY_DENOMINATOR, PersistentDataType.INTEGER, quantity.denominator());
        });
        var lines = new ArrayList<Component>();
        var existingLore = item.getData(DataComponentTypes.LORE);
        if (existingLore != null) {
            lines.addAll(existingLore.lines());
        }
        lines.add(Component.text(
            "Value: " + quantity.display() + " " + outputUnit,
            NamedTextColor.GRAY
        ).decoration(TextDecoration.ITALIC, false));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        return ItemStackTemplate.fromNonEmptyStack(CraftItemStack.asNMSCopy(item));
    }

    public static MaceratorQuantity readQuantity(ItemStack item) {
        var bukkitItem = CraftItemStack.asCraftMirror(item);
        var container = bukkitItem.getPersistentDataContainer();
        var numerator = container.get(MaceratorKeys.QUANTITY_NUMERATOR, PersistentDataType.INTEGER);
        var denominator = container.get(MaceratorKeys.QUANTITY_DENOMINATOR, PersistentDataType.INTEGER);
        if (numerator == null && denominator == null) {
            return MaceratorQuantity.ONE;
        }
        if (numerator == null || denominator == null) {
            return null;
        }
        try {
            return new MaceratorQuantity(numerator, denominator);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
