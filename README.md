# Pitchout

Plugin Paper 1.21.8 inspiré du mini-jeu Pitchout. Les joueurs attendent dans une zone de lobby, puis sont téléportés vers une arène dès que la partie démarre via la commande administrateur.

## Fonctionnalités
- Distribution automatique d'un kit Stick Knockback et Arc Punch.
- Gestion des vies (par défaut 3) : une vie est perdue en tombant dans le vide.
- Respawns sur des positions aléatoires parmi la liste configurée.
- Attribution d'une flèche toutes les 20 secondes pendant la partie.
- Annulation des dégâts (PvP et chute) et de la faim pour se concentrer sur les chutes dans le vide.
- Staff (`pitchout.admin`) non comptabilisé dans les parties et maintenu en mode spectateur.

## Commandes
- `/pitchout start` : démarre une partie si les joueurs sont prêts.
- `/pitchout stop` : arrête la partie en cours.
- `/pitchout setlobby` : définit le lobby à la position actuelle.
- `/pitchout addspawn` : ajoute un point de spawn d'arène à la position actuelle.
- `/pitchout clearspawns` : supprime tous les points de spawn d'arène.
- `/pitchout reload` : recharge la configuration.
- `/pitchout info` : affiche l'état actuel (joueurs en attente, spawns, etc.).

## Installation
1. Cloner le dépôt :
   ```powershell
   git clone https://github.com/Zeluck-github/pitchout.git
   ```
2. Compiler le plugin :
   ```powershell
   ./gradlew.bat build
   ```
3. Copier `build/libs/pitchout-1.0.jar` dans le dossier `plugins/` d'un serveur Paper 1.21.8.
4. Démarrer le serveur pour générer la configuration (`config.yml`), puis ajuster les coordonnées du lobby et des spawns si besoin.

## Configuration
- `lobby` : position du lobby (définie via la commande `setlobby`).
- `arena-spawns` : liste des positions de spawn d'arène (via `addspawn`).
- `lives` : nombre de vies par joueur.
- `arrow-interval-seconds` : délais entre la distribution d'une nouvelle flèche.
- `void-threshold` : altitude considérée comme vide (optionnel; sinon hauteur minimale du monde).

## Dépendances
- Serveur PaperMC 1.21.8.
- Java 17 ou supérieur.