# KSP Object Examiner 1.0.1

A standalone, read-only diagnostic plugin for Microbot (minimum declared client
version 2.6.48). It uses the client's live native menu entries and loaded scene,
not the Microbot object cache or an external ID database.

## Usage

1. Set KSP Source Loader to the `dev` branch and refresh the source list.
2. Enable **KSP Object Examiner** in the client plugin list.
3. Right-click a scene object. The menu shows **KSP Inspect target ID: <number>**.
4. Click either inspection entry, or use normal **Examine**, to report the
   native menu target identifier and opcode(s), scene/world coordinates,
   other native object target IDs at that menu tile, and each actual loaded
   scene object at the tile with its raw ID, currently active definition ID,
   visible actions and match type (`raw`, `active`, `raw+active`, or `none`).

### Interpreting multiple IDs

A menu **target identifier** is not a menu **action opcode**. The action opcode
describes the operation (for instance 3 is the first object option; 1002 is
Examine). The target identifier tells the client which object the operation
refers to. The scene object's own ID can differ from its current active
definition when it has a state-dependent morph. Multiple objects can also
occupy the same tile. Neither possibility is assumed simply because two menu
identifiers have the same displayed name.

Illustrative example (not observed Christmas event data):
`menu target ID=12345 | actions=Open (GAME_OBJECT_FIRST_OPTION, opcode=3) | other menu targets at tile=12346: Examine (EXAMINE_OBJECT, opcode=1002) | scene objects: ground Decoration box [raw scene ID=12345, active definition ID=12346, menu match=raw, visible actions=Open]`.

Object options can expose identifiers even if the game offers no Examine.
Entries sharing identifier/tile/world-view are grouped. Different identifiers
at the same tile remain distinct and are cross-reported when using the
inspection menu. The custom menu entry performs no in-game action. Native
Examine is observed without consuming it. At most 20 extra entries are added,
respecting the menu-size limit.

World coordinates are for the menu tile and may be instance-local. If the scene
or definition is unavailable, the report states that explicitly without
inventing IDs. No NPC, inventory or widget identifiers are treated as object
IDs. No network requests or automated game actions occur.

## Validation

Compile with the Microbot client JAR on the classpath, targeting Java 11:

```sh
javac --release 11 -proc:none -cp "$MICROBOT_JAR" -d out \
  kspobjectexaminer/KspObjectExaminerPlugin.java \
  kspobjectexaminer/src/test/KspObjectExaminerPluginTest.java
java -cp "out:$MICROBOT_JAR" net.runelite.client.plugins.microbot.kspobjectexaminer.KspObjectExaminerPluginTest
```
