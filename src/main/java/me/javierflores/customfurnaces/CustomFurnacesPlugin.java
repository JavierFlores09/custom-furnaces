package me.javierflores.customfurnaces;

import java.net.URI;
import java.nio.file.Path;
import me.javierflores.customfurnaces.command.FurnacesCommand;
import me.javierflores.customfurnaces.configuration.CustomFurnacesConfiguration;
import me.javierflores.customfurnaces.macerator.MaceratorManager;
import me.javierflores.customfurnaces.macerator.fuel.MaceratorFuelRegistry;
import me.javierflores.customfurnaces.macerator.recipe.MaceratorRecipes;
import me.javierflores.customfurnaces.resourcepack.ResourcePackHttpServer;
import me.javierflores.customfurnaces.resourcepack.ResourcePackSendListener;
import me.javierflores.zipbundler.runtime.BundleInfo;
import org.bukkit.plugin.java.JavaPlugin;

public final class CustomFurnacesPlugin extends JavaPlugin {

    private final CustomFurnacesConfiguration configuration;
    private final BundleInfo resourcePack;
    private final Path resourcePackPath;
    private final ResourcePackHttpServer resourcePackHttpServer;
    private ResourcePackSendListener resourcePackSendListener;
    private final MaceratorFuelRegistry maceratorFuels = new MaceratorFuelRegistry();
    private final MaceratorRecipes maceratorRecipes = new MaceratorRecipes();
    private final MaceratorManager maceratorManager = new MaceratorManager(
        this,
        this.maceratorFuels,
        this.maceratorRecipes
    );

    public CustomFurnacesPlugin(CustomFurnacesConfiguration configuration, BundleInfo resourcePack, Path resourcePackPath) {
        this.configuration = configuration;
        this.resourcePack = resourcePack;
        this.resourcePackPath = resourcePackPath;
        this.resourcePackHttpServer = new ResourcePackHttpServer(resourcePack, resourcePackPath);
    }

    public CustomFurnacesConfiguration configuration() {
        return this.configuration;
    }

    public BundleInfo resourcePack() {
        return this.resourcePack;
    }

    public Path resourcePackPath() {
        return this.resourcePackPath;
    }

    public MaceratorFuelRegistry maceratorFuels() {
        return this.maceratorFuels;
    }

    public MaceratorRecipes maceratorRecipes() {
        return this.maceratorRecipes;
    }

    @Override
    public void onEnable() {
        this.configureResourcePack();
        this.maceratorRecipes.registerDefaults();
        this.maceratorManager.register();
        new FurnacesCommand(this).register();
    }

    @Override
    public void onDisable() {
        this.maceratorManager.close();
        this.maceratorRecipes.close();
        this.clearResourcePackConfiguration();
    }

    public int reloadConfiguration() {
        this.configuration.reload();
        if (!this.configuration.getLastLoadIssues().isEmpty()) {
            throw new IllegalArgumentException("Invalid config values: " + this.configuration.getLastLoadIssues());
        }
        this.configureResourcePack();

        if (this.resourcePackSendListener == null) {
            return 0;
        }

        var sent = 0;
        for (var player : this.getServer().getOnlinePlayers()) {
            if (this.resourcePackSendListener.sendTo(player)) {
                sent++;
            }
        }
        return sent;
    }

    private void configureResourcePack() {
        var configuredUri = this.configuredResourcePackUri();
        this.clearResourcePackConfiguration();

        if (this.configuration.devMode()) {
            this.resourcePackHttpServer.register();
            this.resourcePackSendListener = ResourcePackSendListener.registerDevelopment(
                this,
                this.resourcePack,
                this.resourcePackHttpServer.path()
            );
            this.getLogger().info("Development mode: serving the extracted resource pack at " + this.resourcePackHttpServer.path());
            return;
        }

        if (configuredUri == null) {
            this.getLogger().warning("No resource-pack-url is configured; players will not receive the Custom Furnaces resource pack");
            return;
        }

        this.resourcePackSendListener = ResourcePackSendListener.registerHosted(this, this.resourcePack, configuredUri);
        this.getLogger().info("Using externally hosted resource pack at " + configuredUri);
    }

    private URI configuredResourcePackUri() {
        if (this.configuration.devMode()) {
            return null;
        }

        var configuredUrl = this.configuration.resourcePackUrl().strip();
        if (configuredUrl.isEmpty()) {
            return null;
        }

        var uri = URI.create(configuredUrl);
        if (!uri.isAbsolute() || uri.getHost() == null
            || !(uri.getScheme().equalsIgnoreCase("http") || uri.getScheme().equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException("resource-pack-url must be an absolute HTTP or HTTPS URL");
        }
        return uri;
    }

    private void clearResourcePackConfiguration() {
        if (this.resourcePackSendListener != null) {
            this.resourcePackSendListener.unregister();
            this.resourcePackSendListener = null;
        }
        this.resourcePackHttpServer.unregister();
    }
}
