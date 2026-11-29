# Stratégie de tests du backend

Le projet utilise Java 21, Maven, JUnit Jupiter, Mockito et Spring Boot Test. La suite s’exécute sans le frontend ni les services Compose de développement.

## Organisation

- `src/test/java/ma/s7hab/backend` reprend les packages métier. Les tests unitaires isolent les services et les calculs avec Mockito ou des objets du domaine. Les horloges fixes permettent notamment de tester un jeton à son instant exact d’expiration.
- `src/test/java/ma/s7hab/testing/S7habBackendApplicationTests.java` démarre l’application Spring Boot et expose les routes à MockMvc. La sécurité, Flyway et les repositories sont réels. Les assertions portent sur les réponses HTTP, les permissions, les effets en base et, pour certains parcours, les opérations concurrentes. Chaque scénario crée ses propres comptes et ressources.

## Exécution

Utiliser un JDK 21 complet et Maven. Les tests de photos et de justificatifs utilisent ImageIO et les bibliothèques natives AWT, même sans interface graphique.

```sh
mvn -B -ntp test
mvn -B -ntp -Dtest=AuthServiceTest,ListingFavoriteControllerTest test
mvn -B -ntp -Dtest=S7habBackendApplicationTests test
```

La suite d’intégration utilise H2 en mémoire par défaut. Pour vérifier les migrations, les contraintes et le comportement SQL sur PostgreSQL, renseigner `S7HAB_TEST_DB_URL`, `S7HAB_TEST_DB_USER` et `S7HAB_TEST_DB_PASSWORD` avec les paramètres d’une base **dédiée et jetable**, puis relancer la suite. Elle exécute les migrations et écrit des données de test. Les rapports Maven sont sous `target/surefire-reports`.

## Couverture prioritaire

| Module | Scénarios |
| --- | --- |
| Comptes et sessions | Connexion refusée, jeton invalide ou expiré, rotation, révocation et consommation concurrente. |
| Annonces et photos | Création de brouillon, normalisation, modification propriétaire, suppression, visibilité et stockage des photos. |
| Favoris | Ajout concurrent, ajout et suppression idempotents, validation et pagination, isolation des comptes, persistance après retrait ou suppression de l’annonce. |
| Messagerie | Envoi, historique paginé, lecture, confidentialité entre participants et monotonie de l’horodatage. |
| Profils, vérifications et avis | Frontière publique/privée, accès administrateur, publication du badge, éligibilité et modération des avis. |
| Recommandations | Critères pondérés, bornes du budget, critères de poids nul, classement et pagination. |
| Dépenses | Calcul au centime, répartition maximale, soldes, remboursements et refus des trop-perçus. |

## Limites

MockMvc exécute les requêtes dans le processus de test sans passer par le port HTTP du serveur. H2 permet un retour rapide mais ne remplace pas PostgreSQL pour les particularités de dialecte, de verrouillage et de plans de requête. Les tests navigateur, les tests de charge et les tests sur plusieurs instances backend restent complémentaires. Les temps de réponse des requêtes sur de grands jeux de données PostgreSQL restent à mesurer.
