package org.Cry_Legende.sHRelay.core;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Valeurs de config.yml. Paper lit enable-queue et queue-limit, Velocity lit log-relayed et allowed-commands ;
 * une clé absente du fichier du serveur prend la valeur du fichier du jar.
 */
public record RelaySettings(boolean enableQueue, int queueLimit, boolean logRelayed, Set<String> allowedCommands) {

    public static RelaySettings of(Map<?, ?> file, Map<?, ?> bundled) {
        // Au moins 1 : avec 0 ou une valeur négative, la file vide lèverait une exception à chaque commande
        int limit = Math.max(1, number(value(file, bundled, "queue-limit"), 100));
        Set<String> allowed = new HashSet<>();
        if (value(file, bundled, "allowed-commands") instanceof List<?> list) {
            for (Object o : list) {
                if (o != null) {
                    allowed.add(String.valueOf(o).trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return new RelaySettings(
            bool(value(file, bundled, "enable-queue"), true),
            limit,
            bool(value(file, bundled, "log-relayed"), true),
            Set.copyOf(allowed));
    }

    private static Object value(Map<?, ?> file, Map<?, ?> bundled, String key) {
        Object value = file.get(key);
        return value != null ? value : bundled.get(key);
    }

    private static boolean bool(Object value, boolean fallback) {
        return value instanceof Boolean b ? b : fallback;
    }

    private static int number(Object value, int fallback) {
        return value instanceof Number n ? n.intValue() : fallback;
    }
}
