# MultiWorlds

Handy multi-world tool for builders and map makers. Made for Nukkit MOT.

**EN:** Create private build worlds, grant access, save/export maps - useful for builders and map makers.  
**UK:** Створюй окремі світи для білдів, видавай доступ, зберігай/експортуй карти - зручно будівельникам і мапмейкерам.  
**RU:** Создавай отдельные миры для билдов, выдавай доступ, сохраняй/экспортируй карты - удобно строителям и мапмейкерам.

Author: **YehrLB**

## Requirements

- Java 21
- Nukkit MOT

## Build

```bash
mvn -DskipTests package
```

Jar: `target/MultiWorlds-1.0.0.jar`  
(put `lib/Nukkit-MOT-SNAPSHOT.jar` locally for compile - not in the repo)

## Quick start

1. Drop jar into `plugins/`
2. `/mwcreate "my_build" flat` - new flat world for building
3. `/mwplayer add "Steve" "my_build"` - give access
4. `/mwsave "my_build"` - save + unload so you can copy `worlds/my_build`
5. `/mwgo "my_build"` - teleport

## Config

`plugins/MultiWorlds/config.yml`

```yaml
language: en   # en | uk | ru
```

World access lists: `plugins/MultiWorlds/worlds.yml` (auto-created).

In-game: `/mwlang uk`

## Commands

| Command | Who |
|---------|-----|
| `/mwcreate "name" flat\|default` | OP |
| `/mwdelete "name"` | OP |
| `/mwsave "name"` | OP |
| `/mwplayer add\|remove "player" "world"` | OP |
| `/mwlist` `/mwhelp` `/mwgo` | players |
| `/mwlang <en\|uk\|ru>` | OP |

## License

See [LICENSE](LICENSE) (EN / UK / RU).
