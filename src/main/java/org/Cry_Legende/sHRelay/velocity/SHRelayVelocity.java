package org.Cry_Legende.sHRelay.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.Cry_Legende.sHRelay.core.RelayFiles;
import org.Cry_Legende.sHRelay.core.RelayMessages;
import org.Cry_Legende.sHRelay.core.RelayProtocol;
import org.Cry_Legende.sHRelay.core.RelaySettings;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cote proxy : recoit les trames de SHRelay et execute la commande, soit en
 * console, soit au nom du joueur qui a porte le message.
 */
@Plugin(
    id = "shrelay",
    name = "SHRelay",
    version = SHRelayVelocity.VERSION,
    description = "Relais de commandes des serveurs de jeu vers le proxy",
    authors = {"Cry_Legende"}
)
public final class SHRelayVelocity {

    static final String VERSION = "1.3.0";

    private static final String ADMIN_PERMISSION = "shrelay.admin";
    private static final String RELOAD_PERMISSION = "shrelay.admin.reload";
    private static final String STATUS_PERMISSION = "shrelay.admin.status";

    private static final MinecraftChannelIdentifier CHANNEL =
        MinecraftChannelIdentifier.create(RelayProtocol.NAMESPACE, RelayProtocol.NAME);

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataFolder;

    // Remplaces d'un bloc par un reload : les trames des serveurs de jeu sont traitees sur d'autres threads
    private volatile RelaySettings settings = RelaySettings.of(Map.of(), Map.of());
    private volatile RelayMessages messages = new RelayMessages(Map.of(), Map.of());

    @Inject
    public SHRelayVelocity(ProxyServer proxy, Logger logger, @DataDirectory Path dataFolder) {
        this.proxy = proxy;
        this.logger = logger;
        this.dataFolder = dataFolder;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        // Un fichier illisible n'empeche pas le demarrage : les valeurs du jar servent jusqu'au prochain reload
        try {
            settings = RelaySettings.of(RelayFiles.read(dataFolder, "config.yml", logger::info, logger::warn), RelayFiles.bundled("config.yml"));
        } catch (RelayFiles.ReadError e) {
            logger.error("{} illisible, valeurs du jar utilisees : {}", e.file(), e.detail());
            settings = RelaySettings.of(Map.of(), RelayFiles.bundled("config.yml"));
        }
        try {
            messages = new RelayMessages(RelayFiles.read(dataFolder, "messages.yml", logger::info, logger::warn), RelayFiles.bundled("messages.yml"));
        } catch (RelayFiles.ReadError e) {
            logger.error("{} illisible, textes du jar utilises : {}", e.file(), e.detail());
            messages = new RelayMessages(Map.of(), RelayFiles.bundled("messages.yml"));
        }
        proxy.getChannelRegistrar().register(CHANNEL);
        proxy.getCommandManager().register(
            proxy.getCommandManager().metaBuilder("shrelay").plugin(this).build(), new AdminCommand());
        logger.info("SHRelay ecoute sur {} ({}).", CHANNEL.getId(), allowedDescription(settings));
    }

    private static String allowedDescription(RelaySettings current) {
        String allowed = current.allowedCommands().isEmpty() ? "toutes commandes autorisees"
            : current.allowedCommands().size() + " commande(s) en liste blanche";
        String console = current.consoleFollowsAllowed() ? "mode console comme la liste blanche"
            : current.consoleCommands().isEmpty() ? "mode console refuse"
            : "mode console : " + current.consoleCommands().size() + " commande(s)";
        return allowed + ", " + console;
    }

    /** /shrelay : reload et status. */
    private final class AdminCommand implements SimpleCommand {

        /** Le noeud precis, ou son parent shrelay.admin (Velocity ne deduit pas les enfants du parent). */
        private boolean has(CommandSource source, String permission) {
            return source.hasPermission(permission) || source.hasPermission(ADMIN_PERMISSION);
        }

        private List<String> allowed(CommandSource source) {
            List<String> allowed = new ArrayList<>();
            if (has(source, RELOAD_PERMISSION)) allowed.add("reload");
            if (has(source, STATUS_PERMISSION)) allowed.add("status");
            return allowed;
        }

        private void send(CommandSource source, String key, String... replacements) {
            String text = messages.get(key, replacements);
            if (!text.isEmpty()) {
                source.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(text));
            }
        }

