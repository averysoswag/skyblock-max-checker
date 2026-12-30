# SkyBlock Max Checklist (Fabric, Minecraft 26.2)

Hover a weapon, tool, armor or equipment piece in any inventory and press M (change it in Options > Controls).
Scroll with the mouse wheel. Press M or Esc to close.

## Build
Easiest (no heavy work on your computer): create a GitHub repository, upload everything in this folder
(including the hidden .github folder), open the Actions tab, wait for "build", download the "maxcheck" artifact.

Or locally with JDK 25:  bash ./gradlew build   (jar appears in build/libs/)

Put the jar and Fabric API for 26.2 in your mods folder.

Not yet compiled or tested in game. If the build fails, send the first error lines.
Enchant data: NotEnoughUpdates-REPO. Item data: Hypixel public API.
