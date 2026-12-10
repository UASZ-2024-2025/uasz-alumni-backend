---
marp: true
theme: default
paginate: true
size: 16:9
title: Alumni UASZ
style: |
  section { font-family: Helvetica, Arial, sans-serif; color: #14231b; }
  h1, h2 { color: #0b5d3b; }
  section.titre { background: #0b5d3b; color: #fff; }
  section.titre h1, section.titre h2 { color: #fff; }
  table { font-size: 0.75em; }
  .petit { font-size: 0.7em; color: #5b6b62; }
---

<!-- _class: titre -->
<!-- _paginate: false -->

# Alumni UASZ

## La plateforme qui relie étudiants, Alumni, enseignants et entreprises

Master Informatique, Université Assane Seck de Ziguinchor

---

## 1. Le problème

- Les échanges entre étudiants, Alumni, enseignants et entreprises passent par WhatsApp et les réseaux sociaux.
- Pas d'annuaire fiable des anciens diplômés.
- Pas de suivi des offres de stage et d'emploi ni des candidatures.
- Aucun indicateur d'insertion professionnelle pour l'université.

> Une offre partagée dans un groupe se perd en quelques heures ; personne ne sait qui a été recruté.

---

## 2. La solution

Une plateforme web unique, avec un espace par rôle :

| Rôle | Ce qu'il y fait |
| --- | --- |
| Étudiant | Profil, CV français et anglais, offres recommandées, candidatures |
| Alumni | Annuaire, recommandations, propositions d'offres, son propre CV |
| Entreprise | Fiche validée, offres, candidatures reçues, candidats suggérés |
| Enseignant | Suivi des étudiants et de leur insertion |
| Administration | Validation des entreprises, comptes, statistiques |

Messagerie privée, groupes de discussion et notifications pour tous.

---

## 3. Architecture

- **5 microservices** Spring Boot 4 (Java 21), une base PostgreSQL par service :
  utilisateurs, profils (étudiants, Alumni, entreprises), offres et candidatures,
  messagerie et notifications, matching et statistiques.
- **Front Angular 21**, clients d'API générés à partir des contrats.
- **Contract-first** : un contrat OpenAPI par service, versionné ; les interfaces Java (SPI) en sont générées.
- **Sécurité** : JWT signé, rôles vérifiés par chaque service, jeton de service entre services.

<span class="petit">Détails : docs/architecture.md et les ADR 0001 à 0011.</span>

---

## 4. Parcours de l'entreprise

1. Création du compte et de la fiche entreprise.
2. **Validation par l'administration** : avant, pas d'accès aux profils étudiants.
3. Publication d'une offre (type, lieu, compétences, échéance).
4. **Candidats suggérés** : score de compatibilité, accès au profil et au CV, « Contacter ».
5. Candidatures reçues : lettre, CV (version choisie ou PDF importé), acceptation ou refus.

---

## 5. Parcours de l'étudiant

1. Profil : parcours, compétences, disponibilité.
2. **Deux CV distincts** : français (photo, informations personnelles) et anglais (resume, sans photo) ;
   la seconde version se pré-remplit à partir de la première ; PDF d'une page A4.
3. **Recommandations** : offres classées selon ses compétences.
4. Candidature : choix du CV (français, anglais ou PDF importé) et lettre de motivation.
5. Suivi dans « Mes candidatures » ; « Déjà postulé » sur les offres concernées.

---

## 6. Parcours de l'Alumni et de l'administration

**Alumni**
- Annuaire des étudiants, recommandations, propositions d'offres.
- Peut aussi postuler, avec son propre CV.
- « Je suis inséré : masquer mon CV » : le CV disparaît de l'annuaire et des suggestions.

**Administration**
- Entreprises à valider, comptes, statistiques d'insertion.
- Chaque chiffre du tableau de bord mène à sa page.

---

## 7. Le matching

- Score de 0 à 100 entre un profil et une offre : compétences en commun, spécialité, disponibilité.
- Utilisé dans les deux sens :
  - l'étudiant voit ses **offres recommandées** ;
  - l'auteur d'une offre voit les **candidats suggérés**.
- Un CV masqué ou un étudiant indisponible n'est jamais suggéré.

<span class="petit">Règles détaillées : docs/matching.md</span>

---

## 8. Qualité

- Tests d'intégration par service (API, règles d'accès, migrations sur base de test).
- Plus de 700 tests côté front (composants, parcours, accessibilité de base).
- Analyse SonarCloud sur chaque pull request ; alertes corrigées avant fusion.
- Revue de code obligatoire ; aucune fusion directe sur `develop` ni `main`.
- Contrats vérifiés par Redocly ; front et back partagent la même version des contrats.

---

## 9. Déploiement et organisation

- Images Docker par service ; Kubernetes (kustomize) et environnement de démonstration sur AWS.
- CI GitHub Actions : build, tests, Sonar, publication des images.
- Scrum : sprints de deux semaines, Jira, revues de sprint avec le client.
- Les remarques de la revue de sprint ont donné les tickets ALUM-272 à ALUM-278.

---

## 10. Bilan

**Livré**
- Comptes, rôles et validation des entreprises.
- Annuaire, CV bilingue, offres, candidatures, propositions.
- Matching, statistiques d'insertion, messagerie et notifications.

**Limites et suites**
- Traduction du CV anglais : pré-remplissage à relire, pas de traduction automatique complète.
- Application mobile et notifications par e-mail enrichies.

---

<!-- _class: titre -->
<!-- _paginate: false -->

# Merci

## Démonstration et questions
