# TreesFall

A Fabric mod for Minecraft 26.3. Chop a log with an axe and the whole tree, from that log upward, topples over in the direction you're facing. You hear it creak and crash, and it drops its logs and leaf loot, including at least one sapling, where it lands.

## Requirements
- Minecraft 26.3, Fabric Loader 0.20.1+, Fabric API
- Optional: [ModMenu](https://modrinth.com/mod/modmenu) + [Cloth Config](https://modrinth.com/mod/cloth-config) for the in-game settings screen.
  Without them, edit `config/treesfall.json`.

The mod must be installed on the server (or in singleplayer). Clients need it too for the falling sound. The animation uses vanilla block display entities, so it shows on any client.

## How it works
- A tree must have at least 3 logs, counting from the chopped log upward, and naturally grown leaves. Log builds with placed leaves never fall.
- Before felling, your tool's durability is checked against the number of logs (1 durability per log by default, and by default 1 must be left over). If there isn't enough, you chop a single log as normal and get a warning.
- Sneak to chop a single log as normal.
- Fortune, Silk Touch and Unbreaking apply as usual.

## Building and testing
```
./gradlew build              # jar in build/libs/treesfall-1.0.0.jar
./gradlew runGameTest        # headless server tests
./gradlew runClientGameTest  # opens a client, screenshots a tree falling
```

## Credits
Falling-tree sound: "Big Tree Fall in Forest" by Kinoton, https://freesound.org/s/494071/, released under CC0 1.0 (public domain). Trimmed and converted to mono for positional audio.

## Releasing
Push a commit whose message is a version number, such as `v1.0.0`:
```
git commit --allow-empty -m "v1.0.0"
git push
```
GitHub Actions ([.github/workflows/release.yml](.github/workflows/release.yml)) builds the mod as version `1.0.0`, runs the game tests, and publishes a release named `v1.0.0` with tag `v1.0.0` and the jar attached. Other commit messages build nothing. Each version can only be released once.
