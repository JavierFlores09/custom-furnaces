package me.javierflores.customfurnaces.macerator.fuel;

import java.util.Objects;
import java.util.function.Consumer;
import me.javierflores.customfurnaces.macerator.MaceratorKeys;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class MaceratorFuel {

    static final int SCHEMA_VERSION = 1;

    private MaceratorFuel() {
    }

    public static void setBurnTime(ItemStack item, int ticks) {
        setConstant(item, ticks, 1.0F);
    }

    public static void setConstant(ItemStack item, int ticks, float speedMultiplier) {
        var properties = new MaceratorFuelProperties(ticks, speedMultiplier);
        setProvider(item, MaceratorKeys.CONSTANT_FUEL_PROVIDER, data -> {
            data.set(MaceratorKeys.FUEL_BURN_TIME, PersistentDataType.INTEGER, properties.burnTime());
            data.set(MaceratorKeys.FUEL_SPEED_MULTIPLIER, PersistentDataType.FLOAT, properties.speedMultiplier());
        });
    }

    public static void setProvider(
        ItemStack item,
        NamespacedKey provider,
        Consumer<PersistentDataContainer> dataEditor
    ) {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(dataEditor, "dataEditor");
        item.editPersistentDataContainer(container -> {
            var context = container.getAdapterContext();
            var providerData = context.newPersistentDataContainer();
            dataEditor.accept(providerData);

            var root = context.newPersistentDataContainer();
            root.set(MaceratorKeys.FUEL_SCHEMA_VERSION, PersistentDataType.INTEGER, SCHEMA_VERSION);
            root.set(MaceratorKeys.FUEL_PROVIDER, PersistentDataType.STRING, provider.asString());
            root.set(MaceratorKeys.FUEL_PROVIDER_DATA, PersistentDataType.TAG_CONTAINER, providerData);

            container.set(MaceratorKeys.FUEL_ROOT, PersistentDataType.TAG_CONTAINER, root);
            container.remove(MaceratorKeys.LEGACY_FUEL_BURN_TIME);
        });
    }
}
