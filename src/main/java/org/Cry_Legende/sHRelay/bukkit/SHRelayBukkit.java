package org.Cry_Legende.sHRelay.bukkit;

import org.Cry_Legende.sHRelay.core.RelayFiles;
import org.Cry_Legende.sHRelay.core.RelayMessages;
import org.Cry_Legende.sHRelay.core.RelayProtocol;
import org.Cry_Legende.sHRelay.core.RelaySettings;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cote serveur de jeu : expose les commandes de relais et pousse la trame vers
 * le proxy via la connexion d'un joueur.
 * <p>
 * Les alias de /proxycommand et /proxyplayer (/bungeecommand, /bungeeplayer...) sont conserves
 * pour ne rien casser dans les configs existantes.
 */
public final class SHRelayBukkit extends JavaPlugin implements Listener, TabExecutor {

    private static final String RELOAD_PERMISSION = "shrelay.admin.reload";
    private static final String STATUS_PERMISSION = "shrelay.admin.status";

    /**
     * Trames en attente quand aucun joueur n'est connecte pour les porter.
     */
    private final Deque<byte[]> queue = new ArrayDeque<>();
    private RelaySettings settings;
    private RelayMessages messages;

    @Override
    public void onEnable() {
        // Un fichier illisible n'empeche pas le demarrage : les valeurs du jar servent jusqu'au prochain reload
        try {
            settings = RelaySettings.of(RelayFiles.read(getDataFolder().toPath(), "config.yml", getLogger()::info, getLogger()::warning), RelayFiles.bundled("config.yml"));
        } catch (RelayFiles.ReadError e) {
            getLogger().severe(e.file() + " illisible, valeurs du jar utilisees : " + e.detail());
            settings = RelaySettings.of(Map.of(), RelayFiles.bundled("config.yml"));
        }
        try {
            messages = new RelayMessages(RelayFiles.read(getDataFolder().toPath(), "messages.yml", getLogger()::info, getLogger()::warning), RelayFiles.bundled("messages.yml"));
        } catch (RelayFiles.ReadError e) {
            getLogger().severe(e.file() + " illisible, textes du jar utilises : " + e.detail());
            messages = new RelayMessages(Map.of(), RelayFiles.bundled("messages.yml"));
        }

        getServer().getMessenger().registerOutgoingPluginChannel(this, RelayProtocol.CHANNEL);
        getServer().getPluginManager().registerEvents(this, this);

        for (String name : new String[]{"proxycommand", "proxyplayer", "shrelay"}) {
            var command = getCommand(name);
            if (command != null) {
                command.setExecutor(this);
                command.setTabCompleter(this);
            }
        }
        getLogger().info("SHRelay actif sur le canal " + RelayProtocol.CHANNEL
            + (settings.enableQueue() ? " (file d'attente activee)" : ""));
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
    }

    private void send(CommandSender to, String key, String... replacements) {
        String text = messages.get(key, replacements);
        if (!text.isEmpty()) {
            to.sendMessage(ChatColor.translateAlternateColorCodes('&', text));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("shrelay")) {
            return onAdminCommand(sender, args);
        }
        boolean asPlayer = command.getName().equalsIgnoreCase("proxyplayer");
        String permission = asPlayer ? "shrelay.player" : "shrelay.console";

        if (!sender.hasPermission(permission)) {
            send(sender, "no-permission");
            return true;
        }
        if (args.length == 0) {
            send(sender, "syntax", "%command%", command.getName().toLowerCase(Locale.ROOT));
            return true;
        }

        String proxyCommand = String.join(" ", args);
        if (proxyCommand.startsWith("/")) {
            proxyCommand = proxyCommand.substring(1);
        }

        boolean sent;
        if (asPlayer) {
            // Le proxy execute au nom du joueur qui porte le message : il faut
            // donc que ce soit ce joueur-la qui l'envoie.
            if (!(sender instanceof Player player)) {
                send(sender, "player-only");
                return true;
            }
            sent = dispatch(player, RelayProtocol.MODE_PLAYER, proxyCommand);
        } else {
            sent = dispatch(null, RelayProtocol.MODE_CONSOLE, proxyCommand);
        }
        if (!sent) {
            return true; // déjà signalé en console : on ne confirme pas une transmission qui n'a pas eu lieu
        }

        send(sender, "relayed", "%command%", proxyCommand);
        return true;
    }

