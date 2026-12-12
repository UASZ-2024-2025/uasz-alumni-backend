# Offres recommandées « à la LinkedIn » — plan d'implémentation (ALUM-279)

> Exécution tâche par tâche ; étapes en cases à cocher (`- [ ]`).

**But :** la page « Offres recommandées pour vous » classe par pertinence et fraîcheur, exclut les offres postulées,
expirées ou sans point commun, et explique chaque offre sans afficher de note.

**Architecture :** le contrat `analytics-matching-service` 1.41.0 ajoute des champs à `OfferMatchResult` ;
`OfferMatchingService` lit en plus les candidatures (job-offer-service), filtre et classe via une classe pure
`OfferRanking` ; le front remplace la carte à score par une carte « pourquoi cette offre » sur la refonte du design.

**Pile :** Java 21 / Spring Boot / openapi-generator (SPIs dans `spis/repo`), JUnit 5 + AssertJ + Mockito ;
Angular (signals, control flow), Vitest.

**Conception :** `docs/specs/2026-12-12-offres-recommandees-linkedin-design.md`

## Contraintes globales

- Ticket ALUM-279 dans chaque message de commit (`feat(matching): … (ALUM-279)`) ; aucune mention d'outil d'IA nulle
  part (commits, code, doc, PR).
- Backend : branche `feat/alum-279-offres-recommandees` créée depuis `origin/develop` à jour ; jamais de push sur
  `develop`/`main` ; aucune fusion.
