package me.javierflores.customfurnaces.resourcepack;

import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.logging.Level;
import me.javierflores.zipbundler.runtime.BundleInfo;
import net.kyori.adventure.resource.ResourcePackCallback;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class ResourcePackSendListener implements Listener {

    private final JavaPlugin plugin;
    private final BundleInfo resourcePack;
    private final boolean requiresVirtualHost;
    private final Function<InetSocketAddress, URI> uriFactory;
    private final UUID id;

    private ResourcePackSendListener(
        JavaPlugin plugin,
        BundleInfo resourcePack,
        boolean requiresVirtualHost,
        Function<InetSocketAddress, URI> uriFactory
    ) {
        this.plugin = plugin;
        this.resourcePack = resourcePack;
        this.requiresVirtualHost = requiresVirtualHost;
        this.uriFactory = uriFactory;
        this.id = UUID.nameUUIDFromBytes(
            (resourcePack.containerName() + ":" + resourcePack.name()).getBytes(StandardCharsets.UTF_8)
        );
    }

    public static ResourcePackSendListener registerDevelopment(JavaPlugin plugin, BundleInfo resourcePack, String path) {
        return register(plugin, resourcePack, true, virtualHost -> developmentUri(virtualHost, path));
    }

    public static ResourcePackSendListener registerHosted(JavaPlugin plugin, BundleInfo resourcePack, URI uri) {
        return register(plugin, resourcePack, false, ignored -> uri);
    }

    private static ResourcePackSendListener register(
        JavaPlugin plugin,
        BundleInfo resourcePack,
        boolean requiresVirtualHost,
        Function<InetSocketAddress, URI> uriFactory
    ) {
        var listener = new ResourcePackSendListener(plugin, resourcePack, requiresVirtualHost, uriFactory);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        return listener;
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
    }

    public boolean sendTo(Player player) {
        var virtualHost = player.getVirtualHost();
        if (this.requiresVirtualHost && virtualHost == null) {
            this.plugin.getLogger().warning("Cannot determine the resource-pack URL for " + player.getName());
            return false;
        }

        URI uri;
        try {
            uri = this.uriFactory.apply(virtualHost);
        } catch (IllegalArgumentException exception) {
            this.plugin.getLogger().log(Level.WARNING, "Cannot create the resource-pack URL for " + player.getName(), exception);
            return false;
        }

        player.sendResourcePacks(
            this.request(uri, ResourcePackCallback.onTerminal(
                (packId, audience) -> {
                },
                (packId, audience) -> player.kick(Component.text("The server resource pack could not be applied."))
            ))
        );
        return true;
    }

    @EventHandler
    public void onConfigure(AsyncPlayerConnectionConfigureEvent event) {
        var connection = event.getConnection();
        var virtualHost = connection.getVirtualHost();
        if (this.requiresVirtualHost && virtualHost == null) {
            connection.disconnect(Component.text("Cannot determine the server resource-pack URL."));
            return;
        }

        URI uri;
        try {
            uri = this.uriFactory.apply(virtualHost);
        } catch (IllegalArgumentException exception) {
            this.plugin.getLogger().log(Level.WARNING, "Cannot create the resource-pack URL", exception);
            connection.disconnect(Component.text("Cannot create the server resource-pack URL."));
            return;
        }

        var completion = new CompletableFuture<Boolean>();
        connection.getAudience().sendResourcePacks(
            this.request(uri, ResourcePackCallback.onTerminal(
                    (packId, audience) -> completion.complete(true),
                    (packId, audience) -> completion.complete(false)
                ))
        );

        try {
            if (!completion.get(10, TimeUnit.SECONDS)) {
                connection.disconnect(Component.text("The server resource pack could not be applied."));
            }
        } catch (TimeoutException exception) {
            connection.disconnect(Component.text("Timed out while waiting for the server resource pack."));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            connection.disconnect(Component.text("Resource-pack configuration was interrupted."));
        } catch (ExecutionException exception) {
            this.plugin.getLogger().log(Level.WARNING, "Resource-pack callback failed", exception.getCause());
            connection.disconnect(Component.text("The server resource pack could not be applied."));
        }
    }

    private ResourcePackRequest request(URI uri, ResourcePackCallback callback) {
        var info = ResourcePackInfo.resourcePackInfo(this.id, uri, this.resourcePack.sha1());
        return ResourcePackRequest.resourcePackRequest()
            .packs(info)
            .required(true)
            .callback(callback)
            .build();
    }

    private static URI developmentUri(InetSocketAddress virtualHost, String path) {
        try {
            return new URI("http", null, virtualHost.getHostString(), virtualHost.getPort(), path, null, null);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Invalid development resource-pack URL", exception);
        }
    }
}
