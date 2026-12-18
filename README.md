# MinecraftShop

A GUI-first player-to-player auction house for BloodLust SPM. The /ah marketplace is separate from any server shop or quick-sell plugin.

## Auction House
- /ah opens the player-to-player Auction House.
- Every normal Minecraft item can be listed; players list their own item stacks at a price they choose.
- Other players browse listings and buy the exact listed item.
- Buyers pay through Vault; the seller receives the sale amount through the server economy.
- Players can manage/cancel listings and claim returned items.
- Listings and returned-item mail are stored in SQLite.
- Listing expiry and per-player listing limits are configurable.

## Separate server shop
This plugin does not add or replace /sell, quick-sell, or server shop features. Keep your existing shop plugin for selling items such as dirt directly to the server. The Auction House is a separate player marketplace.

## Sidebar status
A separate scoreboard sidebar displays server name, configured server IP, online player count, your ping, and your total playtime.

Set status.server-ip and status.server-name in plugins/MinecraftShop/config.yml. Disable it with status.enabled: false.

## Requirements
- Paper 1.21.11 / Java 21
- Vault
- A Vault-compatible economy provider, such as EssentialsX Economy

## Build
mvn clean package

The shaded plugin JAR is generated in target/minecraft-shop-1.0.1.jar.

## Install
Install Vault and your economy provider, copy the plugin JAR into plugins/, then restart. Run /ah in-game.

Database: plugins/MinecraftShop/auction.db.
