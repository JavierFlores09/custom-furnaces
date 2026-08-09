package me.javierflores.customfurnaces.macerator;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import me.javierflores.customfurnaces.CustomFurnacesPlugin;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelRegistry;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

public final class MaceratorManager implements Listener {

    private final CustomFurnacesPlugin plugin;
    private final MaceratorFuelRegistry fuels;
    private final Map<BlockPosition, MaceratorBlockEntity> machines = new HashMap<>();

    public MaceratorManager(CustomFurnacesPlugin plugin, MaceratorFuelRegistry fuels) {
        this.plugin = plugin;
        this.fuels = fuels;
    }

    public void register() {
        this.plugin.getServer().getPluginManager().registerEvents(this, this.plugin);
        this.registerCraftingRecipe();

        for (var world : this.plugin.getServer().getWorlds()) {
            for (var chunk : world.getLoadedChunks()) {
                this.registerChunk(chunk);
            }
        }
    }

    public void close() {
        for (var machine : this.machines.values()) {
            this.restoreVanillaFurnace(machine);
        }
        this.machines.clear();
        this.plugin.getServer().removeRecipe(MaceratorKeys.CRAFTING_RECIPE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!(event.getBlockPlaced().getState(false) instanceof Furnace furnace)
            || !event.getItemInHand().getPersistentDataContainer().has(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE)) {
            return;
        }

        furnace.getPersistentDataContainer().set(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE, (byte) 1);
        furnace.update(false, false);
        this.installMacerator(event.getBlockPlaced());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        this.registerChunk(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        var worldId = event.getWorld().getUID();
        var chunkX = event.getChunk().getX();
        var chunkZ = event.getChunk().getZ();
        this.machines.keySet().removeIf(position ->
            position.worldId().equals(worldId) && position.x() >> 4 == chunkX && position.z() >> 4 == chunkZ
        );
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Furnace furnace)
            || !furnace.getPersistentDataContainer().has(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE)) {
            return;
        }

        this.machines.remove(BlockPosition.of(furnace.getBlock()));
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() == Material.FURNACE) {
                drop.setItemStack(this.createMaceratorItem());
                break;
            }
        }
    }

    private void registerChunk(Chunk chunk) {
        for (var state : chunk.getTileEntities(block -> block.getType() == Material.FURNACE, false)) {
            if (state instanceof Furnace furnace
                && furnace.getPersistentDataContainer().has(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE)) {
                this.installMacerator(furnace.getBlock());
            }
        }
    }

    private MaceratorBlockEntity installMacerator(Block block) {
        var level = ((CraftWorld) block.getWorld()).getHandle();
        var position = new BlockPos(block.getX(), block.getY(), block.getZ());
        var existing = level.getBlockEntity(position);
        if (existing instanceof MaceratorBlockEntity macerator) {
            this.machines.put(BlockPosition.of(block), macerator);
            return macerator;
        }
        if (!(existing instanceof FurnaceBlockEntity)) {
            throw new IllegalStateException("Marked macerator does not contain a furnace block entity at " + block.getLocation());
        }

        var replacement = new MaceratorBlockEntity(position, existing.getBlockState(), this.fuels);
        this.copyBlockEntity(existing, replacement);
        this.machines.put(BlockPosition.of(block), replacement);
        return replacement;
    }

    private void restoreVanillaFurnace(MaceratorBlockEntity macerator) {
        if (!(macerator.getLevel() instanceof ServerLevel)) {
            return;
        }

        var replacement = new FurnaceBlockEntity(macerator.getBlockPos(), macerator.getBlockState());
        this.copyBlockEntity(macerator, replacement);
    }

    private void copyBlockEntity(
        BlockEntity source,
        BlockEntity destination
    ) {
        var level = (ServerLevel) source.getLevel();
        var data = source.saveWithoutMetadata(level.registryAccess());
        destination.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        level.setBlockEntity(destination);
        destination.setChanged();
    }

    private void registerCraftingRecipe() {
        this.plugin.getServer().removeRecipe(MaceratorKeys.CRAFTING_RECIPE);

        var recipe = new ShapedRecipe(MaceratorKeys.CRAFTING_RECIPE, this.createMaceratorItem());
        recipe.shape("III", "IFI", "III");
        recipe.setIngredient('I', Material.IRON_BLOCK);
        recipe.setIngredient('F', new RecipeChoice.ExactChoice(ItemStack.of(Material.FURNACE)));
        this.plugin.getServer().addRecipe(recipe);
    }

    private ItemStack createMaceratorItem() {
        var item = ItemStack.of(Material.FURNACE);
        item.setData(DataComponentTypes.ITEM_MODEL, Key.key("custom_furnaces", "macerator"));
        item.setData(
            DataComponentTypes.CUSTOM_NAME,
            Component.text("Macerator", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)
        );
        item.editPersistentDataContainer(container ->
            container.set(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE, (byte) 1)
        );
        return item;
    }

    private record BlockPosition(UUID worldId, int x, int y, int z) {

        private static BlockPosition of(Block block) {
            return new BlockPosition(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }
}
