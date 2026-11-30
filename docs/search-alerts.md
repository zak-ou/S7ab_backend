# Alertes de recherche

Une alerte appartient à un compte actif. Elle porte un nom et peut préciser une ville, un budget minimum ou maximum, un type d’annonce et une date d’entrée. Les alertes sont actives dès leur création. Modifier leurs critères ne change pas leur statut.

## API

Les routes sous `/api/v1/search-alerts` exigent le JWT habituel. Le compte est déterminé à partir du JWT. Les ressources absentes ou appartenant à un autre compte renvoient `404`.

| Méthode | Route | Réponse |
| --- | --- | --- |
| POST | `/api/v1/search-alerts` | 201, alerte et en-tête Location |
| GET | `/api/v1/search-alerts?page=0&size=20` | 200, page triée de la plus récente à la plus ancienne |
| GET | `/api/v1/search-alerts/{id}` | 200, détail de l’alerte |
| PUT | `/api/v1/search-alerts/{id}` | 200, critères remplacés |
| PATCH | `/api/v1/search-alerts/{id}/status` | 200, état mis à jour |
| DELETE | `/api/v1/search-alerts/{id}` | 204 |

Exemple de création ou de remplacement :

```json
{"name":"Rabat en septembre","city":"Rabat","minBudget":1500,"maxBudget":3000,"listingType":"OFFER","moveInDate":"2027-09-01"}
```

Le nom est obligatoire. Les critères peuvent être omis ou mis à `null`. Les budgets en DH sont positifs ou nuls, ont au plus deux décimales et respectent l’ordre minimum–maximum. Le type est celui du catalogue. Le changement de statut attend `{"active":false}` ou `{"active":true}`.

## Correspondance et livraison

La requête reprend les règles du catalogue Spring Boot. La ville correspond exactement à la valeur enregistrée, le type est identique, les bornes budgétaires sont inclusives et la disponibilité de l’annonce doit être au plus tard à la date souhaitée. Un critère absent ne filtre pas. L’alerte doit être active et appartenir à un compte actif différent du propriétaire de l’annonce.

`ListingService` publie `ListingPublishedEvent` lorsqu’une annonce entre dans l’état ACTIVE. Le listener intervient après commit, revérifie l’état courant et examine les alertes par lots de 100. Il charge en lot les comptes et leurs préférences. Les écritures de la notification et de la ligne de déduplication se font dans la même transaction. La clé primaire de `search_alert_deliveries` garantit une notification par couple alerte–annonce, y compris après suppression de la notification dans la boîte. Deux alertes distinctes du même compte peuvent chacune produire une notification.

La catégorie `SEARCH_ALERT_MATCH` utilise `searchAlertsEnabled`, activé par défaut. Les anciennes mises à jour des autres préférences peuvent omettre ce champ. Les signaux WebSocket empruntent le diffuseur existant et ne partent qu’après l’enregistrement des notifications. Une panne de livraison est journalisée sans annuler la publication. La diffusion n’a pas de reprise automatique. Une republication peut traiter les alertes encore sans livraison.

La migration `V15__search_alerts.sql` ajoute les tables, les index et la préférence. L’interface de gestion des alertes et la commande dédiée dans les paramètres frontend restent à intégrer.

## Vérification

`mvn -B -ntp test` lance les tests unitaires et d’intégration sur H2. Pour PostgreSQL, voir [la stratégie de tests](testing-strategy.md).
