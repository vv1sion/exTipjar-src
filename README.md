<p align="center"><img src="assets/logo.png" alt="exTipjar" width="160"></p>

# exTipjar

A lightweight, crash-safe donation jar plugin for Paper servers, backed by Vault. Players
place a Tip Jar, others donate to it through a GUI, and the owner collects the balance.

## Requirements

- Java 21
- Paper or Folia 1.21.x - 26.3
- Vault + an economy plugin

## Commands

| Command | Permission | Description |
|---|---|---|
| `/tipjar` | `tipjar.admin` | Opens a GUI listing all subcommands |
| `/tipjar give <player> [amount]` | `tipjar.admin` | Gives a player Tip Jar item(s) |
| `/tipjar list [player]` | `tipjar.admin` | Lists a player's jars |
| `/tipjar tp <player> <id>` | `tipjar.admin` | Teleports to a player's jar by its list index |
| `/tipjar cleanup` | `tipjar.admin` | Removes orphaned holograms in loaded chunks |
| `/tipjar reload` | `tipjar.admin` | Reloads `config.yml` and `language.yml` |
| `/tipjar admin` | `tipjar.admin` | Toggles admin mode, letting you manage any jar via right-click |
| `/tipjar server` | `tipjar.admin` | Creates a jar owned by a "Server" identity at the block you're looking at |
| `/tipjar migrate <source>` | `tipjar.migrate` | Imports Tip Jars from a legacy plugin's database (currently `tipme`) |

Alias: `/etj`.

Missing keys in `config.yml` / `language.yml` are added automatically on startup and on
`/tipjar reload` (a `.bak` backup is kept); your own values are never overwritten.

## Permissions

| Node | Default | Effect |
|---|---|---|
| `tipjar.place` | `true` | Place a Tip Jar |
| `tipjar.donate` | `true` | Donate to other players' jars |
| `tipjar.admin` | `op` | All subcommands except migrate, admin mode, breaking others' jars |
| `tipjar.migrate` | `false` | Migrate subcommand, granted explicitly |

## Metrics

exTipjar reports anonymous usage statistics through [bStats](https://bstats.org/plugin/bukkit/exTipjar/33880). Opt out in `plugins/bStats/config.yml`.
