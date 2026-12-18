# Minecraft Shop

A player-to-player auction house plugin for the Zenith SMP.

## Core design

**GUI-first interaction:** players use clickable inventory menu buttons for browsing, buying, navigating, managing listings, and confirming/cancelling actions. Chat commands are entry points and administrative tools, not the primary player interface.

## Planned features

- Browse active player listings in an inventory GUI.
- Click a listing to inspect it, then click **Buy** and **Confirm**.
- Create listings from the item in a player's hand.
- Set listing prices through an in-game input interface.
- Manage and cancel personal listings through **My Listings**.
- Return expired or cancelled items safely.
- Persistent storage, transaction safety, and purchase history.
- Search, category filters, and pagination.
- Vault economy integration, configurable fees and expiry.
- Admin controls and configurable messages.

## Compatibility

Target server: Paper 26.3 (the Zenith SMP server).
Build: Maven, Java 25, Paper API 26.3.

## Build

```bash
mvn clean package
```

The plugin JAR will be generated in `target/`.

## Installation

1. Build the project.
2. Place the generated JAR in the server's `plugins` directory.
3. Ensure a Vault-compatible economy provider is installed and enabled.
4. Restart the server.

Configuration and exact economy-provider requirements will be documented as implementation is completed.
