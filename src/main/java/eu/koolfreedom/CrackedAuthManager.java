package eu.koolfreedom;

import com.velocitypowered.api.proxy.Player;
import org.slf4j.Logger;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CrackedAuthManager
{
    private static final int ITERATIONS = 160_000;
    private static final int KEY_BITS = 256;
    private static final int SALT_BYTES = 16;

    public enum Result { SUCCESS, NOT_CRACKED, ALREADY_REGISTERED, NOT_REGISTERED, INVALID_PASSWORD }

    private final Path accountsFile;
    private final Logger logger;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, PasswordRecord> accounts = new HashMap<>();
    private final Map<UUID, SessionAccount> sessions = new ConcurrentHashMap<>();
    private final Set<UUID> authenticatedSessions = ConcurrentHashMap.newKeySet();

    public CrackedAuthManager(Path dataDirectory, Logger logger)
    {
        this.accountsFile = dataDirectory.resolve("cracked-accounts.yml");
        this.logger = logger;
        load();
    }

    public void markCracked(UUID sessionId, UUID playerId, String username)
    {
        sessions.put(sessionId, new SessionAccount(username.toLowerCase(java.util.Locale.ROOT)));
    }

    public boolean isCracked(Player player)
    {
        return sessions.containsKey(player.getSessionId());
    }

    public boolean isAuthenticated(Player player)
    {
        return authenticatedSessions.contains(player.getSessionId());
    }

    public void disconnect(UUID sessionId)
    {
        sessions.remove(sessionId);
        authenticatedSessions.remove(sessionId);
    }

    public Result register(Player player, char[] password) throws Exception
    {
        final UUID sessionId = player.getSessionId();
        final SessionAccount session = sessions.get(sessionId);
        if (session == null) return Result.NOT_CRACKED;
        if (!validPassword(password)) return Result.INVALID_PASSWORD;

        synchronized (accounts)
        {
            if (accounts.containsKey(session.username)) return Result.ALREADY_REGISTERED;
        }

        final byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        final PasswordRecord record = new PasswordRecord(salt, derive(password, salt));

        synchronized (accounts)
        {
            if (accounts.containsKey(session.username)) return Result.ALREADY_REGISTERED;
            accounts.put(session.username, record);
            try
            {
                save();
            }
            catch (IOException e)
            {
                accounts.remove(session.username);
                throw e;
            }
        }

        if (sessions.get(sessionId) != session) return Result.NOT_CRACKED;
        authenticatedSessions.add(sessionId);
        return Result.SUCCESS;
    }

    public Result login(Player player, char[] password) throws Exception
    {
        final UUID sessionId = player.getSessionId();
        final SessionAccount session = sessions.get(sessionId);
        if (session == null) return Result.NOT_CRACKED;
        if (!validPassword(password)) return Result.INVALID_PASSWORD;

        PasswordRecord record;
        synchronized (accounts)
        {
            record = accounts.get(session.username);
        }
        if (record == null) return Result.NOT_REGISTERED;

        byte[] supplied = derive(password, record.salt);
        if (!MessageDigest.isEqual(record.hash, supplied)) return Result.INVALID_PASSWORD;
        if (sessions.get(sessionId) != session) return Result.NOT_CRACKED;

        authenticatedSessions.add(sessionId);
        return Result.SUCCESS;
    }

    private boolean validPassword(char[] password)
    {
        return password != null && password.length >= 8 && password.length <= 128;
    }

    private byte[] derive(char[] password, byte[] salt) throws Exception
    {
        final PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);
        try
        {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        }
        finally
        {
            spec.clearPassword();
        }
    }

    private void load()
    {
        if (!Files.exists(accountsFile)) return;
        try
        {
            final Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
            final Object loaded = yaml.load(Files.readString(accountsFile, StandardCharsets.UTF_8));
            if (!(loaded instanceof Map<?, ?> data)) return;

            for (Map.Entry<?, ?> entry : data.entrySet())
            {
                if (!(entry.getKey() instanceof String username) || !(entry.getValue() instanceof Map<?, ?> values))
                    continue;
                final Object salt = values.get("salt");
                final Object hash = values.get("hash");
                if (!(salt instanceof String saltValue) || !(hash instanceof String hashValue)) continue;
                final byte[] saltBytes = Base64.getDecoder().decode(saltValue);
                final byte[] hashBytes = Base64.getDecoder().decode(hashValue);
                if (saltBytes.length == SALT_BYTES && hashBytes.length == KEY_BITS / 8)
                    accounts.put(username, new PasswordRecord(saltBytes, hashBytes));
            }
        }
        catch (Exception e)
        {
            logger.error("Failed to load cracked player accounts", e);
        }
    }

    private void save() throws IOException
    {
        final Map<String, Object> output = new LinkedHashMap<>();
        for (Map.Entry<String, PasswordRecord> entry : accounts.entrySet())
        {
            final Map<String, String> values = new LinkedHashMap<>();
            values.put("salt", Base64.getEncoder().encodeToString(entry.getValue().salt));
            values.put("hash", Base64.getEncoder().encodeToString(entry.getValue().hash));
            output.put(entry.getKey(), values);
        }

        final DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        final Path temporaryFile = accountsFile.resolveSibling(accountsFile.getFileName() + ".tmp");
        Files.writeString(temporaryFile, new Yaml(options).dump(output), StandardCharsets.UTF_8);
        try
        {
            Files.move(temporaryFile, accountsFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (IOException e)
        {
            Files.move(temporaryFile, accountsFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private record SessionAccount(String username) { }
    private record PasswordRecord(byte[] salt, byte[] hash) { }
}