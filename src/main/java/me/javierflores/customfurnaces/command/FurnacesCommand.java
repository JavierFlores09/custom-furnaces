package me.javierflores.customfurnaces.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.logging.Level;
import me.javierflores.customfurnaces.CustomFurnacesPlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

public final class FurnacesCommand {

    private static final String RELOAD_PERMISSION = "customfurnaces.command.reload";
    private static final DynamicCommandExceptionType RELOAD_FAILED = new DynamicCommandExceptionType(
        message -> new LiteralMessage("Failed to reload Custom Furnaces: " + message)
    );

    private final CustomFurnacesPlugin plugin;

    public FurnacesCommand(CustomFurnacesPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        this.plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
            event.registrar().register(
                Commands.literal("furnaces")
                    .then(Commands.literal("reload")
                        .requires(source -> source.getSender().hasPermission(RELOAD_PERMISSION))
                        .executes(context -> this.reload(context.getSource().getSender())))
                    .build(),
                "Manages Custom Furnaces"
            )
        );
    }

    private int reload(CommandSender sender) throws CommandSyntaxException {
        int sent;
        try {
            sent = this.plugin.reloadConfiguration();
        } catch (RuntimeException exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Failed to reload the configuration", exception);
            var message = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
            throw RELOAD_FAILED.create(message);
        }

        sender.sendMessage(Component.text(
            "Custom Furnaces configuration reloaded; sent the resource pack to " + sent + " online player(s)."
        ));
        return Command.SINGLE_SUCCESS;
    }
}
