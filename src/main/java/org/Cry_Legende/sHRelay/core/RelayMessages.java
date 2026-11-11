package org.Cry_Legende.sHRelay.core;

import java.util.Map;

/** Textes de messages.yml (codes &), avec les textes du jar pour une clé absente du fichier du serveur. */
public final class RelayMessages {

    private final Map<?, ?> file;
    private final Map<?, ?> bundled;

    public RelayMessages(Map<?, ?> file, Map<?, ?> bundled) {
        this.file = file;
        this.bundled = bundled;
    }

    /** Texte avec ses variables, par paires : get("syntax", "%command%", "proxycommand"). Vide si la clé n'existe pas. */
    public String get(String key, String... replacements) {
        Object value = file.get(key);
        if (value == null) {
            value = bundled.get(key);
        }
        String text = value == null ? "" : String.valueOf(value);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace(replacements[i], replacements[i + 1]);
        }
        return text;
    }
}
