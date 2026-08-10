package me.javierflores.customfurnaces.macerator;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import me.javierflores.customfurnaces.CustomFurnacesPlugin;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelRegistry;
import me.javierflores.customfurnaces.macerator.recipe.MaceratorRecipes;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Lightable;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class MaceratorManager implements Listener {

    private static final float DISPLAY_SCALE = 1.01F;

    private final CustomFurnacesPlugin plugin;
    private final MaceratorFuelRegistry fuels;
    private final MaceratorRecipes recipes;
    private final Map<BlockPosition, Machine> machines = new HashMap<>();

    public MaceratorManager(
        CustomFurnacesPlugin plugin,
        MaceratorFuelRegistry fuels,
        MaceratorRecipes recipes
    ) {
        this.plugin = plugin;
        this.fuels = fuels;
        this.recipes = recipes;
    }

    public void register() {
        MaceratorTickerBinder.verifyAccess();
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
            machine.display().remove();
            this.restoreVanillaTicker(machine.macerator());
        }
        this.machines.clear();
        this.plugin.getServer().removeRecipe(MaceratorKeys.CRAFTING_RECIPE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!(event.getBlockPlaced().getState(false) instanceof Furnace furnace)
            || !event.getItemInHand().getPersistentDataContainer().has(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE)) {
            return;
        }

        furnace.getPersistentDataContainer().set(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE, (byte) 1);
        furnace.update(false, false);
        this.installMacerator(event.getBlockPlaced());
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
            || event.getHand() != EquipmentSlot.HAND
            || event.getClickedBlock() == null) {
            return;
        }

        var position = BlockPosition.of(event.getClickedBlock());
        var machine = this.machines.get(position);
        if (machine == null
            && event.getClickedBlock().getState(false) instanceof Furnace furnace
            && furnace.getPersistentDataContainer().has(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE)) {
            this.installMacerator(event.getClickedBlock());
            machine = this.machines.get(position);
        }
        if (machine == null) {
            return;
        }

        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        ((CraftPlayer) event.getPlayer()).getHandle().openMenu(machine.macerator());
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
        this.machines.entrySet().removeIf(entry -> {
            var position = entry.getKey();
            if (position.worldId().equals(worldId) && position.x() >> 4 == chunkX && position.z() >> 4 == chunkZ) {
                entry.getValue().display().remove();
                return true;
            }
            return false;
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        var position = BlockPosition.of(event.getBlock());
        var machine = this.machines.get(position);
        if (machine == null) {
            return;
        }
        if (!event.isCancelled()) {
            this.removeMachine(position);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (var block : event.blockList()) {
            this.removeMachine(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (var block : event.blockList()) {
            this.removeMachine(block);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Furnace furnace)
            || !furnace.getPersistentDataContainer().has(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE)) {
            return;
        }

        this.removeMachine(BlockPosition.of(furnace.getBlock()));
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

    private Macerator installMacerator(Block block) {
        var level = ((CraftWorld) block.getWorld()).getHandle();
        var position = new BlockPos(block.getX(), block.getY(), block.getZ());
        var existing = level.getBlockEntity(position);
        if (!(existing instanceof FurnaceBlockEntity furnace)) {
            throw new IllegalStateException("Marked macerator does not contain a furnace block entity at " + block.getLocation());
        }

        var blockPosition = BlockPosition.of(block);
        var installed = this.machines.get(blockPosition);
        if (installed != null && installed.macerator().furnace() == furnace) {
            return installed.macerator();
        }

        var macerator = new Macerator(
            furnace,
            this.fuels,
            this.recipes,
            lit -> this.updateDisplay(blockPosition, lit)
        );
        MaceratorTickerBinder.bind(level, macerator);
        var display = this.spawnDisplay(block);
        this.machines.put(blockPosition, new Machine(macerator, display));
        return macerator;
    }

    private void removeMachine(Block block) {
        this.removeMachine(BlockPosition.of(block));
    }

    private void removeMachine(BlockPosition position) {
        var removed = this.machines.remove(position);
        if (removed != null) {
            removed.display().remove();
        }
    }

    private ItemDisplay spawnDisplay(Block block) {
        var blockData = block.getBlockData();
        var facing = ((Directional) blockData).getFacing();
        var angle = switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 270.0F;
            case SOUTH -> 0.0F;
            case WEST -> 90.0F;
            default -> throw new IllegalStateException("Unexpected furnace facing " + facing);
        };
        var location = block.getLocation().add(0.5D, 0.5D, 0.5D);
        return block.getWorld().spawn(location, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setItemStack(this.createMaceratorModel(((Lightable) blockData).isLit()));
            display.setShadowRadius(0.0F);
            display.setTransformation(new Transformation(
                new Vector3f(),
                new Quaternionf().rotationY((float) Math.toRadians(angle)),
                new Vector3f(DISPLAY_SCALE),
                new Quaternionf()
            ));
        });
    }

    private void updateDisplay(BlockPosition position, boolean lit) {
        var machine = this.machines.get(position);
        if (machine != null && machine.display().isValid()) {
            machine.display().setItemStack(this.createMaceratorModel(lit));
        }
    }

    private void restoreVanillaTicker(Macerator macerator) {
        var furnace = macerator.furnace();
        if (!(furnace.getLevel() instanceof ServerLevel level)
            || level.getBlockEntity(furnace.getBlockPos()) != furnace) {
            return;
        }

        MaceratorTickerBinder.restore(level, furnace);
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
        var item = this.createMaceratorModel(false);
        item.setData(
            DataComponentTypes.CUSTOM_NAME,
            Component.text("Macerator", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false)
        );
        item.editPersistentDataContainer(container ->
            container.set(MaceratorKeys.BLOCK_MARKER, PersistentDataType.BYTE, (byte) 1)
        );
        return item;
    }

    private ItemStack createMaceratorModel(boolean lit) {
        var item = ItemStack.of(Material.FURNACE);
        item.setData(
            DataComponentTypes.ITEM_MODEL,
            Key.key("custom_furnaces", lit ? "macerator_lit" : "macerator")
        );
        return item;
    }

    private record Machine(Macerator macerator, ItemDisplay display) {
    }

    private record BlockPosition(UUID worldId, int x, int y, int z) {

        private static BlockPosition of(Block block) {
            return new BlockPosition(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }
}
