package me.javierflores.customfurnaces.macerator;

import org.bukkit.NamespacedKey;

public final class MaceratorKeys {

    // Preserve the two namespaces used by existing placed blocks, recipes, and item data.
    private static final String PLUGIN_NAMESPACE = "paper-test-plugin";
    private static final String ITEM_DATA_NAMESPACE = "testplugin";

    static final NamespacedKey BLOCK_MARKER = pluginKey("macerator");
    static final NamespacedKey CRAFTING_RECIPE = pluginKey("macerator_recipe");
    public static final NamespacedKey RAW_GOLD_RECIPE = pluginKey("raw_gold_to_gold_dust");
    public static final NamespacedKey COAL_DUST_RECIPE = pluginKey("coal_to_coal_dust");

    public static final NamespacedKey QUANTITY_NUMERATOR = itemDataKey("quantity_numerator");
    public static final NamespacedKey QUANTITY_DENOMINATOR = itemDataKey("quantity_denominator");

    public static final NamespacedKey FUEL_ROOT = itemDataKey("macerator_fuel");
    public static final NamespacedKey FUEL_SCHEMA_VERSION = itemDataKey("version");
    public static final NamespacedKey FUEL_PROVIDER = itemDataKey("provider");
    public static final NamespacedKey FUEL_PROVIDER_DATA = itemDataKey("provider_data");
    public static final NamespacedKey FUEL_BURN_TIME = itemDataKey("burn_time");
    public static final NamespacedKey FUEL_SPEED_MULTIPLIER = itemDataKey("speed_multiplier");
    public static final NamespacedKey LEGACY_FUEL_BURN_TIME = itemDataKey("macerator_fuel_time");
    public static final NamespacedKey CONSTANT_FUEL_PROVIDER = itemDataKey("constant");

    private MaceratorKeys() {
    }

    private static NamespacedKey pluginKey(String value) {
        return new NamespacedKey(PLUGIN_NAMESPACE, value);
    }

    private static NamespacedKey itemDataKey(String value) {
        return new NamespacedKey(ITEM_DATA_NAMESPACE, value);
    }
}
