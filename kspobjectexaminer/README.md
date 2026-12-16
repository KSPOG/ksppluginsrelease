# KSP Object Examiner 1.0.0

A standalone, read-only diagnostic plugin for Microbot (minimum declared client
version 2.6.48). It uses the client's live native menu entries, not the
Microbot object cache or an external ID database.

## Usage

1. Set KSP Source Loader to the `dev` branch and refresh the source list.
2. Enable **KSP Object Examiner** in the client plugin list.
3. Right-click a scene object. The menu shows **KSP Inspect ID: <number>**.
4. Click that entry, or use the normal **Examine** option, to print the object's
   raw ID, target name, scene coordinates, world coordinates (when resolvable),
   world-view ID and observed menu action(s) in local game chat and client logs.

For example, the log format is:
`[KSP Object Examiner] Example box | object ID=12345 | scene=(10,20), view=-1, world=(3210,3420,0) | actions=Open (GAME_OBJECT_FIRST_OPTION)`.
The example ID and coordinates are illustrative, not Christmas event data.

Object action entries (e.g. Open, Search, Use) can expose IDs even when the game
offers no Examine option. Multiple actions for the same ID/tile/world-view are
grouped; different IDs or tiles are not conflated. The custom menu entry does
not perform an in-game action. Native Examine is observed without consuming it.
There are at most 20 extra entries per menu, respecting the menu-size limit.

The raw identifier is the one exposed by the native object menu entry, which
may represent a transformed object. World coordinates are for the menu's scene
tile and may be instance-local. If the client omits the native entry or its ID,
this plugin cannot reconstruct it. NPC, inventory, and widget identifiers are
not treated as object IDs. No network requests or automated game actions occur.

## Validation

Compile with the Microbot client JAR on the classpath, targeting Java 11:

```sh
javac --release 11 -proc:none -cp "$MICROBOT_JAR" -d out \
  kspobjectexaminer/KspObjectExaminerPlugin.java \
  kspobjectexaminer/src/test/KspObjectExaminerPluginTest.java
java -cp "out:$MICROBOT_JAR" net.runelite.client.plugins.microbot.kspobjectexaminer.KspObjectExaminerPluginTest
```