    /** Les sous-commandes de /shrelay que l'expediteur a le droit d'utiliser. */
    private static List<String> allowed(CommandSender sender) {
        List<String> allowed = new ArrayList<>();
        if (sender.hasPermission(RELOAD_PERMISSION)) allowed.add("reload");
        if (sender.hasPermission(STATUS_PERMISSION)) allowed.add("status");
        return allowed;
    }

    private boolean onAdminCommand(CommandSender sender, String[] args) {
        List<String> allowed = allowed(sender);
        if (allowed.isEmpty()) {
            send(sender, "no-permission");
            return true;
        }
        String sub = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (!allowed.contains(sub)) {
            send(sender, "usage", "%subcommands%", String.join("|", allowed));
            return true;
        }
        if (sub.equals("reload")) {
            reloadFiles(sender);
        } else {
            send(sender, "status-paper", "%version%", getPluginMeta().getVersion(),
                "%queue%", messages.get(settings.enableQueue() ? "status-on" : "status-off"),
                "%size%", String.valueOf(queue.size()), "%limit%", String.valueOf(settings.queueLimit()),
                "%channel%", RelayProtocol.CHANNEL);
        }
        return true;
    }

    /**
     * Relit config.yml et messages.yml. Les deux fichiers sont lus avant tout remplacement : si l'un est illisible,
     * l'ancienne configuration reste active. La file en attente est conservee.
     */
    private void reloadFiles(CommandSender sender) {
        RelaySettings loaded;
        RelayMessages loadedMessages;
        try {
            loaded = RelaySettings.of(RelayFiles.read(getDataFolder().toPath(), "config.yml", getLogger()::info, getLogger()::warning), RelayFiles.bundled("config.yml"));
            loadedMessages = new RelayMessages(RelayFiles.read(getDataFolder().toPath(), "messages.yml", getLogger()::info, getLogger()::warning), RelayFiles.bundled("messages.yml"));
        } catch (RelayFiles.ReadError e) {
            getLogger().severe("Reload annule, " + e.file() + " illisible : " + e.detail());
            send(sender, "reload-error", "%file%", e.file(), "%error%", e.detail());
            return;
        }
        settings = loaded;
        messages = loadedMessages;
        // Une limite plus basse garde les commandes les plus recentes
        while (queue.size() > loaded.queueLimit()) {
            queue.removeFirst();
        }
        send(sender, "reloaded");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("shrelay") && args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            return allowed(sender).stream().filter(name -> name.startsWith(input)).toList();
        }
        return List.of();
    }

    /**
     * @return faux si la trame n'a pu être ni envoyée ni mise en file
     */
    private boolean dispatch(Player carrier, String mode, String proxyCommand) {
        byte[] payload = encode(mode, proxyCommand);
        if (payload == null) {
            return false;
        }

        Player sender = carrier;
        if (sender == null) {
            sender = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        }

        if (sender == null) {
            if (settings.enableQueue()) {
                if (queue.size() >= settings.queueLimit()) {
                    queue.removeFirst();
                    getLogger().warning("File de relais pleine, la plus ancienne commande est abandonnee.");
                }
                queue.addLast(payload);
                getLogger().info("Aucun joueur connecte : commande mise en file (" + queue.size() + ").");
            } else {
                getLogger().warning("Aucun joueur connecte, commande perdue : " + proxyCommand);
            }
            return true;
        }
        try {
            sender.sendPluginMessage(this, RelayProtocol.CHANNEL, payload);
        } catch (RuntimeException e) {
            // trame trop grande pour le canal de plugin : refus propre plutôt qu'une erreur interne pour l'émetteur
            getLogger().warning("Commande de relais non transmise (" + e.getMessage() + ") : " + proxyCommand);
            return false;
        }
        return true;
    }

    private byte[] encode(String mode, String proxyCommand) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeUTF(mode);
            out.writeUTF(proxyCommand);
        } catch (Exception e) {
            getLogger().severe("Impossible d'encoder la commande de relais : " + e.getMessage());
            return null;
        }
        return buffer.toByteArray();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (queue.isEmpty()) {
            return;
        }
        // Un tick de marge : le canal doit etre pret cote joueur.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            Player player = event.getPlayer();
            if (!player.isOnline()) {
                return;
            }
            int sent = 0;
            while (!queue.isEmpty()) {
                player.sendPluginMessage(this, RelayProtocol.CHANNEL, queue.removeFirst());
                sent++;
            }
            if (sent > 0) {
                getLogger().info(sent + " commande(s) en attente transmise(s) au proxy.");
            }
        }, 20L);
    }
}
