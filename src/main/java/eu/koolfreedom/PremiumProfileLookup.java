package eu.koolfreedom;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

final class PremiumProfileLookup
{
    private static final String PROFILE_ENDPOINT = "https://api.mojang.com/users/profiles/minecraft/";
    private static final long PREMIUM_CACHE_NANOS = Duration.ofMinutes(10).toNanos();
    private static final long CRACKED_CACHE_NANOS = Duration.ofMinutes(2).toNanos();

    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build();
    private final Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
    private final ConcurrentMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, CompletableFuture<Boolean>> inFlight = new ConcurrentHashMap<>();

    CompletableFuture<Boolean> isPremium(String username)
    {
        if (username == null || !username.matches("[A-Za-z0-9_]{1,16}"))
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid username"));

        final String key = username.toLowerCase(java.util.Locale.ROOT);
        final CacheEntry cached = cache.get(key);
        if (cached != null && cached.expiresAtNanos > System.nanoTime())
            return CompletableFuture.completedFuture(cached.premium);

        final CompletableFuture<Boolean> pending = new CompletableFuture<>();
        final CompletableFuture<Boolean> existing = inFlight.putIfAbsent(key, pending);
        if (existing != null) return existing;

        final String encodedName = URLEncoder.encode(username, StandardCharsets.UTF_8);
        final HttpRequest request = HttpRequest.newBuilder(URI.create(PROFILE_ENDPOINT + encodedName))
            .timeout(Duration.ofSeconds(5))
            .header("Accept", "application/json")
            .header("User-Agent", "KoolNetwork/1.0")
            .GET()
            .build();

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .thenApply(this::parseResponse)
            .whenComplete((premium, error) ->
            {
                if (error == null)
                {
                    long ttl = premium ? PREMIUM_CACHE_NANOS : CRACKED_CACHE_NANOS;
                    cache.put(key, new CacheEntry(premium, System.nanoTime() + ttl));
                    pending.complete(premium);
                }
                else
                {
                    pending.completeExceptionally(error);
                }
                inFlight.remove(key, pending);
            });

        return pending;
    }

    private boolean parseResponse(HttpResponse<String> response)
    {
        if (response.statusCode() == 404) return false;
        if (response.statusCode() != 200)
            throw new IllegalStateException("Mojang profile lookup returned HTTP " + response.statusCode());

        final Object parsed = yaml.load(response.body());
        if (!(parsed instanceof Map<?, ?> profile)
            || !(profile.get("id") instanceof String id)
            || !id.matches("[0-9a-fA-F]{32}")
            || !(profile.get("name") instanceof String))
            throw new IllegalStateException("Mojang returned an invalid profile response");

        return true;
    }

    private record CacheEntry(boolean premium, long expiresAtNanos) { }
}