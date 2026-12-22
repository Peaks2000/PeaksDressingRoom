# Local verification of 0.5.0

Tested addon SHA-256 is `f097aba0821299852a0fa6c1a862d0354e4429d6cd3ad77caa23b16110b855cb`.

* All 25 tests passed against the regular and Modrinth editions of ViaFabricPlusPeaks 6.11.3, 6.12.1 and 6.12.4.
* A signed-out 26.4.1 test client checked paging through 30 slots at two window sizes, editing, duplicating, deleting, the saved and full-wardrobe messages, the off switch and keeping unsaved edits when a look arrived.
* Saving a look from a real Bedrock LAN world with a linked account was confirmed by hand.

# Local verification of 0.4.0

Tested addon SHA-256 is `92dfda4aa5c556b56248d2bb33498b8b8cc04cbc0947d8bf1398ca2059ab99f6`.

* All 23 tests passed against the regular and Modrinth editions of ViaFabricPlusPeaks 6.11.3, 6.12.1 and 6.12.4.
* A signed-out 26.4.1 test client showed the creator with sample entries and real store preview pictures, and saved them to disk. ViaFabricPlus's clear cache action emptied the saved previews.
* Syncing a real account, including names and categories for its owned items, was not tested.

# Local verification of 0.3.0

Tested addon SHA-256 is `fa1c6a32396f9fd6a80ca55d0ccd424dd028b52f9e94b90ab50c7b6259fec2f9`.

* All 19 tests passed in clean builds against the regular and Modrinth editions of ViaFabricPlusPeaks 6.11.3, 6.12.1 and 6.12.4. The six builds produced identical addon JARs.
* A signed-out 26.4.1 test client with ViaFabricPlusPeaks 6.12.4 opened the editor with a stand-in account link. Simulated clicks switched tabs and characters, picked a base skin, turned the model, painted, and saved and selected a character.
* Left and right clicks now use this Minecraft version's button numbers. Earlier releases treated a left click as a right click in the editor.
* A live Microsoft account, its Bedrock inventory, and sending a skin to a server were not tested for this release. The skin sending code last passed against a Bedrock server in 0.2.3.

# Local verification of 0.2.4

Tested addon SHA-256 is `715aa886b1f15dcb2654ec9dba56bbafc27d43c00d0af762cf48a9681ce29677`.

* All 19 tests passed against both editions of ViaFabricPlusPeaks 6.10.4, 6.11.3 and 6.12.1. Each build produced the same addon JAR.
* Fabric pre-launch loaded the Bedrock sign-in hooks with the delivered JAR on all six builds. The check exited before opening a game window or signing in.
* Live sign-in, inventory sync and the revised editor controls still need in-game verification.

# Local verification of 0.2.3

Tested addon SHA-256 is `4c62962093350364193357e4dc9a86eaa0a9bbebe7d2b064c3e9bf65cf90d275`.

* All 19 tests passed in clean builds against regular and Modrinth editions of ViaFabricPlusPeaks 6.10.4, 6.11.3 and 6.12.1. The six builds produced identical addon JARs.
* Muted Minecraft Java 26.4.1 clients verified the signed-out title entry, separate Appearance and Paint controls, and a sample owned cosmetic in Bedrock Library. An item with only catalog metadata could be selected in the list. The outfit action stayed disabled for that item.
* On a private Bedrock Dedicated Server 1.26.70.3, a client confirmed Dressing Room was above Disconnect. The other client received a custom 4D skin from Save & wear and the restored Java skin from Use My Java Skin in the same session.
* The account and ownership responses were fixtures. Live Microsoft sign-in and a real account’s inventory still need verification.

# Local verification of 0.2.2

Tested addon SHA-256 is `ac5e58fc671bb6b04b1d77c8a77d39750d50fa0bece5d9fbb39cece90a5ee786`.

* All 15 tests passed against the regular and Modrinth editions of ViaFabricPlusPeaks 6.10.4, 6.11.3 and 6.12.1. The six builds produced identical addon JARs.
* Two muted Minecraft Java 26.4.1 clients joined a private Bedrock Dedicated Server 1.26.70.3. The sending client opened Dressing Room from the title screen and the Bedrock pause menu. The observing client received the custom 4D skin after Save & wear and received the Java skin after Use My Java Skin, without either client reconnecting. This passed with 6.12.1 and 6.11.3 Modrinth Edition on the maintained route and with 6.12.1 Modrinth Edition on the isolated route.
* The Java skin check used Minecraft's bundled profile skin because the isolated clients were signed out. The earlier probe showed Bedrock rejecting a classic skin packet with a blank geometry field. The addon now sends the vanilla geometry already available in ViaBedrock for classic skins. Live updates use the [Bedrock PlayerSkin packet](https://mojang.github.io/bedrock-protocol-docs/1.26.70/packets/player-skin-packet/).
* Public server skin policies, Realms and Xbox friend sessions were outside this check. Both new buttons are registered by the addon.

# Local verification of 0.2.1

Tested addon SHA-256 is `adc1442c2adf29d359c7c6b037d296f5d956de38d12a8164f526edbeefd575a6`.

