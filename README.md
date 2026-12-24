# VoidCrates

A standalone crates and keys plugin for Paper servers, developed by VOIDMC.

## Build
Requires Java 21+ and Maven:
```bash
mvn clean package
```
The output JAR is `target/VoidCrates-1.0.0.jar`.

## Initial commands
- `/create edit`
- `/create givecrate <name> <player> <amount>`
- `/create givekey <name> <player> <amount>`
- `/create giveallkeyall <name> <amount>`
- `/create giveallcrateall <name> <amount>`
- `/create setlocation <crate>`
- `/create addreward <crate> <weight>` (hold the reward item)
- `/create list`
- `/create reload`

Admin permission: `voidcrates.admin`
Player permission: `voidcrates.use`

This is the first development build. Review and test on a backup server before production use.
