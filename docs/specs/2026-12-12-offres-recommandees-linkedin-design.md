# Offres recommandées « à la LinkedIn » — conception

> Ticket : ALUM-279. Dépôts : `uasz-alumni-backend` (contrat + `analytics-matching-service`) et
> `Alumni-UASZ-frontend` (page « Offres recommandées pour vous », par-dessus la refonte du design en cours).

## Intention

La page « Offres recommandées pour vous » affiche aujourd'hui une note sur 100, la formule qui la produit
(70 / 20 / 10) et un menu « Score minimum ». Elle doit se comporter et se lire comme les recommandations d'emploi de
LinkedIn : pas de note ni de formule, des raisons concrètes (« 3 compétences sur 4 correspondent à votre profil »),
des offres récentes en tête, et jamais d'offre déjà postulée ou expirée.

## Objectifs

- Classement invisible : pertinence (formule actuelle) pondérée par la fraîcheur de l'offre.
- Exclure les offres déjà postulées par l'étudiant et celles dont la date limite est passée.
- Supprimer le seuil fixe à 50 : ne retirer que les offres sans aucun point commun avec le profil.
- Chaque carte dit pourquoi l'offre est proposée et donne le contexte (lieu, mode de travail, type, âge, clôture).

## Non-objectifs

- Les recommandations d'étudiants par les Alumni (`RecommendationService`) : rien ne change.
- Les « candidats suggérés » pour une offre (ALUM-181) : même calcul, même affichage qu'aujourd'hui.
- La formule de pertinence (`MatchScoreCalculator`, `docs/matching.md`) : inchangée.
- Pas de signaux d'activité (offres vues, enregistrées), pas de localisation de l'étudiant : les données n'existent pas.

## Anti-objectifs

- Une page vide pour un profil peu rempli alors que des offres partagent au moins une compétence ou un intérêt.
- Une note ou un pourcentage visible sur la page étudiant.
- Casser le front actuel avant la livraison du nouveau : le contrat ne change que par ajouts.

## Approches étudiées

| | Approche | Bilan |
|---|---|---|
| **A (retenue)** | Classement et exclusions dans `analytics-matching-service`, champs ajoutés à `OfferMatchResult`, nouvelle carte front | Seule à gérer fraîcheur, exclusions et contexte de l'offre sans appel supplémentaire ; touche les deux dépôts |
| B | Front seul : masquer le score, filtrer les candidatures côté navigateur | Garde le seuil à 50 (pages vides), pas de fraîcheur, un appel par offre pour le lieu/la date : l'apparence sans le comportement |

L'utilisateur a choisi A, en adaptant le front au nouveau design.

## Backend — `analytics-matching-service`

### Contrat (`contracts/analytics-matching-service.yaml`, 1.40.0 → 1.41.0)

`GET /analytics/matchings/students/{studentId}` :

- `minScore` reste accepté mais **n'a plus de valeur par défaut** : absent, aucun seuil sur le score. Présent, il
  filtre comme avant (400 hors de 0..100).
- Description mise à jour : classement par pertinence et fraîcheur, exclusions ci-dessous.

`OfferMatchResult`, champs ajoutés (tous facultatifs, rétrocompatibles) :

