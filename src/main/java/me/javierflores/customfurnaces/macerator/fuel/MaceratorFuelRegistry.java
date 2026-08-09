package me.javierflores.customfurnaces.macerator.fuel;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import me.javierflores.customfurnaces.macerator.MaceratorKeys;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class MaceratorFuelRegistry {

    private final Map<NamespacedKey, MaceratorFuelProvider> providers = new HashMap<>();

    public MaceratorFuelRegistry() {
        this.register(MaceratorKeys.CONSTANT_FUEL_PROVIDER, context -> {
            var data = context.providerData();
            var burnTime = data.get(MaceratorKeys.FUEL_BURN_TIME, PersistentDataType.INTEGER);
            var speedMultiplier = data.get(MaceratorKeys.FUEL_SPEED_MULTIPLIER, PersistentDataType.FLOAT);
            if (burnTime == null || speedMultiplier == null) {
                return Optional.empty();
            }
            try {
                return Optional.of(new MaceratorFuelProperties(burnTime, speedMultiplier));
            } catch (IllegalArgumentException ignored) {
                return Optional.empty();
            }
        });
    }

    public void register(NamespacedKey key, MaceratorFuelProvider provider) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(provider, "provider");
        if (this.providers.putIfAbsent(key, provider) != null) {
            throw new IllegalArgumentException("Duplicate macerator fuel provider " + key);
        }
    }

    public void unregister(NamespacedKey key) {
        if (key.equals(MaceratorKeys.CONSTANT_FUEL_PROVIDER)) {
            throw new IllegalArgumentException("The constant macerator fuel provider cannot be removed");
        }
        this.providers.remove(key);
    }

    public Optional<MaceratorFuelProperties> resolve(ItemStack fuel, ServerLevel level, BlockPos position) {
        var container = CraftItemStack.asCraftMirror(fuel).getPersistentDataContainer();
        var root = container.get(MaceratorKeys.FUEL_ROOT, PersistentDataType.TAG_CONTAINER);
        if (root == null) {
            return this.resolveLegacy(container);
        }

        var version = root.get(MaceratorKeys.FUEL_SCHEMA_VERSION, PersistentDataType.INTEGER);
        var providerName = root.get(MaceratorKeys.FUEL_PROVIDER, PersistentDataType.STRING);
        var providerData = root.get(MaceratorKeys.FUEL_PROVIDER_DATA, PersistentDataType.TAG_CONTAINER);
        if (version == null || version != MaceratorFuel.SCHEMA_VERSION || providerName == null || providerData == null) {
            return Optional.empty();
        }

        var providerKey = NamespacedKey.fromString(providerName);
        var provider = providerKey == null ? null : this.providers.get(providerKey);
        if (provider == null) {
            return Optional.empty();
        }
        return provider.resolve(new MaceratorFuelContext(level, position, fuel, providerData));
    }

    private Optional<MaceratorFuelProperties> resolveLegacy(PersistentDataContainerView container) {
        var burnTime = container.get(MaceratorKeys.LEGACY_FUEL_BURN_TIME, PersistentDataType.INTEGER);
        if (burnTime == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new MaceratorFuelProperties(burnTime, 1.0F));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}
