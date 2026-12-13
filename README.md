# KoolNetwork

KoolNetwork is a Velocity plugin that handles how authentication works on the KoolFreedom Minecraft server.

Upon player login, the plugin checks whether the player is a cracked, bedrock or premium account.
If cracked, the user must authenticate using `/register <password> <confirmPassword>` on first login, or `/login <password>` if already registered.
After that, their username will have a `+` put in front of their name to signify that they are a cracked user (someone that did not buy Minecraft).

Geyser/Floodgate handle the Bedrock authentication, but this plugin makes sure that they don't get flagged as a cracked user.

Premium players skip authentication entirely.
