package org.Cry_Legende.sHRelay.core;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Lecture stricte de config.yml et messages.yml, commune à Paper et à Velocity : un fichier illisible lève une
 * erreur au lieu de donner une configuration vide en silence. Le fichier manquant est créé depuis le jar, et chaque
 * option du jar absente du fichier du serveur y est ajoutée avec ses commentaires (voir {@link FusionYaml}).
 */
public final class RelayFiles {

    /** Fichier de configuration illisible. */
    public static final class ReadError extends Exception {
        private final String file;

        ReadError(String file, Throwable cause) {
            super(cause);
            this.file = file;
        }

        public String file() {
            return file;
        }

        /** Message de l'analyseur sur une seule ligne. */
        public String detail() {
            String text = getCause() == null || getCause().getMessage() == null ? String.valueOf(getCause()) : getCause().getMessage();
            text = text.replaceAll("\\s*\\R\\s*", " ").replace('&', '+').trim();
            return text.length() > 220 ? text.substring(0, 220) + "..." : text;
        }
    }

    private RelayFiles() {
    }

    /**
     * Le fichier du dossier du plugin (créé depuis le jar s'il manque), complété par les options nouvelles du jar.
     * {@code info} reçoit la liste des options ajoutées, {@code warning} la raison d'un ajout impossible.
     */
    public static Map<?, ?> read(Path dataFolder, String name, Consumer<String> info, Consumer<String> warning) throws ReadError {
        Path file = dataFolder.resolve(name);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(dataFolder);
                try (InputStream in = RelayFiles.class.getClassLoader().getResourceAsStream(name)) {
                    if (in != null) {
                        Files.copy(in, file);
                    }
                }
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
                text = text.substring(1);
            }
            Map<?, ?> loaded = asMap(new Yaml().load(FusionYaml.lecteur(text)));
            String jar = bundledText(name);
            if (jar == null) {
                return loaded;
            }
            FusionYaml.Resultat fusion = FusionYaml.completer(text, jar, List.of());
            if (fusion.erreur != null) {
                warning.accept(name + " : options nouvelles non ajoutées (" + fusion.erreur + "), leurs valeurs du jar s'appliquent.");
            } else if (!fusion.ajouts.isEmpty()) {
                try {
                    Files.writeString(file, fusion.texte, StandardCharsets.UTF_8,
                        StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
                    loaded = asMap(new Yaml().load(FusionYaml.lecteur(fusion.texte)));
                    info.accept(name + " : " + fusion.ajouts.size() + " option(s) ajoutée(s) : " + String.join(", ", fusion.ajouts));
                } catch (IOException e) {
                    warning.accept(name + " : écriture impossible (" + e.getMessage() + "), les valeurs du jar s'appliquent aux options nouvelles.");
                }
            }
            return loaded;
        } catch (IOException | RuntimeException e) {
            throw new ReadError(name, e);
        }
    }

    /** La copie du jar seule ; vide si elle est absente ou illisible. */
    public static Map<?, ?> bundled(String name) {
        try {
            String text = bundledText(name);
            return text == null ? Map.of() : asMap(new Yaml().load(FusionYaml.lecteur(text)));
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }

    /** Texte de la copie du jar, ou null si elle est absente. */
    private static String bundledText(String name) throws IOException {
        try (InputStream in = RelayFiles.class.getClassLoader().getResourceAsStream(name)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Map<?, ?> asMap(Object loaded) {
        return loaded instanceof Map<?, ?> map ? map : Map.of();
    }
}
