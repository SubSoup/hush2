# Hush 2

![Hush 2](docs/hush2-social-preview.png)

A Fabric mod that controls your vibrator through Minecraft. The vibrator is
connected through [Intiface Central](https://intiface.com/central/), and
various in-game events trigger it: taking damage, mining, walking, fighting,
weather, dying and plenty more.

I made it for the Lovense Hush 2, but it should work with other vibrating
devices that Intiface supports. Unofficial: not affiliated with Lovense,
Buttplug.io or Intiface.

## Requirements

- Minecraft 26.4 with Fabric Loader
- [Fabric API](https://modrinth.com/mod/fabric-api)
- [Intiface Central](https://intiface.com/central/), with the server running
  and your device connected
- [Mod Menu](https://modrinth.com/mod/modmenu) (optional, needed to open the
  settings screen)

## Setup

1. Download the latest jar from the
   [Releases](../../releases) page and put it in your `mods` folder, with
   Fabric API.
2. Start Intiface Central, press **Start Server**, and connect your device.
3. Start Minecraft. When the mod finds your device, it gives a short test
   buzz. If you don't feel it, check that Intiface is running and the device
   is connected, and that Fabric API is in your mods folder.

## Settings

Open **Mods → Hush 2 → config**. Every effect has its own slider (0 = off,
100 = full power), plus a master slider and a fade time in seconds, which is
how long a pulse takes to die away. Settings are saved in
`config/hush2-settings.properties`.

## Safety

Use at your own risk. Start with low settings and work up, and keep your
device's own off switch within reach.

## Building it yourself

Download the project, then run `./gradlew build`. The jar ends up in
`build/libs/`.

## License

Hush 2 is released under CC0 (public domain). Feel free to learn from it and
use it in your own projects.