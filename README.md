# Apiary

A Fabric mod that makes harvesting honeycomb from bee nests and beehives faster and more rewarding.

Right-click a full nest or hive with shears and the honeycomb goes straight into your inventory. Anything that doesn't fit drops at your feet.

## Features

- Bonus honeycomb at night, double on a full moon, and extra during rain or snow
- A flower bonus when enough bee flowers are nearby, with a short Regeneration effect
- A small chance of a bonus honey bottle
- XP for each harvest, delivered as orbs so Mending works
- Sneak and right-click a hive with shears to see its honey level, expected yield, active bonuses, bees inside and nearby ready hives
- Campfires, rain and snow keep bees calm, matching vanilla
- Respects land claim and protection mods
- Configurable through `config/apiary.json`

## Configuration

`config/apiary.json` is created the first time the game starts. Restart the game after editing it.

| Option | Default | Description |
| --- | --- | --- |
| `baseHoneycomb` | 3 | Honeycomb per harvest |
| `nightBonus` | 1 | Extra honeycomb at night |
| `fullMoonMultiplier` | 2 | Multiplier for the base amount on a full moon |
| `rainBonus` | 1 | Extra honeycomb while it rains on the hive |
| `snowBonus` | 1 | Extra honeycomb while it snows on the hive |
| `flowerBonus` | 1 | Extra honeycomb when enough flowers are nearby |
| `flowersNeeded` | 3 | Flowers needed within 5 blocks for the flower bonus |
| `luckyHoneyBottleChance` | 1.0 | Percent chance of a bonus honey bottle |
| `giveXp` | true | Give XP for harvesting |
| `regenerationFromFlowers` | true | Give Regeneration with the flower bonus |
| `weatherCalmsBees` | true | Rain and snow keep bees calm |
| `particles` | full | `full`, `reduced` or `off` |

## Supported versions

| File | Minecraft | Java |
| --- | --- | --- |
| Universal | 1.21.8 to 1.21.11 | 21 |
| 26.1 | 26.1 to 26.1.2 | 25 |
| 26.2 | 26.2 | 25 |
| 26.3 | 26.3 | 25 |
| 26.4 | 26.4 and 26.4.1 | 25 |

Requires [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api).

## Building

The shared source lives in `apiary-universal`. Each `apiary-<version>` folder builds the mod for one Minecraft version.

```powershell
.\build-all.ps1
```

This copies the shared source into every version folder, applies the per-version changes, builds each one and puts the jars in `built-mods`.

To work on the mod, edit the files in `apiary-universal` and run `.\sync-sources.ps1` before building a single version. To remove all build output, run `.\clean-all.ps1`.

Building needs JDK 21 for the 1.21.x versions and JDK 25 for the 26.x versions.

## License

MIT. See [LICENSE](LICENSE).
