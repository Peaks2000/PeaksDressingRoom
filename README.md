# Peaks Dressing Room 0.2.4

A client-only Fabric addon for Minecraft Java 26.4.1 and ViaFabricPlusPeaks. One addon JAR works with both the regular and Modrinth editions of Peaks. Tested with Peaks 6.11.3 and 6.12.1, Fabric Loader 0.20.1 and Java 25. It uses the existing Peaks Bedrock connection. No server mod is required.

[GitHub releases](https://github.com/Peaks2000/PeaksDressingRoom/releases) · [ViaFabricPlusPeaks 6.12.1](https://github.com/Peaks2000/ViaFabricPlusPeaks/releases/tag/6.12.1) · [Test results](VALIDATION.md) · [Pull requests](https://github.com/Peaks2000/PeaksDressingRoom/pulls)

## Use a character

1. Replace the older Peaks Dressing Room JAR in your instance’s `mods` folder. Keep one edition of ViaFabricPlusPeaks beside it and restart Minecraft.
2. Open **Dressing Room** on the title screen, above **Disconnect** during a direct Bedrock connection, or in **ViaFabricPlus → Settings → Bedrock**. Choose **Link Bedrock Account** if prompted. Sign in with the Microsoft account you use on Bedrock.
3. Choose a numbered wardrobe slot. Use **Appearance** to name, rotate and zoom the outfit, choose a Minecraft base skin, or open **Bedrock Library** or **Import file**.
4. Open **Paint** and select **Brush** or **Replace color**. Pick a swatch or enter a six-digit RGB colour. Point at the model to see which body part, texture and pixel will change. Drag to paint or right-click to sample an existing colour. **Undo paint** reverses the last stroke or replacement.
5. Choose **Save only** to keep edits in the slot or **Save & wear** to use the outfit. The star marks the equipped slot. On a supported direct Bedrock connection, the addon sends the updated look while you stay connected. Otherwise, the saved look applies on your next direct Bedrock join. **Copy** makes a new outfit in an empty slot.
6. Choose **Use My Java Skin** to clear the equipped slot and restore your Java profile skin. If its texture is unavailable, Peaks uses Minecraft’s bundled fallback.

## Bedrock Library

**Bedrock Library** reads the active outfit and owned cosmetics for the linked account. Use **Sync Library** to refresh them. **Current Bedrock look** opens a matching outfit when the wardrobe already has the appearance or a matching Minecraft base from the optional Bedrock Worlds cast definitions. **Owned cosmetics** lists available catalog names and categories. When a listing matches an imported or saved outfit, **Edit matching outfit** loads it into the current slot.

Bedrock account sync reads ownership and outfit references. The editor needs the actual appearance, with its model and textures, to edit or wear a cosmetic. To bring an outfit over, equip it in Bedrock Edition on another device and host a LAN world. Join through Peaks’ Bedrock LAN screen using the local guest route. The host must send the linked player’s complete skin. Change outfits on the host while connected, or rejoin with each equipped. Back in the Dressing Room, choose **Import file → LAN looks** to see up to five appearances received during this session. Save the looks you want to keep in your local slots. Edits and equipped slots are stored on this computer.

The library resolves catalog names with Microsoft’s [PlayFab Get Items API](https://learn.microsoft.com/en-us/rest/api/playfab/economy/catalog/get-items?view=playfab-rest).

## Local packs and files

Choose **Import file** to browse for a skin, or drag a supported file onto the editor. **Home**, **Game folder** and **Up** let you browse other folders.

* Use a `.mcpack` or `.zip` with `skins.json` and its PNGs. A custom model needs a supported `geometry.json` next to `skins.json`. Select one character if a pack includes several. Use unencrypted packs with self-contained model and texture files.
* Use a square 64, 128 or 256 px PNG for a classic skin. Choose **Slim** or **Wide** under **Appearance**.
* Use `look-1.json` through `look-5.json` to import an individual Dressing Room backup or a previously saved offline outfit.

The editor renders supported 4D geometry. Animated textures play in **Appearance** and pause in **Paint**. In first person, separate arm or hand geometry uses the outfit’s texture, with a standard Java hand as the fallback. A cape toggle is available when the look supplies a cape. Live updates use Bedrock’s PlayerSkin packet. The addon marks edited appearances as untrusted, and your Bedrock server decides which appearances it forwards to other players.

## ViaProxyPeaks

ViaProxyPeaks can forward remote appearances to ViaFabricPlusPeaks. **Import file → LAN looks** can also pick up a forwarded look if the remote player UUID matches the linked Bedrock account. The proxy sends render data only. These looks lack the piece IDs used for account matching. Forwarding must be enabled on the proxy.

The proxy keeps your local Java skin. **Save & wear** takes effect on direct Bedrock connections.

## Storage and recovery

Existing 0.1.0 and 0.2.0 wardrobe files use the same format. If you are moving to a new instance, copy the entire `config/peaks-dressing-room` directory with the game closed.

Local files live under `config/peaks-dressing-room/<account-key>/` in your instance. Older signed-out outfits live under `config/peaks-dressing-room/offline/` and can be imported after you link an account. The addon reuses Peaks’ sign-in and stores no sign-in tokens. To back up the wardrobe, copy that folder while Minecraft is closed. An unreadable active file falls back to normal Peaks behaviour. Keep a backup before replacing an unreadable slot.

## Build

Use JDK 25 and Gradle 9.9.2. Download either VFPP JAR from the linked 6.12.1 release and run the following from the repository root.

```sh
gradle clean build -PpeaksJar="/path/to/ViaFabricPlusPeaks-6.12.1.jar"
```

For the Modrinth edition, use the path to `ViaFabricPlusPeaks-6.12.1-modrinth.1.jar` instead. The dependency JAR is a local build input. The standalone addon is written to `build/libs/`. See [NOTICE.md](NOTICE.md) and [LICENSE](LICENSE) for provenance and terms.

## Contributing

Open a pull request against `main` with a short description and your test results. Keep game files, account data and local skin packs out of commits.
