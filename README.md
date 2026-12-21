# Peaks Dressing Room 0.3.0

A client-only Fabric addon for Minecraft Java 26.4.1 and ViaFabricPlusPeaks. One addon JAR works with both the regular and Modrinth editions of Peaks. Builds and tests pass against Peaks 6.11.3, 6.12.1 and 6.12.4, Fabric Loader 0.20.1 and Java 25. It uses the existing Peaks Bedrock connection. No server mod is required.

[GitHub releases](https://github.com/Peaks2000/PeaksDressingRoom/releases) · [ViaFabricPlusPeaks 6.12.4](https://github.com/Peaks2000/ViaFabricPlusPeaks/releases/tag/6.12.4) · [Test results](VALIDATION.md) · [Pull requests](https://github.com/Peaks2000/PeaksDressingRoom/pulls)

## Use a character

1. Replace the older Peaks Dressing Room JAR in your instance's `mods` folder and restart Minecraft.
2. Open **Dressing Room** on the title screen, in the pause menu during a direct Bedrock connection, or in **ViaFabricPlus → Settings → Bedrock**. Link your Bedrock account if prompted.
3. **Looks** shows your five characters. Click one to edit it, or an empty card to make a new one. **Duplicate this character** copies it into an empty slot.
4. **Skin** names your character and picks a base skin from the pictures. It also holds the arm and cape settings, **My Bedrock items** and **Import a skin file**.
5. **Paint** has a brush, a colour fill, the palette and **Undo**. Left-click paints and right-click picks up a colour.
6. Drag the character to turn it and scroll to zoom. In Paint, drag beside the character to turn it.
7. **Equip** saves and wears the character. **Save** keeps it without wearing it. **Java skin** puts your Java skin back. The star marks what you are wearing.

## Bedrock Library

**My Bedrock items** opens the Bedrock Library, which reads the active outfit and owned cosmetics for the linked account. Use **Sync Library** to refresh them. **Current Bedrock look** opens a matching outfit when the wardrobe already has the appearance or a matching Minecraft base from the optional Bedrock Worlds cast definitions. **Owned cosmetics** lists available catalog names and categories. When a listing matches an imported or saved outfit, **Edit matching outfit** loads it into the current slot.

Bedrock account sync reads ownership and outfit references. The editor needs the actual appearance, with its model and textures, to edit or wear a cosmetic. To bring an outfit over, equip it in Bedrock Edition on another device and host a LAN world. Join through Peaks’ Bedrock LAN screen using the local guest route. The host must send the linked player’s complete skin. Change outfits on the host while connected, or rejoin with each equipped. Back in the Dressing Room, choose **Import a skin file → LAN looks** to see up to five appearances received during this session. Save the looks you want to keep in your local slots. Edits and equipped slots are stored on this computer.

The library resolves catalog names with Microsoft’s [PlayFab Get Items API](https://learn.microsoft.com/en-us/rest/api/playfab/economy/catalog/get-items?view=playfab-rest).

## Local packs and files

Choose **Import a skin file** to browse for a skin, or drag a supported file onto the editor. **Home**, **Game folder** and **Up** let you browse other folders.

* Use a `.mcpack` or `.zip` with `skins.json` and its PNGs. A custom model needs a supported `geometry.json` next to `skins.json`. Select one character if a pack includes several. Use unencrypted packs with self-contained model and texture files.
* Use a square 64, 128 or 256 px PNG for a classic skin. Choose **Slim** or **Wide** under **Skin**.
* Use `look-1.json` through `look-5.json` to import an individual Dressing Room backup or a previously saved offline outfit.

The editor renders supported 4D geometry. Animated textures play in **Skin** and pause in **Paint**. In first person, separate arm or hand geometry uses the outfit’s texture, with a standard Java hand as the fallback. A cape toggle is available when the look supplies a cape. Live updates use Bedrock’s PlayerSkin packet. The addon marks edited appearances as untrusted, and your Bedrock server decides which appearances it forwards to other players.

## ViaProxyPeaks

ViaProxyPeaks can forward remote appearances to ViaFabricPlusPeaks. **Import a skin file → LAN looks** can also pick up a forwarded look if the remote player UUID matches the linked Bedrock account. The proxy sends render data only. These looks lack the piece IDs used for account matching. Forwarding must be enabled on the proxy.

The proxy keeps your local Java skin. **Save & wear** takes effect on direct Bedrock connections.

## Storage and recovery

Existing 0.1.0 and 0.2.0 wardrobe files use the same format. If you are moving to a new instance, copy the entire `config/peaks-dressing-room` directory with the game closed.

Local files live under `config/peaks-dressing-room/<account-key>/` in your instance. Older signed-out outfits live under `config/peaks-dressing-room/offline/` and can be imported after you link an account. The addon reuses Peaks’ sign-in and stores no sign-in tokens. To back up the wardrobe, copy that folder while Minecraft is closed. An unreadable active file falls back to normal Peaks behaviour. Keep a backup before replacing an unreadable slot.

## Build

Use JDK 25 and Gradle 9.9.2. Download either VFPP JAR from the linked 6.12.4 release and run the following from the repository root.

```sh
gradle clean build -PpeaksJar="/path/to/ViaFabricPlusPeaks-6.12.4.jar"
```

For the Modrinth edition, use the path to `ViaFabricPlusPeaks-6.12.4-modrinth.1.jar` instead. The dependency JAR is a local build input. The standalone addon is written to `build/libs/`. See [NOTICE.md](NOTICE.md) and [LICENSE](LICENSE) for provenance and terms.

## Contributing

Open a pull request against `main` with a short description and your test results. Keep game files, account data and local skin packs out of commits.
