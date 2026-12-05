# LeafRecovery / LeafPinterestRecovery — plan de livraison

## Décision produit : recherche dans les services, pas dans le stockage du téléphone
La recherche principale doit proposer des recherches externes sur Pinterest, YouTube et Instagram, ouvrir le service officiel (application si Android le choisit, sinon navigateur) avec la requête préremplie, puis permettre de partager le contenu choisi vers LeafRecovery ou l'application spécialisée.

La recherche locale reste un filtre de bibliothèque facultatif, clairement séparé. L'import depuis le stockage n'est qu'une fonction secondaire.

## Limites d'intégration à respecter
- Pinterest : utiliser les fonctions de partage/export et les API Pinterest autorisées avec authentification et permissions. Pas de scraping non autorisé.
- YouTube : recherche via YouTube Data API avec clé/projet autorisé si activé ; les vidéos peuvent être intégrées via lecteur officiel/iframe ou ouvertes dans YouTube. Une URL partagée ne donne pas droit au téléchargement du fichier vidéo. Ne pas contourner les protections ni extraire les flux.
- Instagram : utiliser les mécanismes de partage et les API Meta autorisées pour les comptes/contenus auxquels l'utilisateur a accès. Pas de scraping de contenus privés ni de téléchargement non autorisé. Les liens doivent être affichés avec aperçu et ouverture officielle.
- Les médias réellement reçus par ACTION_SEND/ACTION_SEND_MULTIPLE sont copiés localement seulement si l'application source transmet un URI média lisible. Sinon conserver lien, texte, source et date, avec action « Ouvrir dans l'application ».

## Priorités LeafRecovery
1. Écran Recherche externe (Pinterest / YouTube / Instagram) distinct de « Ma bibliothèque ».
2. Réception Android SEND et SEND_MULTIPLE robuste, extraction URL/titre/texte/URI et validation MIME.
3. Bibliothèque locale optionnelle avec aperçu, filtres, favoris, collections, corbeille.
4. Gestion des raccourcis Leaf (ajouter, renommer, classer, réordonner, supprimer le raccourci sans désinstaller l'APK).
5. Transfert avec contrat commun versionné (source, mediaUri/fichier, URL, titre, description, date, catégorie, MIME).
6. Couleurs LeafColour communes et thèmes.

## Priorités LeafPinterestRecovery
1. Recherche Pinterest externe et ouverture officielle.
2. Réception des médias transmis par Pinterest ou par LeafRecovery.
3. Bibliothèque en grille, aperçu image/vidéo, catégories imbriquées, déplacer/renommer/supprimer.
4. Sauvegarde JSON + archive ZIP et restauration.
5. Détection doublons, favoris, tags, historique et corbeille.

## Contrôles de qualité obligatoires
- Compilation debug et release.
- Tests unitaires de sérialisation/import et de catégories.
- Test ACTION_SEND texte, image, vidéo ; SEND_MULTIPLE.
- Test sans application source installée.
- Test URI révoqué, fichier volumineux, nom accentué, redémarrage.
- Vérification des artefacts et SHA-256.
- Ne pas déclarer une fonction terminée si seul le bouton est présent.
