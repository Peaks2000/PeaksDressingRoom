# Peaks Dressing Room 0.2.2

A client-only Fabric addon for Minecraft Java 26.4.1 and ViaFabricPlusPeaks. One addon JAR works with both the regular and Modrinth editions of Peaks. Tested with Peaks 6.11.3 and 6.12.1, Fabric Loader 0.20.1 and Java 25. It uses the existing Peaks Bedrock connection. No server mod is required.

[GitHub releases](https://github.com/Peaks2000/PeaksDressingRoom/releases) · [ViaFabricPlusPeaks 6.12.1](https://github.com/Peaks2000/ViaFabricPlusPeaks/releases/tag/6.12.1) · [Test results](VALIDATION.md) · [Pull requests](https://github.com/Peaks2000/PeaksDressingRoom/pulls)

## Use a character

1. Replace any older Peaks Dressing Room JAR with the new one. Keep one edition of ViaFabricPlusPeaks beside it in the instance's `mods` folder. Both editions of 6.11.3 and 6.12.1 are supported. The previously supported 6.10.4 and 6.10.5 builds also work. Restart Minecraft.
2. Open **Dressing Room** on the title screen or in the pause menu during a direct Bedrock connection. You can also find it under **ViaFabricPlus → Settings → Bedrock**.
3. Select a numbered slot. Click **Import** to open Downloads, or drag a skin file onto the editor. Choose a character if your pack contains several. **Base skin** cycles the built-in characters.
4. Click **Turn** to switch to **Paint**. Pick a swatch or enter a six-digit RGB colour. Drag over the model to paint. Right-click to sample a colour. Click **Paint** to switch to **Replace**, then click a pixel to replace that colour throughout its texture. **Undo** reverses the last stroke or replacement. Click **Replace** to return to rotation. The arrow and zoom buttons work in all modes.
5. Rename your look and click **Save & wear**. The star marks the equipped slot. When connected directly to Bedrock 1.26.70, the addon sends the change to the server while you stay connected. Otherwise, the saved look is used on your next direct Bedrock join. **Save** only keeps the edits and **Copy** writes them to an empty slot.
6. Choose **Use My Java Skin** to clear the equipped slot and restore your Java profile skin. If the profile texture is unavailable, Peaks uses Minecraft’s bundled fallback.

## Local packs and files

You can import a skin pack while signed out and offline. Choose **Import** and select a file. Use the mouse wheel or page arrows to see more files. **Home**, **Game folder** and **Up** let you browse other directories. **Cancel** returns to your current edits.

* Use a .mcpack or .zip containing skins.json and the referenced PNG textures. A custom model needs a supported geometry.json next to skins.json. Pack contents stay inside the archive. The addon reads the selected texture and model. Encrypted content and extra pack scripts or controllers are unsupported.
* Use a square 64, 128 or 256 px PNG for a classic skin. Pick Slim or Wide in the editor.
* Use a Dressing Room look-1.json through look-5.json file to import a local backup. This reads the individual look without changing the source file.
* Imported looks open for editing. Choose **Save** or **Save & wear** to keep the result. A saved look works without the original pack.

## Bring over your Bedrock account's characters

Sign into the same Bedrock account in Peaks and in Bedrock Edition on a second device. The five numbered slots in this addon are local. Edits stay on this computer.

* **Account** reads the active outfit from Minecraft's Persona service. It matches piece IDs to a previously imported look or saved slot. If the Bedrock Worlds addon installed the default cast definitions, a matching unmodified default can also load as its Minecraft base skin. The service may return no active outfit. This lookup cannot download all your cloud slots or assemble missing Marketplace items.
* **Import → Bedrock** uses character data sent by Bedrock itself. Equip one of your saved characters on the other device and host a LAN world. Join through Peaks' dedicated Bedrock LAN screen using the local guest route. The host must report the linked account's player UUID and send the complete skin. Change outfits on the host while connected, or reconnect with each one equipped. Return to Dressing Room in the same Java session and choose **Import → Bedrock** to see the last five matching looks. Save each one in its own slot before quitting. A count of zero means no linked character has arrived in this session. Local files are still available.
* Peaks selects the visible geometry, including 4D meshes under standard humanoid names. Animations run in **Turn** mode and pause for painting and sampling. Painting edits texture pixels. It does not change ownership or equip new Marketplace clothing. Supported animated layers play through Peaks in-game. In first person, Peaks Dressing Room uses the custom arm or hand geometry and texture where the model supplies it. A model with no separate arm or hand uses a standard Java hand. The cape toggle requires a supplied cape.
* Servers and peers can restrict custom skins. Live updates use Bedrock’s PlayerSkin packet and the server decides what it forwards. The addon sends edited appearances as untrusted. Java multiplayer and the Bedrock account's cloud data are unchanged.

## ViaProxyPeaks

ViaProxyPeaks can forward remote appearances to ViaFabricPlusPeaks. **Import → Bedrock** can also pick up a forwarded look if the remote player UUID matches the linked Bedrock account. The proxy sends render data only. These looks lack the piece IDs needed by **Account**. Forwarding must be enabled on the proxy.

The proxy keeps your local Java skin. **Save & wear** takes effect on direct Bedrock connections.

## Storage and recovery

Existing 0.1.0 and 0.2.0 wardrobe files use the same format. If you are moving to a new instance, copy the entire `config/peaks-dressing-room` directory with the game closed.

Local files live under `config/peaks-dressing-room/<account-key>/` in your instance. Signed-out play uses a separate offline wardrobe. The addon uses Peaks' sign-in and stores no sign-in tokens. To back up the wardrobe, copy that folder while Minecraft is closed. An unreadable active file falls back to normal Peaks behaviour. Keep a backup before replacing an unreadable slot.

## Build

Use JDK 25 and Gradle 9.9.2. Download either VFPP JAR from the linked 6.12.1 release and run the following from the repository root.

```sh
gradle clean build -PpeaksJar="/path/to/ViaFabricPlusPeaks-6.12.1.jar"
```

For the Modrinth edition, use the path to `ViaFabricPlusPeaks-6.12.1-modrinth.1.jar` instead. The dependency JAR is a local build input. The standalone addon is written to `build/libs/`. See [NOTICE.md](NOTICE.md) and [LICENSE](LICENSE) for provenance and terms.

## Contributing

Open a pull request against `main` with a short description and your test results. Keep game files, account data and local skin packs out of commits.
