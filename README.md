https://github.com/user-attachments/assets/a916ad5c-fd1d-4d15-851f-601ccb9fbd64

A simple treasure hunt plugin, you turn blocks into treasures and they run a command when a player clicks them. Each player can only find a treasure once, even on other servers using the same MySQL database.

It has these commands:
- `/treasure create <id> <command>`
- `/treasure delete <id>`
- `/treasure completed <id>`
- `/treasure list`
- `/treasure gui`

`%player%` in the command gets replaced with the player's name, and the `/treasure gui` command gives you a GUI to view and delete the treasures.

<sub>(for treasures near spawn set `spawn-protection=0` in server.properties, otherwise normal players can't click them)</sub>
