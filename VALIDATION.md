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
