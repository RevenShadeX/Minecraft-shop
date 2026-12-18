# MinecraftShop

A GUI-first player-to-player auction house for the Zenith SMP.

## Player features
- `/ah` opens the auction house.
- Browse active player listings and inspect item details.
- Buy another player's listing with a confirmation menu.
- List the full stack held in your main hand; set the price using clickable GUI controls.
- Manage and cancel your own listings.
- Claim returned items when a listing expires or is cancelled.
- SQLite persistence for listings and returned-item mail.
- Vault economy integration (EssentialsX Economy can provide the balance through Vault).

## Requirements
- Paper 26.3 / Java 25
- Vault
- A Vault-compatible economy provider, such as EssentialsX Economy

## Build
```bash
mvn clean package
```
The shaded plugin JAR is generated in `target/minecraft-shop-1.0.0.jar`.

## Install
Install Vault and EssentialsX Economy, copy the plugin JAR into `plugins/`, then restart. Run `/ah` in-game.

## Notes
Prices are server-economy currency. Listing limit, minimum/maximum price, and expiry are configurable in `config.yml`. Database file: `plugins/MinecraftShop/auction.db`.
