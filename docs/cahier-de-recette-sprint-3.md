# Cahier de recette – Sprint 3

Ce cahier donne, pour chaque démo du Sprint 3 (23 – 30 nov., 31 tickets), un scénario pas à pas avec son résultat attendu, à jouer devant l'équipe pour valider la livraison.

## 1. Environnement de recette

- **Back :** dépôt `uasz-alumni-backend`, démarré service par service : `make setup` une fois, puis `make up` dans chaque dossier (cinq services, ports 8081 à 8085 ; e-mails de test via Mailpit). Il n'y a pas de `docker compose` à la racine. Les appels se font avec curl ou Postman, avec le préfixe `/v1` (ex. `http://localhost:8083/v1/offers`) : aucun service n'expose de Swagger UI.
- **Front :** dépôt `Alumni-UASZ-frontend`, `npm install` puis `npm start`, application sur `http://localhost:4200`. En local, seul `user-service` gère le CORS : le front ne peut pas appeler les quatre autres services. **Les scénarios « écran » se jouent donc sur l'environnement de démonstration déployé (ALUM-190).**
- **Données de test :** `develop` ne contient pas de seed (ALUM-78 est noté « Terminé » dans Jira mais n'est pas livré). Les données de test (étudiants, Alumni, entreprises, offres) sont à créer par API avant la recette, ou à charger si le seed est fusionné entre-temps.
- **Navigateur :** Chrome récent, plus un second profil ou une fenêtre privée pour jouer deux rôles en parallèle.

## 2. Comptes de test

Les comptes `@uasz.sn` / `password123` ci-dessous sont ceux du faux back du front (README du front). Sur le vrai back de `develop`, seul l'administrateur initial est créé (variable `BOOTSTRAP_ADMIN_EMAIL`) ; les autres comptes sont à créer par l'inscription ou par API avant la recette, sauf si le seed est fusionné.

| Rôle | Compte |
| --- | --- |
| ÉTUDIANT | `etudiant@uasz.sn` |
| ALUMNI | `alumni@uasz.sn` |
| ENTREPRISE (recruteur) | `entreprise@uasz.sn` |
| ENSEIGNANT | `enseignant@uasz.sn` |
| ADMINISTRATEUR | `admin@uasz.sn` |

## 3. Conventions du cahier

- Chaque scénario indique : tickets couverts, rôle, prérequis, étapes numérotées, résultat attendu, et une case de verdict (OK / KO / Non joué) dans le tableau final.
- Les scénarios « serveur » se jouent avec curl ou Postman (préfixe `/v1`). Les scénarios « écran » se jouent dans l'application, sur l'environnement de démonstration.
- **Réserve de statut :** au 26 nov., plusieurs tickets ne sont pas encore terminés (En revue : ALUM-243, 256, 179, 180, 181 ; En cours : ALUM-183, 257, 264 ; À faire : ALUM-268, 269, 188 ; ALUM-189, En cours). Leur scénario est écrit, mais il n'est joué que si le ticket est livré à la date de la recette.
- **Fusion requise avant recette :** les tickets suivants sont « Terminé » ou repassés « En revue » dans Jira, et leur code n'est pas encore dans `develop`. Leur scénario ne peut être joué qu'après la fusion de la PR indiquée.

| Ticket | PR à fusionner |
| --- | --- |
| ALUM-174 (propositions) | #63 |
| ALUM-182 (statistiques) | #64 |
| ALUM-183 (rapport d'insertion) | #73 |
| ALUM-249 (synthèse entreprise) | #69 |
| ALUM-255 (photo serveur) | #71 |
| ALUM-264 (synthèse enseignant, contrat) | #74 |
| ALUM-268 (skills-gap pour l'enseignant, en revue) | #75 |
| ALUM-240 (accueil enseignant, front) | #49 (front) |
| ALUM-190 (livraison continue, volet front) | #50 (front) |

## Scénario 1 – Environnement et jeu de données de démonstration (ALUM-78)

**Tickets :** ALUM-78 (Terminé dans Jira, **seed absent de `develop`**), sous-tâches ALUM-79 à 82 à faire · **Type :** serveur + connexion par rôle · **Rôles :** administrateur, puis les autres

**Prérequis :** dépôt `uasz-alumni-backend` à jour sur `develop`, Docker lancé si les services l'utilisent (base de données, Mailpit).

1. Dans chaque service, lancer `make setup` (une fois) puis `make up`.
2. Attendre que les cinq services répondent (ports 8081 à 8085, logs sans erreur).
3. Se connecter avec l'administrateur initial (`BOOTSTRAP_ADMIN_EMAIL`).
4. Constater qu'il n'existe aucune autre donnée de démonstration (étudiants, Alumni, entreprises, offres).
5. Créer les données de test nécessaires aux scénarios suivants (inscriptions et appels API).
6. *Seulement si le seed est fusionné :* le charger, noter les effectifs, le relancer sans vider les volumes et comparer ; vérifier qu'un étudiant a le même identifiant dans le service des profils et dans celui des offres.

**Résultat attendu**

- Les cinq services démarrent avec `make up`.
- L'administrateur initial se connecte ; sans seed, aucune autre donnée n'existe et le constat est consigné dans les remarques.
- Si le seed est fusionné : des étudiants, Alumni, entreprises et offres de démo existent, sans doublon après relance, avec des identifiants cohérents d'un service à l'autre.

## Scénario 2 – Recherche d'offres avec filtres (ALUM-152)

**Ticket :** ALUM-152 (Terminé), tests ALUM-153 à 155 à faire · **Type :** serveur · **Rôle :** étudiant

**Prérequis :** données de test créées, jeton JWT d'un étudiant (connexion, puis en-tête `Authorization: Bearer …` dans curl ou Postman, vers `http://localhost:8083/v1`, `job-offer-service`).

1. Appeler `GET /offers` sans filtre.
2. Appeler `GET /offers` avec un mot-clé dans `query` (un mot présent dans le titre d'une offre de test).
3. Ajouter `type`, puis `location`, puis `remoteType`, un filtre à la fois, en notant le nombre de résultats.
4. Filtrer par `companyId` (identifiant d'une entreprise de test).
5. Filtrer par `status=CLOSED` en tant qu'étudiant.
6. Combiner trois filtres (par exemple `type` + `location` + `remoteType`).
7. Utiliser `page` et la taille de page pour demander la deuxième page d'une recherche qui a plus de résultats que la taille de page.
8. Appeler `GET /offers` sans jeton.

**Résultat attendu**

- Sans filtre, seules les offres OPEN sont renvoyées, paginées.
- Chaque filtre réduit la liste de manière cohérente avec les données de test.
- La combinaison de filtres renvoie exactement l'intersection, toujours paginée (total, page, taille).
- La page 2 contient les résultats suivants, sans doublon avec la page 1.
- Le filtre `status=CLOSED` renvoie une liste vide pour un étudiant : il ne voit pas les offres non ouvertes.
- L'appel sans jeton est accepté (`GET /offers` est public).

## Scénario 3 – Propositions directes d'offres (ALUM-174)

**Ticket :** ALUM-174 (Terminé) · **Type :** serveur + notification · **Rôles :** entreprise (recruteur), étudiant

**Prérequis :** **PR #63 fusionnée dans `develop`**, données de test créées, une offre d'un compte entreprise, deux sessions (recruteur et étudiant), `notification-messaging-service` démarré.

1. Connecté en recruteur, appeler `POST /proposals` pour envoyer une offre à l'étudiant de test.
2. Appeler `GET /proposals` en recruteur : la proposition est listée au statut PENDING.
3. Connecté en étudiant, ouvrir ses notifications : une notification NEW_JOB_PROPOSAL est présente.
4. Toujours en étudiant, appeler `GET /proposals` : la proposition reçue est visible.
5. Appeler `PATCH /proposals/{id}/status` avec ACCEPTED (répéter avec une seconde proposition et REJECTED).
6. Revenir en recruteur, `GET /proposals` : le nouveau statut est visible.
7. Se connecter avec un autre étudiant ou un autre compte et tenter le même `PATCH` sur cette proposition.
8. Expiration : vérifier une proposition dont la date est dépassée (créée avec une échéance courte, à confirmer avec l'équipe back).

**Résultat attendu**

- L'étudiant est notifié (NEW_JOB_PROPOSAL) et peut répondre.
- Le recruteur voit la réponse (ACCEPTED ou REJECTED).
- Seul l'étudiant destinataire peut répondre : l'autre compte est refusé (403).
- Une proposition périmée passe au statut EXPIRED automatiquement.

*L'écran associé (ALUM-175) n'est pas dans le Sprint 3 : ce scénario se joue côté API.*

## Scénario 4 – Recommandation d'un étudiant par un Alumni (ALUM-119)

**Ticket :** ALUM-119 (Terminé, PR #1), tests ALUM-121 et fusion ALUM-122 à faire · **Type :** serveur · **Rôles :** ALUMNI, étudiant

**Prérequis :** données de test créées, curl ou Postman vers `alumni-student-company-service` (`http://localhost:8082/v1`).

1. Appeler `POST /alumni/recommendations` sans jeton.
2. Se connecter en `etudiant@uasz.sn`, rappeler le même endpoint avec ce jeton.
3. Se connecter en `alumni@uasz.sn`, rappeler le endpoint avec un corps conforme à `RecommendationRequest` (identifiant d'un étudiant de test, **`companyId` obligatoire**, texte de recommandation).
4. En étudiant recommandé, ouvrir ses notifications. (La recommandation ne s'affiche pas sur le profil.)
5. Rappeler le endpoint avec un corps invalide (champ obligatoire absent, par exemple `companyId`) puis avec un identifiant d'étudiant inexistant.

**Résultat attendu**

- Étape 1 : refus 401.
- Étape 2 : un utilisateur qui n'est pas Alumni reçoit 403.
- Étape 3 : la recommandation est enregistrée et renvoyée (`RecommendationResponse`).
- Étape 4 : l'étudiant recommandé reçoit une notification. Le compteur « Recommandations données » de la synthèse Alumni reste à 0 (voir scénario 6).
- Étape 5 : 400 pour le corps invalide. Pour l'étudiant inconnu, le service ne vérifie pas l'existence de l'étudiant (pas de 404) : consigner la réponse obtenue dans les remarques.

*L'écran correspondant (ALUM-123) n'est pas dans le Sprint 3.*

## Scénario 5 – CV étudiant : photo, modèles et PDF (ALUM-255, 256, 257, 197)

**Tickets :** ALUM-255 photo serveur (Terminé), ALUM-256 photo écran (En revue), ALUM-257 plusieurs modèles écran (En cours), ALUM-197 PDF serveur (Terminé) · **Rôle :** étudiant

**Prérequis :** **PR #71 fusionnée dans `develop`** pour la photo (ALUM-255), données de test créées, compte étudiant avec un CV déjà saisi (ALUM-109), une image JPEG de moins de 2 Mo, une image PNG, une image de plus de 2 Mo, un fichier d'un autre format (GIF ou PDF).

### A. Photo sur le CV

1. Ouvrir l'éditeur de CV et ajouter la photo JPEG.
2. Vérifier l'aperçu immédiat et la photo dans l'aperçu du CV (recadrage carré ou rond, sans déformation).
3. Remplacer la photo par le PNG, puis la supprimer.
4. Tenter d'envoyer l'image de plus de 2 Mo, puis le fichier GIF ou PDF.
5. Ouvrir un CV sans photo (autre compte de test).
6. Côté API, lire la photo d'un autre étudiant avec le jeton de l'étudiant de test, puis avec celui de l'administrateur.

### B. Modèles de CV

7. Dans l'éditeur, ouvrir le sélecteur de modèle et compter les modèles proposés.
8. Choisir successivement chaque modèle et observer l'aperçu en direct.
9. Choisir un modèle, quitter l'éditeur, se déconnecter, se reconnecter, rouvrir l'éditeur.

### C. PDF du CV

10. Cliquer sur le téléchargement du PDF (il est généré par le front, pas par le serveur) avec la photo et un modèle choisi.
11. Ouvrir le PDF : vérifier le modèle, la photo, le nombre de pages et l'absence de coupure au milieu d'une rubrique, pour chaque modèle.
12. Modifier le CV (ajouter une compétence), retélécharger le PDF.

**Résultat attendu**

- La photo JPEG ou PNG de 2 Mo maximum est acceptée, s'affiche immédiatement, peut être remplacée et supprimée ; un CV sans photo reste inchangé.
- Une image trop lourde ou un autre format est refusé avec un message clair (format ou taille).
- Seul le propriétaire (et l'administration) peut lire la photo ; l'autre étudiant est refusé.
- Au moins trois modèles sont proposés, l'aperçu change en direct, le choix est mémorisé à la visite suivante.
- Le PDF se télécharge, reprend le modèle et la photo choisis, tient sur une ou deux pages sans coupure au milieu d'une rubrique.
- Après la modification, le nouveau PDF téléchargé contient la nouvelle compétence.

## Scénario 6 – Synthèses et pages d'accueil par rôle (ALUM-243, 246, 249, 264, 240)

**Tickets :** ALUM-246 Alumni (Terminé), ALUM-249 entreprise (Terminé), ALUM-243 étudiant (En revue), ALUM-264 enseignant (En cours), ALUM-240 page d'accueil enseignant, écran (Terminé) · **Type :** serveur puis écran

**Prérequis :** données de test créées, les cinq comptes de test ; **PR #69 fusionnée** (ALUM-249) et **PR #49 fusionnée** (ALUM-240, front). Les chemins exacts des endpoints sont dans les contrats OpenAPI (`contracts/`). L'écran se joue sur la démo.

Contenu attendu de la synthèse, par rôle :

| Rôle | Contenu de la synthèse | Ticket |
| --- | --- | --- |
| ÉTUDIANT | candidatures par statut, propositions reçues, notifications et messages non lus | ALUM-243 |
| ALUMNI | recommandations données, demandes, messages non lus | ALUM-246 |
| ENTREPRISE | offres actives, candidatures reçues par offre, propositions envoyées | ALUM-249 |
| ENSEIGNANT | effectifs par promotion, offres ouvertes, notifications et messages non lus | ALUM-264 |

### A. Endpoints de synthèse (répéter pour chaque rôle)

1. Appeler l'endpoint de synthèse du rôle sans jeton.
2. L'appeler avec le jeton du bon rôle.
3. L'appeler avec le jeton d'un autre rôle (par exemple l'administrateur ou l'étudiant pour la synthèse enseignant).
4. Avec deux comptes du même rôle (si deux comptes de ce rôle existent), comparer les résultats.

### B. Page d'accueil enseignant (écran)

5. Se connecter en `enseignant@uasz.sn` : la page d'accueil s'affiche.
6. Vérifier les chiffres et les raccourcis, et les comparer à la réponse de l'endpoint de synthèse (ou des API statistiques, ALUM-182).
7. Provoquer les trois états : chargement (réseau ralenti dans les outils du navigateur), erreur (service arrêté), vide (compte sans données).
8. Se connecter avec un autre rôle et vérifier qu'il ne voit pas cette page d'accueil.

**Résultat attendu**

- Sans jeton : 401. Mauvais rôle : 403. Bon rôle : 200 avec les données du tableau ci-dessus.
- Les données sont celles de l'utilisateur connecté uniquement.
- La page d'accueil enseignant remplace le squelette technique, affiche des chiffres cohérents avec l'API et se compose de composants communs.
- Les états chargement, erreur et vide s'affichent correctement avec un message clair.
- Seul le rôle ENSEIGNANT voit cette page.
- Dans la synthèse Alumni, « Recommandations données » reste à 0 (voir scénario 4).

## Scénario 7 – Matching étudiant / offre (ALUM-179, 180, 181, 186)

**Tickets :** ALUM-179 algorithme (En revue), ALUM-180 offres pour un étudiant (En revue), ALUM-181 candidats pour une offre (En revue), ALUM-186 écrans (Terminé) · **Rôles :** étudiant, recruteur, administrateur

**Prérequis :** données de test avec des étudiants ayant des compétences variées et des offres OPEN ; curl ou Postman vers `analytics-matching-service` (`http://localhost:8084/v1`).

1. Lancer les tests unitaires du service (`./mvnw test` dans `analytics-matching-service`) et vérifier les cas 100 %, 0 % et partiel.
2. Ouvrir la formule de score documentée dans `docs/`.
3. Appeler `GET /analytics/matchings/students/{studentId}` avec `minScore=50` pour un étudiant de test.
4. Rappeler avec `minScore=0`, puis `minScore=100`.
5. Rappeler avec un `studentId` inexistant.
6. Appeler `GET /analytics/matchings/offers/{offerId}` avec `minScore=50`, avec le jeton du recruteur auteur de l'offre.
7. Rappeler avec le jeton d'un autre recruteur, puis de l'administrateur, puis avec un `offerId` inexistant.
8. Écran étudiant : ouvrir « Offres recommandées pour vous ».
9. Écran recruteur : ouvrir une de ses offres et consulter « Candidats suggérés » (sur la démo).

**Résultat attendu**

- Les tests couvrent 100 %, 0 % et partiel, et passent ; la formule (score de 0 à 100 selon compétences, intérêts, disponibilité) est documentée.
- Chaque offre renvoyée pour un étudiant contient `matchScore`, `matchingSkills` et `missingSkills`. Les candidats suggérés n'ont pas de `missingSkills`.
- Seules les offres OPEN dont le score est au moins égal à `minScore` sont renvoyées, triées par score décroissant ; `minScore=0` renvoie toutes les offres OPEN.
- Un étudiant inconnu ou une offre inconnue renvoie 404.
- Les candidats renvoyés sont disponibles, triés par score, tous au-dessus de `minScore` ; l'accès est réservé à l'auteur de l'offre et à l'administrateur (autre recruteur refusé).
- L'écran étudiant affiche le score et les compétences manquantes. L'écran recruteur affiche le score des candidats suggérés, sans compétences manquantes.

## Scénario 8 – Administration : statistiques et taux d'insertion (ALUM-182, 183)

**Tickets :** ALUM-182 statistiques du tableau de bord (Terminé), ALUM-183 rapport du taux d'insertion (En cours) · **Type :** serveur (+ tableau de bord admin existant côté front) · **Rôle :** administrateur

**Prérequis :** **PR #64 fusionnée** (ALUM-182) ; données de test créées ; jeton administrateur ; curl ou Postman vers `analytics-matching-service` (`http://localhost:8084/v1`) ; un jeu de test dont on connaît le résultat (par exemple une promotion de test dont on a compté les diplômés et ceux en emploi).

1. Appeler `GET /analytics/dashboard/stats` avec le jeton administrateur.
2. Compter dans l'application, en administrateur, les Alumni, les étudiants et les entreprises (listes d'administration) et comparer aux chiffres de la réponse.
3. Ouvrir le tableau de bord d'administration du front et comparer ses chiffres à la réponse de l'API.
4. Appeler le même endpoint avec le jeton de l'enseignant, puis de l'étudiant, puis sans jeton.
5. Appeler `GET /analytics/reports/insertion` avec `graduationYear` et `specialty` correspondant au jeu de test.
6. Calculer à la main le taux attendu (diplômés en emploi ÷ diplômés) et le comparer à la réponse.
7. Appeler le rapport sans filtre pour obtenir le taux global, puis avec le jeton de l'enseignant.

**Résultat attendu**

- La réponse du tableau de bord contient Alumni, étudiants, entreprises, taux d'insertion, stages, emplois et `updatedAt`.
- Les chiffres sont cohérents avec ceux des autres services et avec l'écran d'administration.
- Un non-administrateur reçoit 403 ; sans jeton, 401.
- Le rapport d'insertion renvoie diplômés, en emploi, taux, délai moyen et taux global ; le taux est exact sur le jeu de test connu.
- Le rapport d'insertion reste réservé à l'administrateur (l'enseignant est refusé).

*Le mode de calcul (à la demande ou avec cache) était à décider : le préciser à l'oral pendant la démo, `updatedAt` le rend visible.*

## Scénario 9 – Espace enseignant (ALUM-268, 269)

**Tickets :** ALUM-268 rapport d'écart de compétences ouvert à l'enseignant, serveur + contrat (À faire), ALUM-269 menu Statistiques et Promotions, écran (À faire) · **Rôles :** enseignant, administrateur, autres rôles

**Prérequis :** données de test avec des promotions et des diplômés ; back lancé (profil `local` pour obtenir le rapport, voir ci-dessous) ; écran joué sur la démo ; ALUM-268 livré avant ALUM-269 pour l'écran Statistiques.

### A. Serveur et contrat

1. Appeler `GET /analytics/reports/skills-gap` avec le jeton de `enseignant@uasz.sn`.
2. Rappeler avec le jeton de l'administrateur.
3. Rappeler avec le jeton d'un étudiant, d'un Alumni et d'une entreprise.
4. Avec le jeton de l'enseignant, appeler `GET /analytics/dashboard/stats` et `GET /analytics/reports/insertion`.
5. Ouvrir `contracts/analytics-matching-service.yaml` (opération `getSkillsGapReport`) et `contracts/CHANGELOG.md`.

### B. Écran enseignant

6. Se connecter en `enseignant@uasz.sn` et lire le menu.
7. Ouvrir « Statistiques ».
8. Ouvrir « Promotions », puis la fiche d'une promotion et ses diplômés.
9. Saisir à la main l'adresse d'une page d'administration (utilisateurs ou entreprises).
10. Lancer `npm test` dans le front et repérer les tests de composants des deux écrans.

**Résultat attendu**

- En profil `local` (`make run`) : l'enseignant et l'administrateur reçoivent 200 et le rapport ; étudiant, Alumni et entreprise reçoivent 403.
- Hors profil `local` (donc avec `make up` et sur la démo), `skills-gap` répond 501 : consigner ce comportement dans les remarques. Tant que ALUM-268 n'est pas fusionné, l'enseignant reçoit encore 403.
- Le tableau de bord et le rapport d'insertion restent refusés à l'enseignant (403).
- Le contrat indique les rôles ADMINISTRATEUR et ENSEIGNANT pour `getSkillsGapReport`, avec une entrée dans le `CHANGELOG.md` (version mineure).
- Le menu enseignant affiche Annuaire, Groupes, Messagerie, Notifications, plus « Statistiques » et « Promotions ».
- « Statistiques » affiche uniquement le rapport d'écart de compétences.
- « Promotions » liste les promotions et, pour chacune, ses diplômés, sans bouton de création ni de modification.
- La page d'administration est refusée (page 403) pour l'enseignant.
- Les tests de composants des deux écrans passent.

## Scénario 10 – Transverse : finitions, tests de bout en bout, livraison continue (ALUM-188, 189, 190)

**Fusion requise avant recette :** #50 (front) pour le volet front d'ALUM-190. Le volet back (#68) est déjà dans `develop`.

**Tickets :** ALUM-188 finitions responsive, accessibilité, états (À faire), ALUM-189 tests de bout en bout (En cours), ALUM-190 livraison continue (Terminé) · **Rôles :** tous

### A. Finitions (ALUM-188)

1. Ouvrir l'application dans les outils du navigateur en mode appareil (largeur 375 px), ou sur un téléphone.
2. Parcourir les parcours clés : connexion, page d'accueil, liste des offres, éditeur de CV.
3. Provoquer une erreur (service arrêté), un chargement lent et une liste vide.
4. Naviguer au clavier (Tab, Entrée) sur la connexion et la liste des offres ; vérifier libellés et contrastes.

### B. Tests de bout en bout (ALUM-189)

5. Lancer la commande de tests de bout en bout du dépôt (Playwright ou Cypress, selon l'outil retenu) sur l'environnement de recette (services lancés avec `make up`).
6. Ouvrir la dernière exécution GitHub Actions d'une PR vers `develop`.

### C. Livraison continue (ALUM-190)

7. Ouvrir la dernière exécution déclenchée par un push sur `develop` (ne pas demander de fusion sur `main` pendant la recette).
8. Dans GitHub Actions, vérifier le déploiement (images des services modifiés, tags `<sha>` et `develop`) et, pour la publication d'images versionnées, l'exécution déclenchée par un tag `vX.Y.Z`.
9. Ouvrir l'environnement de démonstration et vérifier qu'il tourne sur la nouvelle version.
10. Rechercher des secrets en clair dans les dépôts et workflows.

**Résultat attendu**

- Les parcours clés sont utilisables sur mobile ; les messages d'erreur, de chargement et de liste vide sont homogènes et clairs ; la navigation au clavier fonctionne.
- Les parcours passés en bout en bout : inscription puis connexion ; étudiant (profil, CV, candidature) ; recruteur (publier, traiter, notification) ; administrateur (tableau de bord). Ils passent en CI avant chaque livraison sur `main`.
- La démo se déploie automatiquement au push sur `develop` (pas sur `main`), avec retour automatique à la version précédente en cas d'échec ; les images versionnées sont publiées sur ghcr.io au push d'un tag `vX.Y.Z`.
- Aucun secret n'est présent dans les dépôts (ils viennent de GitHub Secrets).

## Livrables documentaires (ALUM-191 à 196)

Ces tickets ne se jouent pas comme des démos : on vérifie le livrable et son critère d'acceptation. Cocher quand c'est constaté devant l'équipe.

- [ ] **ALUM-191 Product Backlog et User Stories (À faire) :** le document final est dans `docs/`, au format « En tant que… je veux… afin de… », avec priorités MoSCoW, estimations et découpage en sprints.
- [ ] **ALUM-192 Documentation technique (En revue) :** un nouveau développeur lance le projet et ses tests en suivant uniquement ce document (prérequis, variables d'environnement, ports, commandes `make`).
- [ ] **ALUM-193 Rapport qualité (À faire) :** le rapport final est dans `docs/` avec chiffres Sonar par service, couverture et évolution par sprint.
- [ ] **ALUM-194 Rapport d'utilisation de l'IA (En cours) :** le journal est à jour et le rapport est dans `docs/`.
- [ ] **ALUM-195 Manuel utilisateur par rôle (En revue) :** un chapitre par rôle avec captures d'écran, une FAQ, relu par une personne extérieure à l'équipe.
- [ ] **ALUM-196 Rapport final, soutenance et démo répétée (À faire) :** la démo est répétée de bout en bout sur l'environnement déployé, avec un plan B en vidéo.

## Synthèse de la recette

Dix scénarios couvrent les 24 tickets fonctionnels et techniques du sprint ; les six livrables documentaires sont en checklist. Renseigner le verdict pendant la recette.

| N° | Démo | Tickets | Statut Jira au 26 nov. | Rôle | Verdict | Remarques |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Environnement et jeu de données de démo | ALUM-78 | Terminé (sous-tâches à faire) | Tous | Non joué | Seed absent de `develop` |
| 2 | Recherche d'offres avec filtres | ALUM-152 | Terminé | Étudiant | Non joué | |
| 3 | Propositions directes d'offres | ALUM-174 | Terminé | Entreprise, étudiant | Non joué | Fusion requise : #63 |
| 4 | Recommandation par un Alumni | ALUM-119 | Terminé | Alumni, étudiant | Non joué | |
| 5 | CV : photo, modèles, PDF | ALUM-255, 256, 257, 197 | Terminé, En revue, En cours, Terminé | Étudiant | Non joué | Fusion requise : #71 |
| 6 | Synthèses et accueils par rôle | ALUM-243, 246, 249, 264, 240 | En revue, Terminé, Terminé, En cours, Terminé | Tous | Non joué | Fusion requise : #69, #74, #49 (front) |
| 7 | Matching étudiant / offre | ALUM-179, 180, 181, 186 | En revue (3), Terminé | Étudiant, recruteur | Non joué | |
| 8 | Statistiques et taux d'insertion | ALUM-182, 183 | Terminé, En cours | Administrateur | Non joué | Fusion requise : #64, #73 |
| 9 | Espace enseignant | ALUM-268, 269 | À faire | Enseignant | Non joué | |
| 10 | Finitions, E2E, livraison continue | ALUM-188, 189, 190 | À faire, En cours, Terminé | Tous | Non joué | Fusion requise : #50 (front) |
