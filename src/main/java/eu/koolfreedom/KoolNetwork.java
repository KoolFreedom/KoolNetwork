package eu.koolfreedom;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.Dependency;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.slf4j.Logger;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Plugin(
        id = "koolnetwork",
        name = "KoolNetwork",
        version = "1.0",
        description = "Network routing plugin for KoolFreedom.",
        authors = {"gamingto12"},
        dependencies = {@Dependency(id = "floodgate", optional = true)}
)
public class KoolNetwork
{
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#a78bfa:#818cf8><b>KoolNetwork</b></gradient> <dark_gray>»</dark_gray> ";

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    private List<String> devWhitelist = new ArrayList<>();
    private CrackedAuthManager authManager;

    @Inject
    public KoolNetwork(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory)
    {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event)
    {
        loadConfig();
        authManager = new CrackedAuthManager(dataDirectory, logger);

        server.getCommandManager().register(
                server.getCommandManager().metaBuilder("server")
                        .aliases("s", "join")
                        .plugin(this)
                        .build(),
                new ServerCommand(server, this)
        );

        server.getCommandManager().register(
                server.getCommandManager().metaBuilder("koolnetwork")
                        .aliases("kn")
                        .plugin(this)
                        .build(),
                new AdminCommand(this)
        );

            server.getCommandManager().register(
                server.getCommandManager().metaBuilder("register")
                    .aliases("reg")
                    .plugin(this)
                    .build(),
                new AuthCommand(this, true)
            );

            server.getCommandManager().register(
                server.getCommandManager().metaBuilder("login")
                    .aliases("l")
                    .plugin(this)
                    .build(),
                new AuthCommand(this, false)
            );

        server.getEventManager().register(this, new NetworkListener(server, this));

        logger.info("KoolNetwork loaded. Dev whitelist has {} player(s).", devWhitelist.size());
    }

    @SuppressWarnings("unchecked")
    public void loadConfig()
    {
        try
        {
            Files.createDirectories(dataDirectory);
            final Path configPath = dataDirectory.resolve("config.yml");

            // Copy default config if it doesn't exist
            if (!Files.exists(configPath))
            {
                try (InputStream in = getClass().getResourceAsStream("/config.yml");
                     OutputStream out = Files.newOutputStream(configPath))
                {
                    if (in != null) in.transferTo(out);
                }
            }

            // Load config
            try (InputStream in = Files.newInputStream(configPath))
            {
                final Map<String, Object> config = new Yaml().load(in);
                if (config != null && config.containsKey("dev-whitelist"))
                {
                    devWhitelist = (List<String>) config.get("dev-whitelist");
                }
                else
                {
                    devWhitelist = new ArrayList<>();
                }
            }

            logger.info("Config loaded. Dev whitelist: {} player(s).", devWhitelist.size());
        }
        catch (IOException e)
        {
            logger.error("Failed to load config: {}", e.getMessage());
        }
    }

    public boolean isDevWhitelisted(String uuid)
    {
        return devWhitelist.contains(uuid);
    }

    public ProxyServer getServer() { return server; }
    public Logger getLogger()      { return logger; }
    public CrackedAuthManager getAuthManager() { return authManager; }

    // --- Admin command ---

    public class AdminCommand implements SimpleCommand
    {
        private final KoolNetwork plugin;

        public AdminCommand(KoolNetwork plugin) { this.plugin = plugin; }

        @Override
        public void execute(Invocation invocation)
        {
            if (!invocation.source().hasPermission("koolfreedom.admin"))
            {
                invocation.source().sendMessage(MM.deserialize(PREFIX + "<red>No permission."));
                return;
            }

            String[] args = invocation.arguments();
            if (args.length == 0 || args[0].equalsIgnoreCase("help"))
            {
                invocation.source().sendMessage(MM.deserialize(
                        PREFIX + "<gray>Commands: <white>/kn reload</white>"));
                return;
            }

            if (args[0].equalsIgnoreCase("reload"))
            {
                plugin.loadConfig();
                invocation.source().sendMessage(MM.deserialize(
                        PREFIX + "<green>Config reloaded. Dev whitelist now has <white>"
                                + devWhitelist.size() + "</white> player(s)."));
            }
        }

        @Override
        public boolean hasPermission(Invocation invocation)
        {
            return invocation.source().hasPermission("koolfreedom.admin");
        }

        @Override
        public List<String> suggest(Invocation invocation)
        {
            return invocation.arguments().length <= 1 ? List.of("reload", "help") : List.of();
        }
    }
}