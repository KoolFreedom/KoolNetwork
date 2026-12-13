package eu.koolfreedom;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class ServerCommand implements SimpleCommand
{
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#a78bfa:#818cf8><b>KoolFreedom</b></gradient> <dark_gray>»</dark_gray> ";
    private static final List<String> PUBLIC_SERVERS = List.of("survival", "freeop");
    private static final List<String> ALL_SERVERS    = List.of("survival", "freeop", "dev");

    private final ProxyServer proxy;
    private final KoolNetwork plugin;

    public ServerCommand(ProxyServer proxy, KoolNetwork plugin)
    {
        this.proxy  = proxy;
        this.plugin = plugin;
    }

    @Override
    public void execute(Invocation invocation)
    {
        if (!(invocation.source() instanceof Player player))
        {
            invocation.source().sendMessage(MM.deserialize("<red>Only players can use this command."));
            return;
        }

        if (plugin.getAuthManager().isCracked(player) && !plugin.getAuthManager().isAuthenticated(player))
        {
            player.sendMessage(MM.deserialize(PREFIX + "<red>Authenticate first with <white>/register</white> or <white>/login</white>."));
            return;
        }

        final String[] args = invocation.arguments();

        if (args.length == 0)
        {
            sendServerList(player);
            return;
        }

        final String target = args[0].toLowerCase();

        if (!ALL_SERVERS.contains(target))
        {
            player.sendMessage(MM.deserialize(
                    PREFIX + "<red>Unknown server <white><name></white>. Available: <white>"
                            + String.join(", ", getVisibleServers(player)) + "</white>.",
                    Placeholder.unparsed("name", args[0])));
            return;
        }

        // Dev server access check
        if (target.equals("dev") && !isAuthorized(player))
        {
            player.sendMessage(MM.deserialize(
                    PREFIX + "<red>The <gradient:#818cf8:#a78bfa>dev</gradient> server is private.\n"
                    + "<gray>Access is restricted to developers and authorized staff only."));
            return;
        }

        final Optional<RegisteredServer> registeredServer = proxy.getServer(target);
        if (registeredServer.isEmpty())
        {
            player.sendMessage(MM.deserialize(
                    PREFIX + "<red>The <white>" + target + "</white> server is currently unavailable."));
            return;
        }

        // Don't move them if they're already on that server
        if (player.getCurrentServer().isPresent() &&
                player.getCurrentServer().get().getServerInfo().getName().equalsIgnoreCase(target))
        {
            player.sendMessage(MM.deserialize(PREFIX + "<gray>You are already on <white>" + target + "</white>."));
            return;
        }

        player.sendMessage(MM.deserialize(PREFIX + "<gray>Connecting you to <white>" + target + "</white>..."));

        player.createConnectionRequest(registeredServer.get()).connect().thenAccept(result ->
        {
            if (!result.isSuccessful())
            {
                player.sendMessage(MM.deserialize(
                        PREFIX + "<red>Could not connect to <white>" + target
                                + "</white>. The server may be starting up — try again in a moment."));
            }
        });
    }

    private void sendServerList(Player player)
    {
        boolean isDev = isAuthorized(player);

        final StringBuilder list = new StringBuilder();
        list.append("\n").append(PREFIX).append("<white>Available servers:</white>\n")
            .append("<dark_gray> ┌</dark_gray>\n")
            .append("<dark_gray> ├ </dark_gray><gradient:#34d399:#6ee7b7>survival</gradient> <dark_gray>—</dark_gray> <gray>Survival SMP</gray>\n")
            .append("<dark_gray> ├ </dark_gray><gradient:#f87171:#fca5a5>freeop</gradient>   <dark_gray>—</dark_gray> <gray>FreeOP server</gray>\n");

        if (isDev)
            list.append("<dark_gray> ├ </dark_gray><gradient:#818cf8:#a78bfa>dev</gradient>      <dark_gray>—</dark_gray> <gray>Developer testing <dark_gray>[private]</dark_gray></gray>\n");

        list.append("<dark_gray> └</dark_gray>\n")
            .append("\n<gray>Use <white>/server <name></white> to connect.</gray>\n");

        player.sendMessage(MM.deserialize(list.toString()));
    }

    private boolean isAuthorized(Player player)
    {
        return plugin.isDevWhitelisted(player.getUniqueId().toString());
    }

    private List<String> getVisibleServers(Player player)
    {
        return isAuthorized(player) ? ALL_SERVERS : PUBLIC_SERVERS;
    }

    @Override
    public CompletableFuture<List<String>> suggestAsync(Invocation invocation)
    {
        if (!(invocation.source() instanceof Player player))
            return CompletableFuture.completedFuture(List.of());

        String[] args = invocation.arguments();
        if (args.length <= 1)
        {
            String partial = args.length == 0 ? "" : args[0].toLowerCase();
            return CompletableFuture.completedFuture(
                    getVisibleServers(player).stream()
                            .filter(s -> s.startsWith(partial))
                            .toList());
        }
        return CompletableFuture.completedFuture(List.of());
    }

    @Override
    public boolean hasPermission(Invocation invocation) { return true; }
}