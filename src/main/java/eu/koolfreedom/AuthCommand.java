package eu.koolfreedom;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

final class AuthCommand implements SimpleCommand
{
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#a78bfa:#818cf8><b>KoolFreedom</b></gradient> <dark_gray>»</dark_gray> ";

    private final KoolNetwork plugin;
    private final boolean registration;

    AuthCommand(KoolNetwork plugin, boolean registration)
    {
        this.plugin = plugin;
        this.registration = registration;
    }

    @Override
    public void execute(Invocation invocation)
    {
        if (!(invocation.source() instanceof Player player))
        {
            invocation.source().sendMessage(MM.deserialize("<red>Only players can use this command."));
            return;
        }

        final String[] args = invocation.arguments();
        if (registration ? args.length != 2 : args.length != 1)
        {
            player.sendMessage(MM.deserialize(registration
                ? PREFIX + "<gray>Usage: <white>/register <password> <confirm>"
                : PREFIX + "<gray>Usage: <white>/login <password>"));
            return;
        }

        if (!plugin.getAuthManager().isCracked(player))
        {
            player.sendMessage(MM.deserialize(PREFIX + "<gray>Premium accounts do not need password authentication."));
            return;
        }
        if (plugin.getAuthManager().isAuthenticated(player))
        {
            player.sendMessage(MM.deserialize(PREFIX + "<green>You are already authenticated."));
            return;
        }

        char[] password = args[0].toCharArray();
        if (registration && !args[0].equals(args[1]))
        {
            player.sendMessage(MM.deserialize(PREFIX + "<red>The passwords do not match."));
            return;
        }

        CompletableFuture.runAsync(() ->
        {
            try
            {
                final CrackedAuthManager.Result result = registration
                    ? plugin.getAuthManager().register(player, password)
                    : plugin.getAuthManager().login(player, password);
                sendResult(player, result);
            }
            catch (Exception e)
            {
                plugin.getLogger().error("Failed to process cracked account authentication", e);
                player.sendMessage(MM.deserialize(PREFIX + "<red>Authentication failed due to a server error."));
            }
            finally
            {
                Arrays.fill(password, '\0');
            }
        });
    }

    private void sendResult(Player player, CrackedAuthManager.Result result)
    {
        switch (result)
        {
            case SUCCESS -> player.sendMessage(MM.deserialize(
                PREFIX + "<green>Authenticated.</green> <gray>Use <white>/server <name></white> to continue."));
            case ALREADY_REGISTERED -> player.sendMessage(MM.deserialize(
                PREFIX + "<yellow>You already have an account. Use <white>/login <password></white>."));
            case NOT_REGISTERED -> player.sendMessage(MM.deserialize(
                PREFIX + "<yellow>No account found. Use <white>/register <password> <confirm></white>."));
            case INVALID_PASSWORD -> player.sendMessage(MM.deserialize(PREFIX + "<red>Invalid password."));
            case NOT_CRACKED -> player.sendMessage(MM.deserialize(PREFIX + "<red>This session is not a cracked account."));
        }
    }

    @Override
    public boolean hasPermission(Invocation invocation) { return true; }
}