# DivineRelics v1.1.0 (Paper/Spigot 1.21.11+ / Java 21)

## Сборка
```bash
mvn clean package
```

## Команды
- `/relics menu` (или `/relics`) — интерактивное меню со всеми предметами: просмотр описаний для всех игроков и выдача по клику для админов (`relics.admin`).
- `/relics give <ник> <id> [кол-во]`
- `/relics reload` | `/relics list` | `/relics cooldown <ник> <reset|clear>`
- `/relics:main` | `/relics:secondary`

## Маппинг CustomModelData
- `divine_justice` (`NETHERITE_SPEAR`): `1001`
- `phoenix` / `abyss` / `thunder` / `frost` / `chronos` (`BOOK`): `2001`–`2005`
- `fist_of_fortitude` (`SHIELD`): `3000`–`3004` (0–4 зелёных камня, анимация блока локтем вбок)
- `magnetic_tnt_minecart` (`TNT_MINECART`): `4001`
- `chaos_tnt_minecart` (`TNT_MINECART`): `4002`
- `poison_cobweb` (`COBWEB`): `5001`
