NoPortalLight 2.8.1 – Minecraft 26.3 / Fabric

Wijzigingen in 2.8.1
- HEX/RGB-kleuren voor EOL AAN worden via een aparte neutrale, geanimeerde textuurlaag weergegeven. Een ingevoerde kleur zoals #00FF00 hoort daardoor groen te blijven.
- Nieuwe knop “Normale portaal kleur”: zet EOL AAN terug op de originele, niet-getinte Minecraft-Netherportaaltextuur.
- EOL UIT blijft de originele, niet-getinte Minecraft-Netherportaaltextuur gebruiken.
- HEX-invoer en RGB-schuifregelaars blijven synchroon.
- De mobspawn- en serverlogica zijn ongewijzigd overgenomen uit de aangeleverde 2.8.0-broncode.

Bouwen
1. Pak de ZIP uit.
2. Open PowerShell in de projectmap.
3. Gebruik Java 25 en voer uit: .\gradlew.bat clean build
4. De JAR verschijnt in build\libs.

Let op: deze broncode is hier niet gecompileerd of in Minecraft getest. Controleer de build en test in een kopie van je wereld.
