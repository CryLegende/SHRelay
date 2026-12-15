package org.Cry_Legende.sHRelay.core;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Valeurs de config.yml. Paper lit enable-queue et queue-limit, Velocity lit log-relayed, allowed-commands et
 * allowed-console-commands ; une clé absente du fichier du serveur prend la valeur du fichier du jar.
 */
public record RelaySettings(boolean enableQueue, int queueLimit, boolean logRelayed, Set<String> allowedCommands,
                            Set<String> consoleCommands) {

    /** Valeur de allowed-console-commands qui fait suivre au mode console la liste allowed-commands. */
    public static final String SAME_AS_ALLOWED = "*";

    public static RelaySettings of(Map<?, ?> file, Map<?, ?> bundled) {
        // Au moins 1 : avec 0 ou une valeur négative, la file vide lèverait une exception à chaque commande
        int limit = Math.max(1, number(value(file, bundled, "queue-limit"), 100));
        Set<String> console = roots(value(file, bundled, "allowed-console-commands"));
        if (!(value(file, bundled, "allowed-console-commands") instanceof List<?>)) {
            // Clé absente partout ou d'un autre type : le mode console suit allowed-commands, comme avant la 1.3
            console = Set.of(SAME_AS_ALLOWED);
        }
        return new RelaySettings(
            bool(value(file, bundled, "enable-queue"), true),
            limit,
            bool(value(file, bundled, "log-relayed"), true),
            roots(value(file, bundled, "allowed-commands")),
            console);
    }

    /** Le mode console suit allowed-commands (« * » dans allowed-console-commands). */
    public boolean consoleFollowsAllowed() {
        return consoleCommands.contains(SAME_AS_ALLOWED);
    }

    /**
     * La commande peut-elle être relayée dans ce mode ? allowed-commands vide = tout passe ; en mode console,
     * allowed-console-commands remplace allowed-commands sauf s'il vaut « * », et une liste vide refuse tout.
     */
    public boolean allows(String mode, String command) {
        String root = root(command);
        if (RelayProtocol.MODE_CONSOLE.equals(mode) && !consoleFollowsAllowed()) {
            return consoleCommands.contains(root);
        }
        return allowedCommands.isEmpty() || allowedCommands.contains(root);
    }

    /** Premier mot de la commande, en minuscules, sans « / » devant. */
    public static String root(String command) {
        String trimmed = command.strip();
        int start = 0;
        while (start < trimmed.length() && trimmed.charAt(start) == '/') {
            start++;
        }
        return trimmed.substring(start).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
    }

    private static Set<String> roots(Object value) {
        Set<String> roots = new HashSet<>();
        if (value instanceof List<?> list) {
            for (Object o : list) {
                if (o != null) {
                    String root = String.valueOf(o).strip();
                    roots.add(root.equals(SAME_AS_ALLOWED) ? root : root(root));
                }
            }
        }
        roots.remove("");
        return Set.copyOf(roots);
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