- Front : branche `feature/ALUM-XXX-refonte-design` existante, avec la refonte non commitée ; ne toucher qu'aux
  fichiers listés, ne pas commiter (l'utilisateur décide).
- Contrats : tous les `info.version` passent de 1.40.0 à **1.41.0** ; ajouts uniquement (rétrocompatible).
- Formule de pertinence `MatchScoreCalculator` inchangée (70 / 20 / 10, neutre 0,5).
- Constantes : fraîcheur pleine ≤ **7 jours**, nulle à **30 jours**, **0,5** si date inconnue ;
  `rang = 0,85 × matchScore + 15 × fraîcheur` ; **50** résultats au plus ; « Nouvelle » ≤ 7 jours ; « Clôture dans
  N jours » si ≤ 7 jours.
- Côté candidats (ALUM-181, `CandidateMatchingService`, `candidats-suggeres`) : aucun changement de comportement.

## Points de vigilance

1. **Offre publiée dans le futur ou `createdAt` absent** → fraîcheur 1 pour une date future (âge négatif ramené à 0),
   0,5 pour une date absente ; jamais d'exception. Test : Tâche 2.
2. **Candidatures paginées au-delà d'une page** → toutes les pages lues (garde-fou `MAX_PAGES`), sinon une offre
   postulée reviendrait. Test : Tâche 3.
3. **Fuseau et jour de clôture** côté front : une date limite `2026-12-12` le 12/12 à 23 h affiche « Clôture
   aujourd'hui », pas « dans -1 jours » ; comparaison en dates locales, pas en millisecondes. Test : Tâche 5.
4. **Offre sans compétence exigée mais avec un intérêt retrouvé** → gardée, sans ligne « x sur y ». Tests : Tâches 3
   et 5.
5. **Ancien client qui envoie encore `minScore=50`** → filtre appliqué comme avant (rétrocompatibilité). Test :
   Tâche 3.

---

### Tâche 1 : contrat 1.41.0 et SPIs

**Fichiers :**
- Modifier : `contracts/analytics-matching-service.yaml` (paramètre `minScore`, schéma `OfferMatchResult`,
  description de `getMatchingOffersForStudent`)
- Modifier : `info.version` des 5 fichiers `contracts/*.yaml`
- Modifier : `contracts/CHANGELOG.md` (section `## 1.41.0 (offres recommandées à la LinkedIn, ALUM-279)`)
- Modifier : `spis/pom.xml` et poms enfants (version 1.41.0), `spis/repo/**` (généré)
- Modifier : `analytics-matching-service/pom.xml` : `alumni.spi.version` → 1.41.0

**Interfaces :**
- Produit : dans `OfferMatchResult` (SPI), `offerType` (`OfferType` du contrat analytics, enum `INTERNSHIP|JOB`),
  `location` (String), `remoteType` (enum `ON_SITE|HYBRID|REMOTE`), `publishedAt` (`OffsetDateTime`),
  `deadline` (`LocalDate`), `matchingInterests` (`List<String>`), `availabilityMatch` (`Boolean`).
  Enums définis localement dans le contrat analytics (`MatchOfferType`, `MatchRemoteType`) pour ne pas dépendre du
  contrat job-offer.

- [ ] **Étape 1 :** `git fetch origin && git switch -c feat/alum-279-offres-recommandees origin/develop`.
- [ ] **Étape 2 :** contrat : `minScore` perd `default: 50` (description : « absent : aucun seuil ; les offres sans
  compétence ni intérêt en commun sont toujours exclues ») ; ajouter les 7 champs (non `required`) avec exemples ;
  description de l'opération : classement pertinence × fraîcheur, exclusions (postulées, expirées, sans point commun),
  50 résultats au plus.
- [ ] **Étape 3 :** passer les 5 contrats à 1.41.0 ; entrée CHANGELOG (analytics : ajouts listés, `minScore` sans
  défaut ; tous : version).
- [ ] **Étape 4 :** `./spis/build.sh` (après version 1.41.0 dans `spis/pom.xml`) ; vérifier
  `spis/repo/com/uasz/alumni/analytics-matching-service-spi/1.41.0/` présent.
- [ ] **Étape 5 :** `cd analytics-matching-service && ./mvnw -q -B test` → vert (aucun code ne change encore ;
  `seuilParDefautEst50` passe toujours car le service applique son propre défaut).
- [ ] **Étape 6 :** commit `feat(contrats): offres recommandées enrichies, contrats 1.41.0 (ALUM-279)`.

### Tâche 2 : intérêts retrouvés et classe de classement pure

**Fichiers :**
- Modifier : `analytics-matching-service/src/main/java/com/uasz/alumni/analyticsmatching/service/MatchScoreCalculator.java`
- Créer : `analytics-matching-service/src/main/java/com/uasz/alumni/analyticsmatching/service/OfferRanking.java`
- Tests : `MatchScoreCalculatorTest.java`, créer `OfferRankingTest.java`

**Interfaces :**
- Produit : `MatchScore` gagne un composant `List<String> matchingInterests` (libellés de l'étudiant, ordre de
  l'étudiant, dédoublonnés) — ajouté en fin de record ; `interestsScore` reste testable.
- Produit : `final class OfferRanking` :
  - `static double freshness(OffsetDateTime publishedAt, Instant now)` ;
  - `static double rank(int matchScore, double freshness)` = `0.85 * matchScore + 15 * freshness`.
  - constantes `FULL_FRESHNESS_DAYS = 7`, `STALE_DAYS = 30`, `UNKNOWN_FRESHNESS = 0.5`.

- [ ] **Étape 1 : tests en échec**

```java
// MatchScoreCalculatorTest
@Test void interetsRetrouvesRenvoyesAvecLeursLibelles() {
    var s = new StudentProfileData(List.of("java"), List.of("Cloud", "Design", "Microservices"), null);
    var o = new OfferData(List.of("Java"), "Développeur Backend", "Microservices déployés dans le Cloud", "JOB");
    assertThat(MatchScoreCalculator.compute(s, o).matchingInterests()).containsExactly("Cloud", "Microservices");
}

// OfferRankingTest (now = 2026-12-12T12:00Z)
@Test void fraicheurPleineJusquA7Jours()      { assertThat(freshness(now.minus(7, DAYS), now)).isEqualTo(1.0); }
@Test void fraicheurDecroitLineairement()      { assertThat(freshness(now.minus(18.5 jours), now)).isCloseTo(0.5, within(1e-9)); }
@Test void fraicheurNulleA30JoursEtAuDela()   { 30 j → 0.0 ; 45 j → 0.0 }
@Test void dateInconnueNeutre()               { assertThat(freshness(null, now)).isEqualTo(0.5); }
@Test void dateFutureComptePourNeuve()        { assertThat(freshness(now.plus(2, DAYS), now)).isEqualTo(1.0); }
@Test void offreTresPertinenteAnciennePasseDevantRecentePeuPertinente() {
    assertThat(rank(90, freshness(now.minus(45, DAYS), now))).isEqualTo(76.5);
    assertThat(rank(55, freshness(now.minus(2, DAYS), now))).isEqualTo(61.75);
}
```

(18,5 jours = `Duration.ofHours(444)` ; décroissance : `1 - (âgeJours - 7) / (30 - 7)`, âge en jours décimaux.)

- [ ] **Étape 2 :** `./mvnw -q -B test -Dtest='MatchScoreCalculatorTest,OfferRankingTest'` → échec de compilation.
- [ ] **Étape 3 :** implémenter ; dans `MatchScoreCalculator`, extraire la recherche d'intérêts en
  `static List<String> matchingInterests(Collection<String> interests, OfferData offer)` et faire dériver
  `interestsScore` de sa taille (comportement du score inchangé). Mettre à jour les appels existants du record
  (`CandidateMatchingService` n'utilise que les accesseurs : rien à changer).
- [ ] **Étape 4 :** `./mvnw -q -B test` → tout vert (y compris les tests existants du calcul).
- [ ] **Étape 5 :** commit `feat(matching): intérêts retrouvés et fraîcheur des offres (ALUM-279)`.

### Tâche 3 : candidatures, exclusions et classement dans `OfferMatchingService`

**Fichiers :**
- Modifier : `analytics-matching-service/src/main/java/com/uasz/alumni/analyticsmatching/client/JobOffersClient.java`
- Modifier : `analytics-matching-service/src/main/java/com/uasz/alumni/analyticsmatching/service/OfferMatchingService.java`
- Tests : `client/MatchingClientsTest.java`, `service/OfferMatchingServiceTest.java`,
  `controller/MatchingsControllerWebTest.java`

**Interfaces :**
- Consomme : `MatchScore.matchingInterests()`, `OfferRanking.freshness/rank` (Tâche 2), champs SPI (Tâche 1).
- Produit : `JobOffersClient.appliedOfferIds(UUID studentUserId) : Set<UUID>` — `GET /applications?studentId=…`
  page par page (`size=PAGE_SIZE`, `MAX_PAGES`), `ApplicationPagedResponse`, `Application.getOfferId()`.
- Produit : constructeur `OfferMatchingService(StudentProfilesClient, JobOffersClient)` public (Spring) qui délègue à
  un constructeur paquet `(…, Clock clock)` ; `MAX_RESULTS = 50`. `DEFAULT_MIN_SCORE` supprimé.

- [ ] **Étape 1 : tests en échec** (horloge fixe 2026-12-12T12:00Z ; offres avec `createdAt`/`deadline`)

```java
// MatchingClientsTest
@Test void candidaturesLuesSurToutesLesPages()   // 2 pages (100 + 1) → 101 identifiants, studentId passé en query
// OfferMatchingServiceTest
@Test void offresDejaPostuleesExclues()          // appliedOfferIds → {javaJob.id} ; javaJob absent
@Test void offresExpireesExclues()               // deadline = 2026-12-11 → absente ; deadline = 2026-12-12 → présente
@Test void offresSansPointCommunExclues()        // reactInternship (ni compétence ni intérêt) absente sans minScore
@Test void offreSansCompetenceExigeeMaisInteretRetrouveGardee()
@Test void aucunSeuilParDefaut()                 // remplace seuilParDefautEst50 : « Back-end » (score < 50 possible) présent
@Test void minScoreExpliciteFiltreToujours()     // minScore=50 → seules les offres ≥ 50
@Test void classementPertinenceEtFraicheur()     // 90 publiée il y a 45 j avant 55 publiée il y a 2 j ; à score égal la plus récente d'abord
@Test void cinquanteResultatsAuPlus()            // 60 offres pertinentes → 50
@Test void champsDeContexteRemplis()             // offerType, location, remoteType, publishedAt, deadline, matchingInterests, availabilityMatch
@Test void candidaturesInjoignablesRecoit503()   // appliedOfferIds lève ResourceAccessException → 503
// MatchingsControllerWebTest
@Test // sans minScore, le service reçoit null (pas 50)
```

Adapter les tests existants : `seuilParDefautEst50` supprimé (remplacé ci-dessus) ; `administrateurConsulteNImporteQuelEtudiant`
attend désormais les offres avec au moins un point commun ; mocks `offers.appliedOfferIds(userId)` → `Set.of()` dans
`setUp`.

- [ ] **Étape 2 :** `./mvnw -q -B test -Dtest='MatchingClientsTest,OfferMatchingServiceTest,MatchingsControllerWebTest'` → échecs.
- [ ] **Étape 3 :** implémenter. Ordre dans `matchingOffers` : droits (inchangés) → profil → `appliedOfferIds(student.getUserId())`
  → `listOpen()` → exclure postulées et `deadline < LocalDate.now(clock)` (fuseau `Africa/Dakar` = UTC) → calcul →
  exclure `matchingSkills` et `matchingInterests` vides → si `minScore != null`, filtrer `matchScore ≥ minScore` →
  trier par `rank` décroissant, puis `publishedAt` décroissant (nulls en dernier), puis titre → `limit(50)`.
  `availabilityMatch = availabilityScore == 1.0`. `RestClientException` sur les deux appels → 503 (bloc `try` existant).
- [ ] **Étape 4 :** `./mvnw -q -B verify` → vert (tests + couverture/Sonar locaux s'ils sont configurés).
- [ ] **Étape 5 :** commit `feat(matching): offres recommandées classées par fraîcheur, sans offres postulées (ALUM-279)`.

### Tâche 4 : documentation

**Fichiers :**
- Modifier : `docs/matching.md` (nouvelle section « Classement des offres recommandées » : exclusions, fraîcheur,
  rang, limite, exemple 76,5 / 61,75 ; « Limites connues » : poids de fraîcheur à ajuster)
- Ajouter : `docs/specs/2026-12-12-offres-recommandees-linkedin-design.md` et ce plan

- [ ] **Étape 1 :** rédiger la section ; vérifier que les chiffres correspondent aux constantes d'`OfferRanking`.
- [ ] **Étape 2 :** commit `docs(matching): classement des offres recommandées (ALUM-279)`.
- [ ] **Étape 3 :** `git fetch origin && git rev-list --count HEAD..origin/develop` → 0 (sinon fusionner develop).
  `git push -u origin feat/alum-279-offres-recommandees`. Pas de PR ni de fusion sans l'utilisateur.

### Tâche 5 : page front (sur la refonte)

**Fichiers :**
- Copier : `contracts/analytics-matching-service.yaml` et `contracts/CHANGELOG.md` → `Alumni-UASZ-frontend/contrat/`
- Régénérer : `src/app/api/generes/analyses-correspondances/` (`npm run api:generate -- analytics-matching-service`)
- Créer : `src/app/fonctionnalites/offres-emploi/pages/raisons-offre.ts` (+ `raisons-offre.spec.ts`)
- Modifier : `offres-recommandees.ts`, `offres-recommandees.html`, `offres-recommandees.spec.ts`,
  `src/app/fonctionnalites/offres-emploi/offres-emploi.scss` (styles de la carte, variables de la refonte uniquement)

**Interfaces :**
- Consomme : `OfferMatchResult` régénéré (champs de la Tâche 1).
- Produit (`raisons-offre.ts`, fonctions pures, `aujourdhui: Date` en paramètre) :
  - `ligneContexte(o): string` — « Sonatel · Dakar · Hybride · Emploi », éléments absents omis ;
    libellés `ON_SITE` Sur site, `HYBRID` Hybride, `REMOTE` Télétravail, `INTERNSHIP` Stage, `JOB` Emploi ;
  - `raisons(o): string[]` — dans l'ordre : « X compétences sur Y correspondent à votre profil » (Y > 0 ;
    singulier « 1 compétence sur 1 correspond ») ; « Correspond à vos centres d'intérêt : A, B » ;
    « Vous êtes disponible pour ce type d'offre » ;
  - `estNouvelle(o, aujourdhui): boolean` (≤ 7 jours) ;
  - `libellePublication(o, aujourdhui): string | null` — « Publiée aujourd'hui » / « hier » / « il y a N jours » ;
  - `libelleCloture(o, aujourdhui): string | null` — « Clôture aujourd'hui » / « Clôture demain » /
    « Clôture dans N jours » si ≤ 7 jours, sinon `null` ; comparaison en dates locales (jour calendaire).

- [ ] **Étape 1 : tests en échec** (`raisons-offre.spec.ts`, aujourd'hui = 12/12/2026 23:00 local)

```ts
it('compte les compétences communes', () =>
  expect(raisons({ matchingSkills: ['Java', 'Docker', 'Spring Boot'], missingSkills: ['Kubernetes'] }))
    .toContain('3 compétences sur 4 correspondent à votre profil'));
it("n'affiche pas de ligne compétences si l'offre n'en exige pas", () =>
  expect(raisons({ matchingSkills: [], missingSkills: [], matchingInterests: ['Cloud'] }))
    .toEqual(["Correspond à vos centres d'intérêt : Cloud"]));
it('disponibilité seulement si elle correspond', ...);           // availabilityMatch false → absente
it('contexte sans les éléments absents', () =>
  expect(ligneContexte({ companyName: 'Sonatel', remoteType: 'HYBRID', offerType: 'JOB' })).toBe('Sonatel · Hybride · Emploi'));
it('nouvelle jusqu\'à 7 jours', ...);                            // 5/12 → true ; 4/12 → false
it('clôture aujourd\'hui le jour même à 23 h', () =>
  expect(libelleCloture({ deadline: '2026-12-12' }, aujourdhui)).toBe("Clôture aujourd'hui"));
it('clôture dans 5 jours ; rien au-delà de 7', ...);             // 17/12 → « Clôture dans 5 jours » ; 20/12 → null
it('publiée hier / il y a N jours', ...);
```

`offres-recommandees.spec.ts` réécrit :
- appelle `getMatchingOffersForStudent('e1')` **sans** `minScore` ;
- n'affiche ni « % » ni « Score minimum » ni `app-barre-score` ;
- garde l'ordre reçu du backend (OFFRES dans l'ordre o1, o2 → cartes o1, o2) ;
- affiche raisons, badge « Nouvelle », « Clôture dans N jours » selon les données ;
- n'appelle plus `listMyApplications` ;
- état vide : texte « Complétez vos compétences et vos centres d'intérêt dans votre CV pour recevoir des
  recommandations. » ; erreurs 401/404 inchangées.

- [ ] **Étape 2 :** `npx ng test --watch=false --include='**/offres-emploi/pages/{raisons-offre,offres-recommandees}.spec.ts'` → échecs.
- [ ] **Étape 3 :** implémenter. Carte : `app-carte` ; titre lien `/offres-emploi/{id}` ; badge `Nouvelle` (ton or :
  ajouter un ton `or` à `app-badge` seulement s'il n'existe pas déjà dans la refonte, sinon le réutiliser) ;
  ligne de contexte ; liste `ul.raisons` à coche ✔ (`--ac-encre`) ; ligne « Publiée … · Clôture … » discrète ;
  `<details>` « Voir les compétences » contenant les deux `app-puces-competences` existants (« Vous les avez » /
  « À acquérir »). En-tête : « N offres sélectionnées pour vous » + sous-titre « D'après les compétences, centres
  d'intérêt et la disponibilité de votre CV. » Supprimer formulaire, explication, `BarreScore`, `Champ`,
  `ApplicationsService`, tri local. `aujourdhui` = `new Date()` au chargement, passé aux fonctions.
  Styles : `--ombre-carte`, `--ombre-survol` au survol avec `--courbe`/`--duree`, `--or`/`--or-pale` pour le badge.
- [ ] **Étape 4 :** mêmes tests → verts ; puis `npx ng test --watch=false` complet et `npx ng build` → OK
  (`candidats-suggeres` compile toujours avec `scores-minimum.ts`).
- [ ] **Étape 5 :** `git status` : seuls les fichiers listés s'ajoutent à la refonte en cours. Pas de commit :
  résumé des fichiers touchés à l'utilisateur.
