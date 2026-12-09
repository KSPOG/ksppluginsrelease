# KSP logout breaks

The automation plugins expose **Break Handler** in their own configuration panel, using the shared opt-in settings:

| Setting | Default | Range |
| --- | --- | --- |
| Do Breaks | **Disabled** | On/off |
| Break After Min (min) | 45 | 5–300 |
| Break After Max (min) | 90 | 5–300 |
| Break Duration Min (min) | 5 | 1–180 |
| Break Duration Max (min) | 15 | 1–180 |

Settings are saved separately for each plugin. Previously saved `Do Breaks = true` settings remain enabled until explicitly turned off. Reversed minimum/maximum values are normalized. Play time stops counting while logged out or paused by another tool.

The shared controller pauses action loops, clears the walker target, waits for combat to end plus an 11-second grace period, and logs out. Active trade screens finish before the controller claims the pause. Break duration starts once logout is observed. Failed logout attempts retry every three seconds.

During the break, standalone AutoLogin is stopped. Afterward, LoginManager uses the active profile and the previous world, with a ten-second login retry interval. The controller handles the welcome-screen Play button and releases its pause only after the game scene is ready. Without an active profile, manual login can complete recovery. Disabling Do Breaks during a break ends the remaining wait and completes recovery. Stopping or hot-unloading the plugin cancels its timer and releases only a pause it acquired.

The break timer checks `Do Breaks` again immediately before claiming the global pause, and clears its pending deadline when disabled. It logs the owning config class on startup and the owner when a break begins, to identify unexpected logouts. The KSP break controller disables the separate Microbot Break Handler on ownership startup to avoid an independent timer triggering despite the KSP setting. The break timer does not claim a pause when its own plugin's automation is inactive (AIO Fighter's side panel may remain enabled while Start has not been pressed). While the Account Builder runtime owns the client, other KSP break timers do not count active time or start logout breaks. Account Builder also excludes logged-out or externally paused time from its next-break interval and schedules a fresh, positive interval if Do Breaks changes from disabled to enabled; disabling the option during a break cancels the remaining wait and permits login recovery. The active KSP logout break displays `- Breaking for: MM:SS` beside the client title and restores the original title afterward. KSP Auto Run is a movement utility and does **not** schedule logout breaks or display the Break Handler section.

Integrated plugins: GE Looter, Trade Receiver, Bone/Ash collector, F2P Processing Factory, AIO Fighter, Bones to Bananas, Bryophyta, Direct Fishing, F2P Gathering Profit, F2P High Alch Trader, Flesh Crawlers, Jewelry Crafter, Karamja Fishing, Kebab Buyer, Mad Cow, Mug Filler, Smart Smelter, Smart Superheat, Chopper, Auto Mining, and Bank Organizer. Bank Organizer schedules breaks only during a requested run. Account Builder retains its own runtime-gated scheduler but now also defaults Do Breaks to disabled; its login helper respects another plugin's break.

Boss Gear, Bond Goal, Disable Render, Robes of Ruin's guide, and Support are passive utilities, so they do not schedule account logouts.

Regression tests are stored as `.java.txt` under `.github/tests/breaks` so the production Source Loader does not compile Mockito dependencies. Copy the test to a temporary `.java` file, compile against the production classes, Microbot 2.6.29, Mockito 5.18.0, Byte Buddy 1.17.5 and Objenesis 3.3, then run it with Byte Buddy's agent enabled and the 21 integrated config class names as arguments. The test uses RuneLite's actual ConfigManager descriptor builder to verify each panel's section and inherited settings, and mocks game APIs to exercise break transitions without waiting for real minutes.
