# CafeLink

The plugin that lets Potato's Cafe talk to Hollow Client. It needs Paper 26.3 (or newer) and Java 25.

Put `CafeLink-1.0.1.jar` into the server's `plugins` folder and restart. That is all.

Players with Hollow see chapter cards, voices, everybody's candles, the goal, places on the map and films with a flying camera.
Everyone else gets the same story with normal titles, chat and a boss bar, so nobody has to install anything.

## Commands

You need to be op, or have `cafelink.admin`. Everything also works from the console, from command blocks and from other plugins.
Parts of a sentence are separated with `|`.

| Command | What happens |
| --- | --- |
| `/cafe chapter Chapter I \| A Quiet Evening \| One sentence` | The big card. The story is at this chapter from now on. |
| `/cafe say Ivy \| Is anybody there?` | Somebody speaks. If Ivy has candles, their colour and face come along. |
| `/cafe goal set Light the campfire \| First step \| Second step` | What to do next. `goal done 1` ticks a step, `goal place The campfire` shows how far it is, `goal clear` removes it. |
| `/cafe point add "The campfire" 10 70 -20 orange` | A marker in the world. `point remove The campfire` |
| `/cafe candles add Ivy yellow` | Ivy joins the story with three candles. Then `take`, `give`, `set` and `remove`. |
| `/cafe play example` | A film from `plugins/CafeLink/scenes/example.yml`. |
| `/cafe here` | Your place and view, ready to paste into a film. |
| `/cafe to <players> chapter …` | The same for some players only. Also `say` and `toast`. |
| `/cafe who`, `/cafe stop`, `/cafe reload` | Who has Hollow, end a film, read the files again. |
| `/candles` | For everyone: how many candles are left. |

## Films

The camera moves on the player's side. Nobody is teleported, so an anti-cheat has nothing to complain about. Players stand still while they watch, nobody can hurt them, and they can hold Space to skip.
Open `scenes/example.yml`, it explains every line.

## Rules

`not-allowed` in `config.yml` lists features of Hollow you do not want on the server, for example `freelook` or `bright`.
Hollow switches them off by itself and tells the player.

## Build it yourself

`gradle build`, with Java 25.
