# Pony Post

**Beta.** Toffee the pony and Thistle the donkey carry parcels between the players on your Minecraft server. They work for Java
and Bedrock players on the same server.

![Thistle and Toffee](cards/together.png)

| | |
|---|---|
| ![Toffee](cards/toffee.png) | ![Thistle](cards/thistle.png) |

## Sending a parcel

1. Type `/post` and they come trotting over.
2. Hold any item and tap one of them: **Toffee** for a small parcel (up to 9 stacks), **Thistle** for a big one (up to 27).
3. Choose who it's for.
4. Put in what you want to send and close the window. Off they go.

If your friend is playing, the two of them walk up and say there's a parcel. Your friend taps either one to take it, and you hear that it
arrived. If your friend is away, the parcel waits until they're back.

Good to know:

- There's only one Toffee and one Thistle, so they make one visit at a time. If they're busy, you're next in line.
- Changed your mind? Take everything out again before you close the window.
- If the server stops while you're packing, your things come back to you.
- They can't be hurt, ridden or fed. They do like being petted: tap with an empty hand.
- You can only send to someone who has played on the server before. If your server has a whitelist, they need to be on it too. The list
  shows up to 54 people.

## Installing

Made for Paper 26.3 and Geyser 2.12.2. Download these from the
[releases page](https://github.com/nufegiyq/pony-post/releases) and put them in your server folder:

| File | Goes in |
|---|---|
| `PonyPost.jar` | `plugins/` |
| `PonyPostBedrock.jar` | `plugins/Geyser-Spigot/extensions/` |
| `ponypost.mcpack` | `plugins/Geyser-Spigot/packs/` |

Restart the server. Java players are offered the look when they join, straight from the release. Anyone who says no sees a plain horse
and a plain donkey, and the post still works. If you don't have Bedrock players, you only need `PonyPost.jar`.

You don't need to download `ponypost-java.zip`. That's the file Java players get by themselves.

**Before you remove the plugin,** make sure nobody has a parcel waiting: type `/post list`. Waiting parcels are kept in
`plugins/PonyPost/parcels`, so include that folder in your backups.

## Commands

| Command | Who | What it does |
|---|---|---|
| `/post` | Everyone | Calls them, to send a parcel or collect one |
| `/post list` | Operators | Shows the parcels in the post room |
| `/post return CODE` | Operators | Sends a waiting parcel back to its sender. The code is in the list |
| `/ponies` | Operators | Brings them over, just to say hello |
| `/ponies stay`, `/ponies walk` | Operators | Makes them stand still, or lets them wander |
| `/ponies remove` | Operators | Sends them home |
| `/ponies pack` | Operators | Reads the settings again and checks the Java download address |

Permissions: `ponypost.use` for `/post` (everyone), `ponypost.admin` for `/ponies` (operators).

`plugins/PonyPost/post.log` lists every parcel: who sent it, who it was for and what was in it. Operators of the server can read it.

## What's been tested, and what hasn't

This is version 0.3.0, a beta. Try it on a test server first, and keep backups.

- **Tried by a real player:** meeting them in Java, and one parcel sent from Java and received on an iPhone.
- **Tested with pretend Java players:** sending and collecting, full pockets, leaving or dying halfway, someone who's away, and stopping
  or killing the server while a parcel was being packed, sent or handed over. Nothing was lost and nothing arrived twice.
- **Not tried yet:** sending a parcel from a Bedrock device, anything on Xbox or other consoles, and a busy server with many real players.
- **Known limit:** they need open ground near you. In a tight cave they'll ask you to try again somewhere else.

Something odd? Please open an issue.

## Building them yourself

Needs Python 3, Java 25, and a Paper server that has been started once with Geyser installed.

    bash build.sh /path/to/your/paper-server

| Folder or file | What it is |
|---|---|
| `plug/` | The Paper plugin: the post, the parcels, and the moving pieces Java players see |
| `ext/` | A small Geyser extension, so Bedrock players see their own bodies |
| `models/` | Both bodies: every box and all the paint |
| `export.py` | Turns the models into the Java and Bedrock packs |

If you change how they look, your `ponypost-java.zip` will be different, so host your own and set `java-pack-url`.

## Lookalikes

If you think one of them looks like someone's work, please open an issue here. I'll credit the artist and
reach out to ask their permission.

## Credits

Designed and playtested by nufegiyq, built with Claude Code.

## License

Free to use, change and share under the [MIT License](LICENSE), artwork included. Not affiliated with Mojang,
Microsoft, PaperMC or GeyserMC, whose work they run on.
