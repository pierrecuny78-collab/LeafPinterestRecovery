# LeafPinterestRecovery

Bibliothèque Pinterest personnelle : épingles et tableaux reçus par le partage
Android, liens collés (épingle, tableau, profil, pin.it reconnus), images et
vidéos importées, JSON au format `leaf-pinterest-exchange` (compatible
LeafMeme/LeafGIF, dédoublonné). Classement par tableaux/catégories, favoris,
récents, aléatoire, recherche, étiquettes, corbeille restaurable, pack
d'exemple d'images/vidéos libres Wikimedia Commons.

Exports : bibliothèque complète, images en JSON pour LeafMeme, vidéos/GIF en
JSON pour LeafGIF, envoi vers LeafRecovery. Aucun scraping, aucun
téléchargement contourné, pas de synchronisation de compte Pinterest :
uniquement ce que l'utilisateur partage, colle, importe.
Données locales (format historique `db` conservé), originaux jamais modifiés.

Nouveautés 0.4.0 : filtres par type de lien (épingles/tableaux/profils/recherches/liens courts) et par source, profil/tableau affichés et dans le rapport, actions groupées, doublons exacts vers corbeille, auto-classement, tris taille/favoris/source, plusieurs liens collés d'un coup, import JSON multiple, export de la sélection affichée (toujours compatible LeafMeme/LeafGIF), pagination 40 (20 en mode calme), miniatures bornées, mode calme, barre basse redondante retirée. Routes licites uniquement : partage/liens/JSON, aucun scraping ni téléchargement. Format `db` inchangé.
