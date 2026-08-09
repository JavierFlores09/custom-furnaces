package me.javierflores.customfurnaces;

import de.bsommerfeld.jshepherd.core.ConfigurationLoader;
import de.bsommerfeld.jshepherd.core.PersistenceDelegateFactoryRegistry;
import de.bsommerfeld.jshepherd.toml.TomlPersistenceDelegateFactory;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.bootstrap.PluginProviderContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import me.javierflores.customfurnaces.configuration.CustomFurnacesConfiguration;
import me.javierflores.zipbundler.runtime.BundleInfo;
import me.javierflores.zipbundler.runtime.ZipBundleCatalog;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class CustomFurnacesBootstrap implements PluginBootstrap {

    private static final String RESOURCE_PACK_CONTAINER = "resource_packs";
    private static final String RESOURCE_PACK_NAME = "custom_furnaces";
    private static final String CONFIG_FILE_NAME = "config.toml";

    @Override
    public void bootstrap(@NotNull BootstrapContext context) {
    }

    @Override
    public JavaPlugin createPlugin(PluginProviderContext context) {
        var configuration = loadConfiguration(context.getDataDirectory());
        try (var bundles = ZipBundleCatalog.open(context.getPluginSource())) {
            var resourcePack = requireResourcePack(bundles);
            var resourcePackPath = context.getDataDirectory().resolve(resourcePack.path());
            if (!bundles.verifyBundle(resourcePack)) {
                throw new IOException("Embedded resource pack does not match its bundle metadata");
            }
            bundles.copyBundle(resourcePack, resourcePackPath, StandardCopyOption.REPLACE_EXISTING);
            return new CustomFurnacesPlugin(configuration, resourcePack, resourcePackPath);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to extract the embedded resource pack to the plugin data directory", exception);
        }
    }

    private static CustomFurnacesConfiguration loadConfiguration(Path dataDirectory) {
        try {
            Files.createDirectories(dataDirectory);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to create the plugin data directory", exception);
        }

        PersistenceDelegateFactoryRegistry.registerFactory(new TomlPersistenceDelegateFactory());
        return ConfigurationLoader.from(dataDirectory.resolve(CONFIG_FILE_NAME))
            .withComments()
            .load(CustomFurnacesConfiguration::new);
    }

    private static BundleInfo requireResourcePack(ZipBundleCatalog bundles) {
        var resourcePack = bundles.bundles(RESOURCE_PACK_CONTAINER).get(RESOURCE_PACK_NAME);
        if (resourcePack == null) {
            throw new IllegalStateException(
                "Missing embedded resource pack '" + RESOURCE_PACK_CONTAINER + "/" + RESOURCE_PACK_NAME + "'"
            );
        }
        return resourcePack;
    }
}
