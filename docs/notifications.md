# Notifications personnelles

## Architecture

Le package `ma.s7hab.backend.notifications` regroupe l’entité, le repository Spring Data, le service, le contrôleur REST et les DTO. Les modules métier publient des événements typés (`MessageSentEvent`, `VerificationApprovedEvent`, `VerificationRejectedEvent`, `ReviewApprovedEvent`, `ExpenseCreatedEvent`, `ExpenseSettlementEvent`, `ListingFavoritedEvent`) dans leur transaction. Chaque événement transporte des identifiants et le listener centralise le texte ainsi que la cible. Le listener Spring reçoit l’événement après validation et le service enregistre la notification dans une transaction distincte. Une transaction métier annulée ne produit aucune notification.

Les notifications sont persistées en base. Si leur écriture échoue après la validation métier, le listener journalise l’erreur. Une reprise durable avec une boîte d’envoi transactionnelle reste à mettre en place si une garantie de livraison devient nécessaire.

## Données

La migration `V13__notifications.sql` crée une table avec UUID, destinataire référencé vers `users`, type, titre, message, état lu, cible interne et date UTC. Deux index couvrent les listes triées par date et le compteur par état. Les listes utilisent la date décroissante et l’UUID comme départage stable.

| Type | Déclencheur |
| --- | --- |
| `MESSAGE_RECEIVED` | Nouveau message envoyé. Le destinataire est l’autre participant. |
| `VERIFICATION_APPROVED`, `VERIFICATION_REJECTED` | Décision administrative. Le destinataire est le titulaire du justificatif. |
| `NEW_REVIEW` | Publication d’un avis par la modération. Le destinataire est la personne évaluée. |
| `NEW_EXPENSE` | Création d’une dépense. Chaque participant concerné par une part positive reçoit une notification, à l’exception du payeur. |
| `EXPENSE_SETTLEMENT` | Remboursement enregistré. Le destinataire est la personne remboursée. |
| `LISTING_FAVORITED` | Nouvel ajout aux favoris. Le propriétaire reçoit une notification, sauf s’il a lui-même ajouté l’annonce. |
| `VISIT_REQUEST` | Type réservé. Le module de demandes de visite reste à intégrer. |

## API et sécurité

Toutes les routes exigent un jeton Bearer. Le sujet du JWT détermine le destinataire des opérations. Une notification absente ou appartenant à un autre compte renvoie `404`. Les réponses portent l’en-tête `Cache-Control: no-store`.

| Méthode et route | Résultat |
| --- | --- |
| `GET /api/v1/notifications?page=0&size=20` | `200` avec `items`, `page`, `size`, `totalElements` et `totalPages`. Taille maximale de 100. |
| `GET /api/v1/notifications/unread-count` | `200` avec le compteur. |
| `PATCH /api/v1/notifications/{id}/read` | `200` avec la notification mise à jour. |
| `PATCH /api/v1/notifications/read-all` | `204`. |
| `DELETE /api/v1/notifications/{id}` | `204`. |
| `DELETE /api/v1/notifications` | `204`. |

Exemple de compteur :

```json
{"count":1}
```

Exemple de réponse paginée :

```json
{
  "items": [{
    "id": "bf3297a5-c354-4b3a-b3d4-2705138aa2e4",
    "type": "MESSAGE_RECEIVED",
    "title": "Nouveau message",
    "message": "Vous avez reçu un message privé.",
    "read": false,
    "targetUrl": "/messages/5502525a-4f0e-4bc7-a48d-38d02aef53f8",
    "createdAt": "2027-01-03T10:15:30"
  }],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

Les DTO contiennent uniquement les informations nécessaires à l’affichage. Les notifications emploient des messages génériques et des chemins internes, sans contenu de message privé ni document.

## Préférences du compte

La migration `V14__notification_preferences.sql` crée une ligne par utilisateur, identifiée par son UUID. Une première lecture ou écriture initialise la ligne avec toutes les catégories activées. Avant cette initialisation, les événements utilisent les mêmes valeurs par défaut.

| Option API | Catégorie |
| --- | --- |
| `messagesEnabled` | Messages |
| `visitsEnabled` | Demandes de visite |
| `verificationEnabled` | Vérification du profil |
| `reviewsEnabled` | Avis publiés |
| `expensesEnabled` | Dépenses et remboursements |
| `favoritesEnabled` | Favoris |

`GET /api/v1/notification-preferences` renvoie les six booléens. `PUT /api/v1/notification-preferences` exige ces six champs et renvoie la configuration enregistrée. Les deux routes utilisent le sujet du JWT, sans identifiant de compte fourni par le client. Les écrans sont disponibles depuis `/settings`.

Le service de notifications applique la préférence du destinataire au moment de l’écriture, après la validation de l’opération métier. Une catégorie désactivée ne produit ni ligne dans la boîte ni signal WebSocket. Les réglages concernent les futures notifications. Le type `ACCOUNT_SECURITY` contourne le filtre. Aucun nouvel événement de sécurité ou de visite n’est déclenché par cette migration.

## Tests

Utiliser Java 21 et Maven.

```sh
mvn -B -ntp -Dtest=NotificationServiceTest test
mvn -B -ntp -Dtest=S7habBackendApplicationTests test
mvn -B -ntp test
```

Les tests d’intégration vérifient le chemin réel depuis la messagerie, l’annulation d’événement lors d’un rollback, la pagination, le compteur, les opérations de lecture et de suppression ainsi que l’isolation des comptes. Voir [la stratégie de tests](testing-strategy.md) pour l’exécution sur PostgreSQL.

L’interface frontend et la diffusion en temps réel restent des travaux séparés.
