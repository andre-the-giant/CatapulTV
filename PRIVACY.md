# CatapulTV — Politique de confidentialité / Privacy policy

*Dernière mise à jour : 14 décembre 2026*

CatapulTV est un écran d'accueil personnel pour Android TV, utilisé sur une seule télévision privée.
Il n'est pas distribué au public.

## Données utilisées
- **Compte Google (YouTube)**, accès en lecture seule (`youtube.readonly`) : abonnements, playlists,
  vidéos aimées et vidéos tendance, uniquement pour les afficher sur l'écran d'accueil de la télévision.
- **Google Drive**, facultatif (`drive.file`) : si l'utilisateur active la sauvegarde, ses réglages (rangées, avec le
  nom des bibliothèques et serveurs Plex et des playlists YouTube choisis, applis choisies, ville de la météo, nom et
  identifiant de la télévision) sont enregistrés dans un dossier « CatapulTV » de son propre Drive.
  L'application ne peut voir aucun autre fichier.
- **Compte Plex** : bibliothèques et éléments des serveurs Plex de l'utilisateur, pour les afficher.
- **Météo** : prévisions publiques d'Environnement et Changement climatique Canada.
- **Touche Home** : un service d'accessibilité reçoit les touches de la télécommande et ne réagit qu'à Home. Il
  n'enregistre aucune touche, ne lit pas l'écran et n'envoie rien.

## Conservation et partage
- Les jetons de connexion sont stockés **uniquement sur la télévision**, dans le stockage privé de l'application.
- Les réglages sont stockés sur la télévision et, si la sauvegarde est activée, dans le Drive de l'utilisateur.
- Aucune donnée n'est envoyée à un serveur appartenant à CatapulTV (il n'en existe pas), ni vendue,
  ni partagée avec des tiers. Les seules requêtes vont directement aux services concernés
  (Google/YouTube, Plex, Environnement Canada).
- L'utilisation des données Google respecte la
  [politique des données utilisateur des services API de Google](https://developers.google.com/terms/api-services-user-data-policy),
  y compris les exigences d'utilisation limitée (Limited Use).

## Révocation
- Déconnexion depuis Réglages > Compte YouTube ou Sauvegarde et télés dans l'application, ou à tout moment sur
  https://myaccount.google.com/permissions.
- Désinstaller l'application efface toutes ses données de la télévision. Les réglages sauvegardés s'effacent en
  supprimant le dossier « CatapulTV » dans Google Drive.

---

*English summary:* CatapulTV is a personal Android TV home screen used on a single private TV. It reads the
user's YouTube data (read-only) and Plex libraries only to display them on that TV. Tokens stay on
the device. If the user turns on backup, home screen settings are saved in a "CatapulTV" folder in their own Google
Drive (`drive.file`: the app sees only files it created). No data is sent to any CatapulTV server, sold, or shared. Access can be revoked at
https://myaccount.google.com/permissions or by uninstalling the app.
