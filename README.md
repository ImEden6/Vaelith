# Vaelith

Two dead cities lie deep under the Overworld, the Dominion and the Celestial Kingdom. You can find them, fight for them one quarter at a time, and bring them back until people live there again. For Minecraft 1.20.1, on Forge and Fabric.

![The Dominion, a walled city in a cavern](.github/images/dominion.png)

The pictures here were taken with the Complementary Reimagined shaders.

## Finding a city

Every world has one of each, both in the Overworld. The Dominion is roughly 750 to 1,550 blocks from 0, 0 and the Celestial Kingdom roughly 1,800 to 2,800. Each fills a cavern about 200 blocks wide.

On the surface above, a ruin marks the way in. It's a fallen gatehouse for the Dominion and a cracked observatory for the Celestial Kingdom, on land, on a shore or standing in the sea. A spiral stair inside goes all the way down to the city. Now and then the ground is too steep for a ruin, and then you have to dig.

![The Dominion's fallen gatehouse](.github/images/gatehouse.png)

![The Celestial Kingdom's cracked observatory](.github/images/observatory.png)

There are three ways to get there:

- **Depth Astrolabe.** Use it and it points at the nearest city or catacomb you haven't been in yet, and tells you roughly how far it is. Each answer costs an amethyst shard or a gold ingot. For a city it leads you to the ruin. You can find one in catacomb treasuries, about one chest in four, and there's always one in the Dominion's archive.
- **Charts.** Once people live in a city, one of them sells a chart to the other city.
- **`/locate`.** With cheats on, `/locate structure vaelith:dominion_kingdom` or `vaelith:celestial_kingdom`.

A chart and `/locate` both give you the middle of the city. The ruin is off to one side, usually 100 to 150 blocks away.

Smaller ruins are buried all over the Overworld too: catacombs, shrines, burial chambers, sealed vaults and outposts. Some have a gate you can't break. If the seal on it wants a key, Bronze Sentinels always drop one. If it wants lamps, light every cold brazier around it. Flint and steel will do.

## Bringing it back

A dead city is dark, and monsters spawn in it. The Dominion has four quarters around its palace, the Celestial Kingdom has three and a citadel. Each quarter has an Oath Altar, and so do the palace and the citadel.

1. Use a quarter's altar. Its guardian wakes up, and you have to fight it.
2. Kill it and it drops a relic. Use the relic on the altar. The quarter's lamps come back on and its sealed gates open.
3. Do the same in the other quarters, in any order. The altar in the palace or citadel stays sealed until they're all awake.
4. Win that last one and the whole city wakes up.

You can also keep a guardian. Craft an Oath Seal Key from a gold ingot, Ancient Metal Bricks and an iron ingot, in a column from top to bottom. Use the key on the altar first, get the guardian down to a quarter of its health, then use the key on it. That wakes the quarter without a relic, and the guardian stays by its altar and goes after monsters that come close.

Chests in a city can also hold a keepsake of the quarter they're in, like a Bell Shard or a Hearth Token. Hold one in your other hand when you use the astrolabe and it points at that quarter's altar. It uses up the keepsake.

Monsters keep spawning in the city until the last altar is done. After that they stop, and the spawners in its buildings are gone. Anything already inside stays until you deal with it, and an Enderman can still teleport in.

![A street in the dead Dominion](.github/images/dead_street.png)

![The same street, rebuilt](.github/images/rebuilt_street.png)

## Living there

When a city wakes up, people move back in. The Dominion gets up to 25 and the Celestial Kingdom up to 19, depending on how many homes there are. They have names, homes and jobs. They walk to work, meet up in the evening and go to bed. The Dominion is up by day, except for the lamp-keepers, who go round at night and relight the braziers. Most of the Celestial Kingdom sleeps until dusk.

Gold is the money. Traders sell wherever they are, as long as they're awake, and restock every day.

- In the Dominion you can buy food, candles, building blocks, books and a Depth Astrolabe.
- In the Celestial Kingdom you can buy pale stone, leaded glass, plants, books and a spyglass.

They can die. If somebody does, someone new moves into the same home three days later.

![The Dominion's market with people around](.github/images/market.png)

### Rebuilding

The city is still worn and broken at that point. People will fix it if you bring them material. In the Dominion the stonecutter at the market takes it. In the Celestial Kingdom it's the mason at night and the glassblower by day.

It's the top row on their trade screen, and one trade is one load. A load is 32 polished deepslate in the Dominion or 32 polished diorite in the Celestial Kingdom, plus a few of something else that depends on the quarter, like glass or copper. You get some gold nuggets for each. The title of the screen says how many loads that quarter needs, and so does its altar.

They start with the quarter that needs the fewest loads and leave the palace or citadel for last. Walls get cleaned, holes in the houses get closed and new lanterns go up. If the city has enough people, a few of them stand at the wall with hammers. They only swap worn blocks and hang things where there's room, so they won't pull down what you've built.

Each finished quarter adds something to the shop, like banners, reliefs or braziers. Finish the whole city and you can buy its armour trim. The Dominion's trim is also in the palace treasury, but the Celestial one is only sold.

## Works with

None of these are required, except Reactive Music on Forge. Quark is Forge only, the rest have a version for both loaders.

- [Reactive Music](https://modrinth.com/mod/reactive-music) plays the music of a city once you've brought it back. Your own song pack keeps working everywhere else.
- [Beastwright](https://github.com/ImEden6/Beastwright), my boss mod. Its bosses take over from the guardians, so you go and beat them in their own lairs and carry the relics back. A keepsake in your other hand points the astrolabe at the right lair. The Oath Seal Key works on the dragon, the medusa and the orbweaver.
- Farmer's Delight (Refabricated on Fabric), Crate Delight, Croptopia and Crate Delight: Croptopia. Crates turn up on the Dominion's food stalls. With Farmer's Delight or Croptopia the provisioner also trades some of their food, and old chests can hold their seeds.
- Create, Quark, Supplementaries, Macaw's Furniture and Macaw's Lights and Lamps. People bring one to three blocks from these along when they move in. Quark also has its own polished tuff and tuff slabs. With it installed the crafting table makes Quark's, and mine come from the stonecutter.
- Macaw's Roofs. There's a data pack in the mod that puts its shingles on the Dominion's houses. It's off by default, because those roofs vanish if you ever remove Macaw's Roofs. Turn on "Macaw's Roofs for Vaelith" under Data Packs when you create the world. On a server, set `initial-enabled-packs` to `vanilla,mod:vaelith,mod/vaelith:resourcepacks/macaws_roofs` first, or to `vanilla,fabric,vaelith:macaws_roofs` on Fabric. Keep that order, or the pack does nothing.
- Vanilla Backport. New Dominion cities use its tuff blocks instead of mine when it's installed. A city that already stands keeps the blocks it was built with. If you take the mod out again, the cities built with it have holes where those blocks were.
- Sodium and Iris on Fabric, Embeddium and Oculus on Forge. With Complementary Reimagined the water in the Celestial Kingdom is dark instead of cyan. The shader's lamplight has little blue in it, and you see the dark lake floor through its water.

Homes get those blocks when people move in, so adding a mod later doesn't change a home that's already furnished.

## Changing things

There's no config file. The numbers are in JSON, so a datapack can change them:

| What | Where |
|---|---|
| How far out each city is, in chunks | `data/vaelith/worldgen/structure_set/dominion_kingdom.json` and `celestial_kingdom.json` |
| How common the smaller ruins are | `catacomb.json` and `shrine.json` in the same folder |
| What traders buy and sell | `data/vaelith/vaelith/folk_trades/` |
| What a load is, what it pays and what goes on sale after | `data/vaelith/vaelith/commissions/` |
| How many households move in, their daily hours, how long a home stays empty, how many loads a building takes | `data/vaelith/vaelith/kingdom_folk/` |
| What the astrolabe runs on | the item tag `vaelith:astrolabe_fuel` |
| Chests | `data/vaelith/loot_table/chests/` |

Set the distances before you make the world.

Operators also have `/vaelith kingdom`, for the city you're standing in. `status` shows how far along it is, `revive all` brings it back without the fights, and `mend 5` hands in five loads for free once people live there.

## Requirements

- Minecraft 1.20.1
- Forge 47.4.0 or newer, with [Reactive Music](https://modrinth.com/mod/reactive-music) 1.3.5 or newer on the client
- or Fabric Loader 0.20.1 or newer with [Fabric API](https://modrinth.com/mod/fabric-api). Reactive Music is optional here, but there's no city music without it

On a server, both the server and the players need Vaelith. The server doesn't need Reactive Music.

Cities only generate in new chunks. If you add Vaelith to an old world and the spot a city would be in has already been explored, that city won't be there.

## Building

You need Java 17. `./gradlew build` puts the jars in `forge/build/libs` and `fabric/build/libs`.

## Credits

The music is by [Scott Buckley](https://www.scottbuckley.com.au), under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/): Descent, Memories Of Stone, Aurora and Stars In Her Skies. The full credits are in [`CREDITS.txt`](common/src/main/resources/assets/vaelith/music/CREDITS.txt).

## License

Code is MIT. Textures, models, structures and the rest of the art are All Rights Reserved, except the music. See `LICENSE`.
