# K16 Remote
Application Android expérimentale, 100 % infrarouge, pour le récepteur K16.
## Utilisation
Installer l'APK debug produit par GitHub Actions (onglet Actions, artefact k16-remote). Un téléphone avec émetteur IR est nécessaire.
Baisser le volume de l'amplificateur avant les essais. Choisir la fréquence, l'adresse NEC et la commande (hexadécimal), viser le K16, tester puis associer manuellement le code au bouton correspondant. Aucun code K16 n'est confirmé. NEC et 38 kHz sont des hypothèses. Le mode NEC étendu permet une adresse 16 bits. Les profils sont conservés localement. Pas de Bluetooth ni Internet.
## Compilation
JDK 17, Android SDK 35, Gradle 8.9 : gradle :app:assembleDebug.
## Limites
Prototype non testé sur matériel réel. Les deux modes de répétition et les touches de navigation sont à identifier expérimentalement. Aucun balayage automatique : chaque émission est déclenchée par l'utilisateur.