* Fabric Loader 0.20.1 rejected 0.2.0 with ViaFabricPlusPeaks 6.11.3 because the dependency ranges excluded that version. The manifest now accepts the regular and Modrinth builds of 6.11.3.
* All 15 tests passed against both editions of 6.11.3 and 6.12.1. The four builds produced identical addon JARs.
* A silent 26.4.1 client opened Dressing Room from Bedrock settings on all four builds. The same clients passed the synthetic first-person hand checks, including animated UVs and the vanilla fallback.

# Local verification of 0.2.0

Tested addon SHA-256 is `0be62505bf4d166b4f45e817891ec2c0cbadce4f9db0adb4f7b4f65d817e7bee`.

* All 15 tests passed in four clean builds against both editions of ViaFabricPlusPeaks 6.12.1 and 6.10.4. Each build produced the same addon JAR.
* On Minecraft 26.4.1 with Fabric Loader 0.20.1, a silent render probe invoked Minecraft's first-person hand submission with a synthetic 128×128 Bedrock skin. It reproduced the wrong Java texture coordinates with the addon absent. With the addon present, it checked the wrist-only left hand, the right-arm mesh and its cuff, the original Bedrock texture coordinates, and the correct shoulder placement on all four builds.
* The probe also verified animated-frame UVs, a standard Java fallback for skins with no separate arm or hand, and unchanged texture selection for a normal Java skin. The custom hand draw left the shared body model's pose untouched. No live accounts or public servers were used.

# Local verification of 0.2.0-beta.3

Tested addon SHA-256 is `1e14855e9bcb819d8e4a27df4b671d13a3c5bb9bf29ea217e558c29a6ab74f6e`.

* Fabric Loader 0.20.1 refused beta 2 on Minecraft 26.4.1 with the released VFPP 6.10.4-modrinth.1 JAR. Its version sorts below 6.10.4. The new metadata test reproduced that failure before the fix. Beta 3 accepts 6.10.4-modrinth.1 while retaining the Peaks requirement and the existing upper bound.
* All 15 tests passed in clean builds against regular and Modrinth editions of 6.10.4, 6.10.5-beta.1 and 6.10.5-beta.2. Each build produced the same addon JAR. The beta 2 and beta 3 runtime classes are byte-for-byte identical. Both fork preservation audits passed before and after.
* Disposable Minecraft clients with both editions of 6.10.4 and 6.10.5-beta.2 launched, opened the editor, imported a single-skin ZIP and a multi-skin MCPACK, saved and reloaded the selected look and preserved its custom geometry in Bedrock login data.
* With Modrinth 6.10.4-modrinth.1, a direct join to a local Bedrock Dedicated Server 1.26.70.3 registered the saved 6,654-polygon model, loaded terrain and allowed movement. No live account, LAN, proxy, Realms or second player was tested again for this metadata change.

# Local verification of 0.2.0-beta.2

Tested addon SHA-256 is `a6d4a7ed03939ca9c394b25eb7f1f2f7e193056fe0c5b1ae25d3a292666a687c`.

* Reproduced the earlier signed-out Import click. It changed only the editor status.
* All 14 JUnit tests passed against both VFPP builds. Both clean builds produced identical JARs. The preservation audit passed before and after this standalone UI change.
* Offline Minecraft 26.4.1 sessions with VFPP 6.10.4 and 6.10.5-beta.1 opened Import, returned from an empty linked-character view, handled a malformed archive, chose a custom skin from a nested two-entry .mcpack, copied, equipped and reloaded it, and opened a one-skin .zip. The login geometry matched the original. No sign-in or LAN join was used for file imports.
* With the saved pack skin and VFPP 6.10.5-beta.1, an isolated direct Bedrock 1.26.70.3 join loaded terrain, registered the 6,654-polygon model with its 128×128 texture, and allowed movement.
* No live account, second device, Realms or other player's view of the result was tested. LAN and proxy integration results below apply to beta 1. This update leaves those network hooks unchanged.

# Local verification of 0.2.0-beta.1

Tested addon SHA-256 is `d77f4fca1f4f5fa59eb24debc2963998304d69a3b7b90e424ec8c96a936a7af2`.

* Clean builds against ViaFabricPlusPeaks 6.10.4 and 6.10.5-beta.1 produced identical JARs. All 11 JUnit tests passed with both dependencies. The fork preservation audit passed before and after.
* Disposable Minecraft 26.4.1 instances opened the editor from Bedrock settings. The classic and 4D tests exercised paint, undo, repaint, copy, equip and reload and checked the edited pixel in the login data. A previous wardrobe file loaded without migration.
* An isolated Bedrock Dedicated Server 1.26.70.3 accepted direct joins with a 128×128 texture over an 8,832-polygon humanoid mesh on VFPP 6.10.4. LAN discovery on 6.10.5-beta.1 loaded a previously saved animated creator and registered a face layer.
* Through ViaProxyPeaks 6.10.5-beta.1 with skin forwarding enabled, VFPP 6.10.5-beta.1 registered both remote models, including the fragmented 4D mesh, while the local player kept a Java skin. All three network tests loaded terrain and verified player movement.
* Tests used synthetic players and isolated networking. Matching a real linked account over LAN or proxy, other players' views of edits, Xbox friends and Realms remain unverified. Account matching was tested with fixtures. No cloud saves were downloaded or modified.
