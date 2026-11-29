# Notifications en temps réel

## Flux

Le module Notifications crée la ligne PostgreSQL après la validation de la transaction métier. Le service termine sa propre transaction avant que le listener diffuse l’UUID de la notification via `SimpMessagingTemplate.convertAndSendToUser`. Le broker ne transporte ni le texte ni les coordonnées. En cas de déconnexion, la ligne est accessible via REST. Une erreur de diffusion est journalisée après le commit.

Un seul client `@stomp/stompjs` fonctionne dans le provider de l’espace membre. À la connexion, à la reconnexion et après un signal valide, il invalide les pages en cache et actualise le compteur depuis REST. Les UUID récemment reçus sont dédupliqués. Les tentatives utilisent un délai progressif de 1 à 30 secondes. Le démontage du layout annule les requêtes, ferme le transport et supprime les temporisateurs.

## Connexion et contrôles

- WebSocket natif sur `/ws/notifications`. Le préfixe applicatif est `/app` et le broker simple écoute `/queue`.
- `POST /api/v1/notifications/socket-ticket` utilise l’accès REST existant et émet un JWT temporaire valable deux minutes. Il est signé et vérifié par les composants JWT existants. Son usage est réservé à STOMP. Le frontend obtient ce ticket via une route Next.js qui peut renouveler la session HttpOnly. Le ticket reste en mémoire et passe dans l’en-tête `Authorization` de STOMP CONNECT.
- L’intercepteur authentifie le compte actif et lie le principal à la session. Il autorise un abonnement par connexion sur `/user/queue/notifications`. Les envois clients et les destinations directes du broker sont refusés.
- Les connexions authentifiées sont limitées à 5 par compte et à 1 000 par instance. La première trame doit arriver en 5 secondes, à concurrence de limites de taille et de tampon. L’expiration est contrôlée côté serveur et le client renouvelle son ticket avant la fin de sa validité.
- Compose configure `NOTIFICATION_SOCKET_ORIGINS` et `NOTIFICATION_SOCKET_URL` pour le frontend local. En production, déclarer l’origine HTTPS exacte et transmettre les mises à niveau WebSocket au backend. Si le frontend et le WebSocket partagent un domaine, la route relative par défaut est `/ws/notifications`.

## Vérification

Avec Java 21, exécuter `mvn -B -ntp test`. Dans le frontend, exécuter `npm test`, `npm run typecheck` et `npm run lint`. Relancer les deux images via `docker compose up -d --build`. Connecter deux comptes et envoyer un message pendant que le destinataire affiche ses notifications. Couper puis rétablir le WebSocket et vérifier que le compteur et la liste rattrapent les messages manqués.

Le broker est local au processus. Un déploiement sur plusieurs instances nécessite une stratégie de diffusion inter-instances. Si une connexion ne peut plus obtenir de ticket, une nouvelle connexion au compte est nécessaire. REST reste la source de vérité et la diffusion n’offre pas de garantie de livraison.
