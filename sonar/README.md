# SonarQube : configuration partagée

Tout est versionné dans ce dossier : un `git pull` donne à chacun la même configuration.

| Fichier | Rôle |
|---|---|
| `docker-compose.yml` | SonarQube Community + PostgreSQL en local |
| `sonar.properties` | Exclusions et paramètres communs aux 5 services |
| `sonar.sh` | Commande unique (up, init, scan, down...) |
| `.sonar-token` | Token personnel généré par `init` (**ignoré par git**) |

## Démarrage

```bash
git pull
./sonar/sonar.sh up       # 1 à 2 min au premier lancement
./sonar/sonar.sh init     # une seule fois : mot de passe admin + token
./sonar/sonar.sh scan     # les 5 services (ou : scan user-service)
./sonar/sonar.sh open     # http://localhost:9000
```

Chaque service apparaît comme un projet `alumni-uasz_<service>`.

## Modifier la configuration pour toute l'équipe

Éditer `sonar/sonar.properties`, committer, pousser. Les autres récupèrent le changement au prochain `git pull`.

## SonarCloud (analyse de chaque PR dans la CI)

Les clés des projets deviennent `<organisation>_<service>`.

Mise en place, une seule fois :

1. Sur [sonarcloud.io](https://sonarcloud.io), se connecter avec GitHub et créer l'organisation. Le mieux est de l'importer depuis l'organisation GitHub `UASZ-2024-2025` (il faut alors qu'un admin de l'organisation installe l'application SonarCloud), sinon de la créer à la main.
2. Créer un token : *My Account > Security*.
3. Créer les 5 projets :

   ```bash
   export SONAR_HOST_URL=https://sonarcloud.io SONAR_ORGANIZATION=<clé de l'organisation> SONAR_TOKEN=<token>
   ./sonar/sonar.sh cloud-init
   ```

4. Pour chaque projet, choisir la *New Code Definition* « Previous version » ou « Reference branch : develop ». Sans ce réglage, la quality gate ne sait pas quel code est nouveau.
5. Dans GitHub (*Settings > Secrets and variables > Actions*) :
   - variable `SONAR_HOST_URL` = `https://sonarcloud.io` ;
   - variable `SONAR_ORGANIZATION` ;
   - secret `SONAR_TOKEN`.

   Le workflow `.github/workflows/sonar.yml` s'active alors tout seul. Il échoue si la quality gate d'un service échoue.
6. Une fois le check vert sur develop, ajouter « Qualité (SonarCloud) » aux checks obligatoires du ruleset `protect-main-develop`.

Pour analyser sa branche sur SonarCloud depuis son poste, exporter les mêmes variables puis lancer `./sonar/sonar.sh scan`. La même commande fonctionne avec un autre serveur SonarQube partagé ; il suffit alors de ne pas définir `SONAR_ORGANIZATION`.

## Couverture de tests

JaCoCo est appelé automatiquement. Tant qu'un service n'a pas de tests, la couverture reste à 0 %.
Pour écrire des tests, ajouter `spring-boot-starter-test` (scope test) dans le `pom.xml` du service.

## Dépannage

- **Le conteneur redémarre en boucle (Linux)** : `sudo sysctl -w vm.max_map_count=262144`.
- **Mot de passe admin déjà changé** : exporter `SONAR_ADMIN_PASSWORD`, ou `./sonar/sonar.sh reset`.
- **Port 9000 occupé** : `SONAR_PORT=9001 ./sonar/sonar.sh up` (réutiliser la même variable pour `init` et `scan`).
