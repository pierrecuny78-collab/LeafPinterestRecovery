# LeafPinterestRecovery — intégration Leaf

## Rôle
Bibliothèque Pinterest spécialisée recevant depuis LeafRecovery des fiches de Pins, des liens et des médias explicitement partagés et accessibles.

## Fonctions cibles
- Import Android SEND / SEND_MULTIPLE (image, vidéo si autorisée, texte et lien).
- Prévisualisation de la fiche et conservation de l'URL canonique.
- Catégories et sous-catégories imbriquées, favoris, recherche et tri.
- Transfert bidirectionnel avec LeafRecovery via le contrat Leaf commun.
- Gestion robuste des URI, permissions temporaires et fichiers réellement fournis par la source.
- Recherche Pinterest officielle; résultats intégrés uniquement si l'accès API autorisé est disponible.
- LeafColour partagé, thème personnalisable et icône dédiée.

## Limites
Ne pas annoncer de téléchargement universel des Pins. Les fonctions API dépendent de l'accès développeur Pinterest, de l'authentification et des scopes accordés. En l'absence d'accès, conserver le lien et utiliser l'ouverture officielle.
