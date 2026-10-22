package eu.koolfreedom;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.time.Duration;
import java.util.Optional;

public class NetworkListener
{
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#a78bfa:#818cf8><b>KoolFreedom</b></gradient> <dark_gray>»</dark_gray> ";
    private static final String LIMBO  = "limbo";

    private final ProxyServer proxy;
    private final KoolNetwork plugin;

    public NetworkListener(ProxyServer proxy, KoolNetwork plugin)
    {
        this.proxy  = proxy;
        this.plugin = plugin;
    }

    @Subscribe
    public void onPlayerChooseInitialServer(PlayerChooseInitialServerEvent event)
    {
        proxy.getServer(LIMBO).ifPresent(event::setInitialServer);

        proxy.getScheduler()
                .buildTask(plugin, () -> event.getPlayer().sendMessage(MM.deserialize(
                        "\n" + PREFIX + "<white>Welcome to KoolFreedom!</white>\n\n"
                        + "<dark_gray> ┌</dark_gray>\n"
                        + "<dark_gray> ├ </dark_gray><gradient:#34d399:#6ee7b7>survival</gradient> <dark_gray>—</dark_gray> <gray>Survival SMP</gray>\n"
                        + "<dark_gray> ├ </dark_gray><gradient:#f87171:#fca5a5>freeop</gradient>   <dark_gray>—</dark_gray> <gray>FreeOP server</gray>\n"
                        + (plugin.isDevWhitelisted(event.getPlayer().getUniqueId().toString())
                                ? "<dark_gray> ├ </dark_gray><gradient:#818cf8:#a78bfa>dev</gradient>      <dark_gray>—</dark_gray> <gray>Developer testing <dark_gray>[private]</dark_gray></gray>\n"
                                : "")
                        + "<dark_gray> └</dark_gray>\n\n"
                        + "<gray>Use <white>/server <name></white> to connect.</gray>\n")))
                .delay(Duration.ofSeconds(1))
                .schedule();
    }

    @Subscribe
    public void onKickedFromServer(KickedFromServerEvent event)
    {
        Optional<RegisteredServer> limbo = proxy.getServer(LIMBO);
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