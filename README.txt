VexbotUUEdition v1.1.7 - VexBot addon (Fabric 1.21.11)

BUILD: GitHub Actions (see .github/workflows/build.yml) or ./gradlew build -> VexbotUUEdition-1.1.7.jar
       Put in mods/ with VexBot 3.2.0 and Fabric API.

USE:   /vexbot null weapons
       /vexbot null weapons enderpearl_orbital <null true|false> <count> <team|none> <kit|none>
       (all args after enderpearl_orbital optional: defaults null=true, count=20, team=none, kit=none)
       Giving the rod spawns the whole army at your feet. Cast the rod, pull it in:
       every bot's real ender pearl launches into a big bowl 60 blocks above the pull point.


WITHER:  /vexbot null weapons witherskull_orbital <normal|strike>
  normal: 2750 blue wither skulls in a bowl 35 blocks above the pull point, 5 volleys, 30s apart
  strike: circular plate 20 blocks above the pull point, 8 dense layers per volley, 5 volleys, 8s apart
All rods have 1 durability left and break after one pull.

NULL (v1.1.7):
  /vexbot null config soldierkit <kit code>   kit for normal null soldiers (same codes as commanderkit/specialkit)
  /vexbot null config soldierkit clear        back to VexBot's default soldier kit
  /vexbot null config soldierkit              shows whether one is set
  Commander names now have a capital in the middle: ____A____ ... ____Z____ (and _________ stays).
