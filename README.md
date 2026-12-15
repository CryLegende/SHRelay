<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHRelay

*Relais de commandes des serveurs de jeu vers le proxy*

<img src="https://img.shields.io/badge/Paper%20%C2%B7%20Bungee%20%C2%B7%20Velocity-26.3-f2a900?style=for-the-badge" alt="Paper · Bungee · Velocity 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale%20%C2%B7%20Lobby%20%C2%B7%20Login%20%C2%B7%20Proxy-3aa655?style=for-the-badge" alt="SkyHand Opale · Lobby · Login · Proxy">

</div>

---

## Présentation

Relais de commandes des serveurs de jeu vers le proxy

Côté proxy, deux listes blanches règlent ce qui passe : `allowed-commands` (vide = tout) et `allowed-console-commands` pour le mode console (`"*"` = comme `allowed-commands`, `[]` = mode console refusé, sinon seules ses racines). Fermer le mode console empêche un serveur de jeu compromis (compte op volé, commande console injectée) de piloter la console du proxy ; le mode joueur ne donne que les droits proxy du joueur. Une commande refusée est écrite dans le journal du proxy avec son mode et son serveur d'origine.

Le proxy refuse toujours la racine `shwebauth` (sans tenir compte de la casse, avec ou sans `/`, avec ou sans préfixe `namespace:`), en console comme au nom d'un joueur, même si la liste blanche est vide.

Utilisé sur : **Opale · Lobby · Login · Proxy**.

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/proxycommand` | `/bungeecommand`, `/bungeec`, `/bungeee`, `/pcmd` | Execute une commande sur la console du proxy | `shrelay.console` |
| `/proxyplayer` | `/bungeeplayer`, `/bungeep`, `/pplayer` | Execute une commande sur le proxy en tant que joueur | `shrelay.player` |
| `/shrelay reload` | — | Recharge `config.yml` et `messages.yml` de la plateforme (Paper ou Velocity). Un fichier illisible annule le rechargement : l'ancienne configuration reste active et le fichier fautif est indiqué. La file d'attente en cours est conservée. | `shrelay.admin.reload` |
| `/shrelay status` | — | Côté Paper : file d'attente. Côté Velocity : liste blanche, règle du mode console et journal des commandes relayées. | `shrelay.admin.status` |

`/shrelay` existe sur les serveurs de jeu et sur le proxy ; `/proxycommand` et `/proxyplayer` seulement sur les serveurs de jeu. Sur Velocity les droits s'accordent avec le plugin de permissions du proxy : `shrelay.admin` ou le droit précis.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shrelay.console` | Relayer une commande vers la console du proxy | `op` |
| `shrelay.player` | Relayer une commande executee en son propre nom sur le proxy | `op` |
| `shrelay.admin` | Toute l'administration (parent de `shrelay.admin.reload` et `shrelay.admin.status`, ne donne ni `shrelay.console` ni `shrelay.player`) | `op` |
| `shrelay.admin.reload` | Recharger `config.yml` et `messages.yml` | `op` |
| `shrelay.admin.status` | Voir l'état du relais | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHRelay/
├── <a href="src/main/resources/config.yml">config.yml</a>     file d'attente (Paper), listes blanches et journal (Velocity)
└── <a href="src/main/resources/messages.yml">messages.yml</a>   textes des commandes
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