        @Override
        public void execute(Invocation invocation) {
            CommandSource source = invocation.source();
            List<String> allowed = allowed(source);
            if (allowed.isEmpty()) {
                send(source, "no-permission");
                return;
            }
            String[] args = invocation.arguments();
            String sub = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
            if (!allowed.contains(sub)) {
                send(source, "usage", "%subcommands%", String.join("|", allowed));
                return;
            }
            if (sub.equals("reload")) {
                reload(source);
            } else {
                RelaySettings current = settings;
                String allowedText = current.allowedCommands().isEmpty() ? messages.get("status-allowed-all")
                    : messages.get("status-allowed-list", "%count%", String.valueOf(current.allowedCommands().size()));
                send(source, "status-velocity", "%version%", VERSION, "%allowed%", allowedText,
                    "%log%", messages.get(current.logRelayed() ? "status-on" : "status-off"));
                String consoleText = current.consoleFollowsAllowed() ? messages.get("status-console-same")
                    : current.consoleCommands().isEmpty() ? messages.get("status-console-none")
                    : messages.get("status-console-list", "%count%", String.valueOf(current.consoleCommands().size()));
                send(source, "status-velocity-console", "%console%", consoleText);
            }
        }

        /**
         * Relit config.yml et messages.yml. Les deux fichiers sont lus avant tout remplacement : si l'un est illisible,
         * l'ancienne configuration reste active, liste blanche comprise.
         */
        private void reload(CommandSource source) {
            RelaySettings loaded;
            RelayMessages loadedMessages;
            try {
                loaded = RelaySettings.of(RelayFiles.read(dataFolder, "config.yml", logger::info, logger::warn), RelayFiles.bundled("config.yml"));
                loadedMessages = new RelayMessages(RelayFiles.read(dataFolder, "messages.yml", logger::info, logger::warn), RelayFiles.bundled("messages.yml"));
            } catch (RelayFiles.ReadError e) {
                logger.error("Reload annule, {} illisible : {}", e.file(), e.detail());
                send(source, "reload-error", "%file%", e.file(), "%error%", e.detail());
                return;
            }
            settings = loaded;
            messages = loadedMessages;
            logger.info("SHRelay recharge ({}).", allowedDescription(loaded));
            send(source, "reloaded");
        }

        @Override
        public List<String> suggest(Invocation invocation) {
            String[] args = invocation.arguments();
            if (args.length > 1) {
                return List.of();
            }
            String input = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            return allowed(invocation.source()).stream().filter(name -> name.startsWith(input)).toList();
        }

        @Override
        public boolean hasPermission(Invocation invocation) {
            return !allowed(invocation.source()).isEmpty();
        }
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) {
            return;
        }
        // Le message s'arrete ici : il ne doit jamais repartir vers un client.
        event.setResult(PluginMessageEvent.ForwardResult.handled());

        if (!(event.getSource() instanceof ServerConnection backend)) {
            return;
        }

        String mode;
        String command;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(event.getData()))) {
            mode = in.readUTF();
            command = in.readUTF();
        } catch (Exception e) {
            logger.warn("Trame SHRelay illisible depuis {}", backend.getServerInfo().getName(), e);
            return;
        }

        RelaySettings current = settings;
        String origin = backend.getServerInfo().getName();
        // Refus en dur, avant la liste blanche et quel que soit le mode. La commande n'est pas ecrite dans le journal : elle peut porter un code.
        if (targetsShwebauth(command)) {
            logger.warn("Commande shwebauth refusee depuis {} (joueur {})", origin, backend.getPlayer().getUsername());
            return;
        }
        if (!RelayProtocol.MODE_PLAYER.equals(mode) && !RelayProtocol.MODE_CONSOLE.equals(mode)) {
            logger.warn("Mode SHRelay inconnu \"{}\" depuis {}", mode, origin);
            return;
        }
        if (!current.allows(mode, command)) {
            logger.warn("Commande refusee (hors liste blanche, mode {}) depuis {} : {}",
                RelayProtocol.MODE_CONSOLE.equals(mode) ? "console" : "joueur", origin, command);
            return;
        }

        if (RelayProtocol.MODE_PLAYER.equals(mode)) {
            Player player = backend.getPlayer();
            if (current.logRelayed()) {
                logger.info("[{}] {} > {}", origin, player.getUsername(), command);
            }
            proxy.getCommandManager().executeAsync(player, command);
        } else {
            if (current.logRelayed()) {
                logger.info("[{}] console > {}", origin, command);
            }
            proxy.getCommandManager().executeAsync(proxy.getConsoleCommandSource(), command);
        }
    }

    /**
     * La racine "shwebauth" appartient au proxy : un serveur de jeu ne doit pas pouvoir la lancer au nom d'un joueur
     * ni en console. Insensible a la casse, avec ou sans "/", avec ou sans prefixe "namespace:".
     */
    private static boolean targetsShwebauth(String command) {
        int start = 0;
        while (start < command.length() && (command.charAt(start) == '/' || Character.isWhitespace(command.charAt(start)))) {
            start++;
        }
        int end = start;
        while (end < command.length() && !Character.isWhitespace(command.charAt(end))) {
            end++;
        }
        for (String part : command.substring(start, end).toLowerCase(Locale.ROOT).split(":")) {
            if (part.equals("shwebauth")) {
                return true;
            }
        }
        return false;
    }

}