| Champ | Type | Source |
|---|---|---|
| `offerType` | `INTERNSHIP` \| `JOB` | `JobOffer.type` |
| `location` | string | `JobOffer.location` |
| `remoteType` | `ON_SITE` \| `HYBRID` \| `REMOTE` | `JobOffer.remoteType` |
| `publishedAt` | date-time | `JobOffer.createdAt` |
| `deadline` | date | `JobOffer.deadline` |
| `matchingInterests` | string[] | intérêts de l'étudiant retrouvés dans l'offre (libellés de l'étudiant) |
| `availabilityMatch` | boolean | vrai si le critère disponibilité vaut 1 |

`matchScore`, `matchingSkills`, `missingSkills` restent. `matchScore` garde le sens « pertinence » (formule actuelle),
pas le rang. Copie du contrat à reporter dans `Alumni-UASZ-frontend/contrat/` et `CHANGELOG.md` des deux côtés.

### Calcul

`MatchScoreCalculator.MatchScore` expose en plus la liste des intérêts retrouvés (même logique que
`interestsScore`, qui renvoie désormais aussi les libellés).

`OfferMatchingService.matchingOffers` :

1. Lire le profil (inchangé) et les offres ouvertes (`listOpen`, inchangé).
2. Lire les candidatures de l'étudiant : `GET /applications?studentId={student.userId}` sur job-offer-service, avec
   le JWT de l'appelant (fonctionne pour l'étudiant et l'administrateur), page par page comme `listOpen`. Nouvelle
   méthode dans `JobOffersClient` (ou un `ApplicationsClient` à côté).
3. Exclure : offres déjà postulées (toute candidature, quel que soit son statut) ; offres dont `deadline` est passée
   (garde-fou, `listOpen` devrait déjà les écarter) ; offres sans aucun point commun (`matchingSkills` et
   `matchingInterests` vides) ; si `minScore` est fourni, offres sous ce score.
4. Classer par rang décroissant, puis `publishedAt` décroissant, puis titre :

   ```
   fraîcheur = 1 si l'offre a 7 jours ou moins ; décroît linéairement jusqu'à 0 à 30 jours ; 0 au-delà ;
               0,5 si la date de publication est inconnue
   rang      = 0,85 × matchScore + 15 × fraîcheur
   ```

   Une offre très pertinente mais ancienne (90, 45 jours → 76,5) reste devant une offre récente peu pertinente
   (55, 2 jours → 61,75) ; à pertinence proche, la plus récente passe devant.
5. Limiter à 50 résultats.

L'heure vient d'un `Clock` injecté (le calcul reste testable). Le rang n'est pas exposé.

Erreur des candidatures : si job-offer-service répond en erreur sur `/applications`, 503 comme aujourd'hui pour les
offres (pas de liste « à moitié filtrée » silencieuse).

`docs/matching.md` : nouvelle section « Classement des offres recommandées » (fraîcheur, exclusions, limite).

### Tests

- `MatchScoreCalculatorTest` : intérêts retrouvés renvoyés avec leurs libellés.
- `OfferMatchingServiceTest` : exclusion des offres postulées, expirées, sans point commun ; absence de seuil par
  défaut ; `minScore` explicite ; ordre (pertinence vs fraîcheur, exemple ci-dessus) ; limite à 50 ; 503 si les
  candidatures sont injoignables ; champs ajoutés remplis.
- Test de contrat / web du contrôleur mis à jour.

## Front — `Alumni-UASZ-frontend`

Construit **par-dessus la refonte du design non commitée** (branche `feature/ALUM-XXX-refonte-design`) : variables
`--ombre-carte`, `--ombre-survol`, `--or`, `--or-pale`, `--courbe`, `--duree`, composants `app-carte`, `app-badge`,
`app-etat-vide scene="offres"`, `app-puces-competences`. Seuls les fichiers de la page sont touchés ; la refonte
n'est pas commitée par ce travail.

Régénérer le client `api/generes/analyses-correspondances` depuis le contrat 1.41.0.

### Page `offres-recommandees`

Supprimés : `app-barre-score`, le paragraphe d'explication de la formule, le formulaire « Score minimum », l'appel à
`listMyApplications` et le badge « Déjà candidaté » (le backend exclut ces offres). L'appel au matching n'envoie plus
`minScore`. `EXPLICATION_SCORE` / `SCORE_MINIMUM_PAR_DEFAUT` restent dans `scores-minimum.ts` tant que
`candidats-suggeres` s'en sert.

Carte d'une offre :

```
Développeur Backend Java                             [Nouvelle]
Sonatel · Dakar · Hybride · Emploi
✔ 3 compétences sur 4 correspondent à votre profil
✔ Correspond à vos centres d'intérêt : Cloud, Microservices
✔ Vous êtes disponible pour ce type d'offre
Publiée il y a 2 jours · Clôture dans 5 jours
▸ Voir les compétences   (dépliable : puces « vous les avez » / « à acquérir »)
```

Règles d'affichage :

- Titre cliquable vers `/offres-emploi/{offerId}` (comme aujourd'hui).
- Ligne de contexte : entreprise, lieu, mode (Sur site / Hybride / Télétravail), type (Stage / Emploi) ; éléments
  absents omis.
- « x compétences sur y correspondent à votre profil » si au moins une compétence exigée correspond ; sinon ligne omise.
- Ligne intérêts seulement si `matchingInterests` n'est pas vide ; ligne disponibilité seulement si
  `availabilityMatch`.
- Badge « Nouvelle » (ton or) si publiée il y a 7 jours ou moins ; « Clôture dans N jours » si la date limite est à
  7 jours ou moins, « Clôture aujourd'hui » le jour même.
- « Publiée il y a N jours » (« aujourd'hui », « hier »).
- Ordre : celui du backend, plus de tri côté front.
- En-tête : « N offres sélectionnées pour vous » ; sous-titre « D'après les compétences, centres d'intérêt et la
  disponibilité de votre CV. »
- État vide : « Complétez vos compétences et vos centres d'intérêt dans votre CV pour recevoir des recommandations. »

Les libellés et calculs de dates vont dans des fonctions pures testées (pas de date système en dur : horloge
injectable ou date passée en paramètre).

### Tests

`offres-recommandees.spec.ts` réécrit : pas de score ni de sélecteur ; chaque ligne « pourquoi » apparaît ou non
selon les données ; badges Nouvelle / Clôture ; ordre du backend conservé ; état vide ; erreurs 401/404.

## Organisation

- Backend : branche `feat/alum-279-offres-recommandees` depuis `origin/develop` à jour ; commits séparés contrat /
  calcul / doc. Pas de fusion (gel en cours).
- Front : sur la branche de la refonte, fichiers de la page uniquement ; commit à décider avec l'utilisateur une fois
  la refonte commitée.

## Laissé au constructeur

Nom exact de la méthode ou du client des candidatures ; découpage des fonctions de libellés côté front ; style fin de
la carte dans le respect des variables de la refonte.
