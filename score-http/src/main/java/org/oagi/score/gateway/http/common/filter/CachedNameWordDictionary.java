package org.oagi.score.gateway.http.common.filter;

import java.time.Duration;
import java.util.Collection;
import java.util.function.Supplier;

/**
 * A {@link NameWordDictionary} that is built when it is first asked for, and kept for a while, because it reads
 * every name. A name that was added since then is not in it until it is built again.
 */
public class CachedNameWordDictionary {

    private static final Duration LIFETIME = Duration.ofMinutes(10);

    private NameWordDictionary dictionary;
    private long builtAt;

    public synchronized NameWordDictionary get(Supplier<Collection<String>> names) {
        if (dictionary == null || System.nanoTime() - builtAt > LIFETIME.toNanos()) {
            dictionary = new NameWordDictionary(names.get());
            builtAt = System.nanoTime();
        }
        return dictionary;
    }
}
