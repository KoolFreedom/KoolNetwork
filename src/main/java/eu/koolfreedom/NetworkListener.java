package eu.koolfreedom;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.player.GameProfileRequestEvent;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.util.GameProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

public class NetworkListener
{
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#a78bfa:#818cf8><b>KoolFreedom</b></gradient> <dark_gray>»</dark_gray> ";
    private static final String LIMBO  = "limbo";

    private final ProxyServer proxy;
    private final KoolNetwork plugin;
    private final PremiumProfileLookup profileLookup = new PremiumProfileLookup();
    private final ConcurrentMap<UUID, String> crackedSessions = new ConcurrentHashMap<>();

    public NetworkListener(ProxyServer proxy, KoolNetwork plugin)
    {
        this.proxy  = proxy;
        this.plugin = plugin;
    }

    @Subscribe(order = PostOrder.LATE)
    public EventTask onPreLogin(PreLoginEvent event)
    {
        final String username = event.getUsername();
        final UUID sessionId = event.getConnection().getSessionId();

        if (event.getResult().isForceOfflineMode())
        {
            return null;
        }

        return EventTask.withContinuation(continuation -> profileLookup.isPremium(username)
            .whenComplete((premium, error) ->
            {
                if (error != null)
                {
                    plugin.getLogger().warn("Unable to verify Minecraft profile for {}", username, error);
                    event.setResult(PreLoginEvent.PreLoginComponentResult.denied(
                        Component.text("Could not verify your Minecraft account. Please try again shortly.")));
                }
                else if (premium)
                {
                    event.setResult(PreLoginEvent.PreLoginComponentResult.forceOnlineMode());
                }
                else
                {
                    crackedSessions.put(sessionId, username);
                    event.setResult(PreLoginEvent.PreLoginComponentResult.forceOfflineMode());
                }

                continuation.resume();
            }));
    }

    @Subscribe
    public void onGameProfileRequest(GameProfileRequestEvent event)
    {
        final UUID sessionId = event.getConnection().getSessionId();
        final String username = crackedSessions.remove(sessionId);
        if (username == null) return;

        final GameProfile profile = event.getGameProfile();
        final String prefixedName = "+" + username.substring(0, Math.min(username.length(), 15));
        event.setGameProfile(profile.withName(prefixedName));
        plugin.getAuthManager().markCracked(sessionId, profile.getId(), username);
    }

    @Subscribe
    public void onServerPreConnect(ServerPreConnectEvent event)
    {
        if (!plugin.getAuthManager().isCracked(event.getPlayer())
            || plugin.getAuthManager().isAuthenticated(event.getPlayer())) return;

        if (!event.getOriginalServer().getServerInfo().getName().equalsIgnoreCase(LIMBO))
        {
            event.setResult(ServerPreConnectEvent.ServerResult.denied());
            event.getPlayer().sendMessage(MM.deserialize(
                PREFIX + "<red>Authenticate first with <white>/register</white> or <white>/login</white>."));
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event)
    {
        final UUID sessionId = event.getPlayer().getSessionId();
        crackedSessions.remove(sessionId);
        plugin.getAuthManager().disconnect(sessionId);
    }

    @Subscribe
    public void onPlayerChooseInitialServer(PlayerChooseInitialServerEvent event)
    {
        proxy.getServer(LIMBO).ifPresent(event::setInitialServer);
    }

    @Subscribe
    public void onServerPostConnect(ServerPostConnectEvent event)
    {
        if (event.getPreviousServer() != null) return;

        if (plugin.getAuthManager().isCracked(event.getPlayer())
            && !plugin.getAuthManager().isAuthenticated(event.getPlayer()))
        {
            event.getPlayer().sendMessage(MM.deserialize(
                "\n" + PREFIX + "<yellow>Cracked account detected.</yellow>\n"
                + "<gray>Use <white>/register <password> <confirm></white> to create an account,\n"
                + "or <white>/login <password></white> to continue.</gray>\n"));
            return;
        }

        event.getPlayer().sendMessage(MM.deserialize(
            "\n" + PREFIX + "<white>Welcome to KoolFreedom!</white>\n\n"
            + "<dark_gray> ┌</dark_gray>\n"
            + "<dark_gray> ├ </dark_gray><gradient:#34d399:#6ee7b7>survival</gradient> <dark_gray>—</dark_gray> <gray>Survival SMP</gray>\n"
            + "<dark_gray> ├ </dark_gray><gradient:#f87171:#fca5a5>freeop</gradient>   <dark_gray>—</dark_gray> <gray>FreeOP server</gray>\n"
            + (plugin.isDevWhitelisted(event.getPlayer().getUniqueId().toString())
                ? "<dark_gray> ├ </dark_gray><gradient:#818cf8:#a78bfa>dev</gradient>      <dark_gray>—</dark_gray> <gray>Developer testing <dark_gray>[private]</dark_gray></gray>\n"
                : "")
            + "<dark_gray> └</dark_gray>\n\n"
            + "<gray>Use <white>/server <name></white> to connect.</gray>\n"));
    }

    @Subscribe
    public void onKickedFromServer(KickedFromServerEvent event)
    {
        final Optional<RegisteredServer> limbo = proxy.getServer(LIMBO);
        if (limbo.isEmpty()) return;
        if (event.getServer().getServerInfo().getName().equalsIgnoreCase(LIMBO)) return;

        event.setResult(KickedFromServerEvent.RedirectPlayer.create(
                limbo.get(),
                MM.deserialize(
                        PREFIX + "<red>You were disconnected from <white>"
                                + event.getServer().getServerInfo().getName()
                                + "</white>.<newline>"
                                + "<gray>Use <white>/server <name></white> to reconnect.")));
    }
}