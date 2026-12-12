# CLAUDE.md — Backend FinanceApp

Instructions pour Claude Code dans `backend/`. En cas de conflit avec la doc, le `pom.xml` et le code font foi.

## Stack (source : `pom.xml`)

- **Java 25** avec `--enable-preview` (compilateur et `source`/`target` à 25)
- **Spring Boot 4.1.1** (parent `spring-boot-starter-parent`)
- **Spring Modulith 2.1.1** (BOM `spring-modulith-bom`)
- **Spring AI 2.0.1** : `spring-ai-starter-model-google-genai`, `spring-ai-tika-document-reader`
- **Spring Security** + OAuth2 Resource Server (JWT Keycloak)
- **Spring Data JPA** + PostgreSQL (runtime), H2 uniquement en test
- **RestClient** synchrone (`spring-boot-starter-restclient`), pas de WebFlux
- **Caffeine** (cache L1) via `spring-boot-starter-cache`
- **SpringDoc OpenAPI** 3.0.3 (`springdoc-openapi-starter-webmvc-ui`)
- **Actuator** (`/actuator/health`, utilisé par le healthcheck Docker)
- **Lombok** (`@RequiredArgsConstructor`, etc.)
- **Tests** : `spring-boot-starter-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-webmvc-test`, `spring-security-test`, `spring-modulith-starter-test`, ArchUnit 1.3.0, H2
- Groupe Maven `com.cairedine`, artefact `finance.app`, package racine `com.cairedine.finance.app`

Commandes :

- `./mvnw test` : tests unitaires (le groupe `live` est exclu par défaut via `surefire.excludedGroups`).
- `./mvnw verify` : ajoute les tests d'intégration `*IntegrationTest` (Failsafe), sources HTTP simulées par WireMock.
- `FRED_API_KEY=... ./mvnw verify -Plive` : ajoute les tests d'intégration sur données réelles. Ignorés sans clé. Réponses écrites dans `target/live-snapshots/`.
- `./mvnw spring-boot:run` : lance l'application.

## Structure (Spring Modulith + hexagonale)

Modules sous `src/main/java/com/cairedine/finance/app/` :

- `user/` : auth et synchronisation utilisateur Keycloak. `UserContext` et `UserSyncedEvent` sont publics à la racine du module.
- `financialanalysis/` : calculs de métriques (Growth, Value, Quality), `FinancialMath` dans `domain`.
- `watchlist/` : watchlist utilisateur, écoute l'événement de synchronisation utilisateur.
- `intelligence/` : synthèses IA des rapports SEC. Les filings sont listés puis téléchargés depuis EDGAR (`infrastructure/sec`), synthétisés par IA, et exposés via `InsightController`. Le rafraîchissement périodique est piloté par `IngestionLauncher` : une vérification de nouveaux rapports est autorisée au plus une fois par `intelligence.ingestion.refresh-interval` (24 h par défaut ; 0 ou négatif désactive).
- `webclient/` : client externe FMP. Le port `IMarketDataPort` est à la racine, l'implémentation est dans `internal/`.
- `macro/` : indicateurs macroéconomiques. Un seul sous-package, `margindebt` : z-score de la dette sur marge (voir la section dédiée).
- `shared/` : `GlobalExceptionHandler`, exceptions de base, configuration transverse.

Chaque module suit la séparation `domain` (logique pure) / `application` (orchestration, services) / `infrastructure` (JPA, web, adaptateurs externes).

## Règles de code

1. **Domain pur** : le package `domain` ne dépend ni de Spring, ni de JPA, ni des annotations web.
2. **Encapsulation Modulith** : seuls les contrats inter-modules sont `public` à la racine du module. Les implémentations restent package-private quand c'est possible. Vérifie avec `ApplicationModules.of(FinanceApp.class).verify()`.
3. **Records** : tous les DTOs, réponses REST et value objects du domaine sont des `record` Java. Les records de réponse portent `@Schema(description = "...")`.
4. **Pas d'entités JPA exposées** : `*JpaEntity` reste dans `infrastructure.persistence`. Les conversions passent par des mappers dédiés (`*PersistenceMapper`, `*WebMapper`).
5. **Injection par constructeur** : `@RequiredArgsConstructor` sur des champs `private final`. Pas de `@Autowired` sur les champs.
6. **Transactions** : `@Transactional(readOnly = true)` sur les lectures du service applicatif. `@Transactional` simple uniquement pour les écritures.
7. **Utilisateur courant** : lire le `UserContext` depuis les details du `JwtAuthenticationToken`. Ne jamais passer d'identifiant utilisateur dans l'URL pour une ressource personnelle (`/api/v1/watchlist`).
8. **Erreurs** : exceptions runtime héritant des bases de `shared.exceptions`, mappées en RFC 7807 `ProblemDetail` par `GlobalExceptionHandler` (`@RestControllerAdvice`).
9. **HTTP externe** : `RestClient` synchrone, optimisé pour les Virtual Threads (`spring.threads.virtual.enabled: true`).
10. **Tests** : `@WebMvcTest` avec `@MockitoBean`, `@DataJpaTest` avec H2, et vérification des modules (`modules.verify()`). Pour les tests de sécurité, utiliser `.with(jwt())`.

## Sécurité

- Authentification stateless par JWT bearer, issuer `http://localhost:8080/realms/dev-realm`.
- `KeycloakJwtConverter` synchronise l'utilisateur en base via `IUserSyncService`, construit le `UserContext` et mappe les rôles `PREMIUM` / `FREEMIUM` en `ROLE_PREMIUM` / `ROLE_FREEMIUM`.
- CORS configuré via `app.cors.allowed-origins` (`http://localhost:4200`), `allowCredentials: true`.

## API REST (vérifiée dans les contrôleurs)

| Méthode | Endpoint | Contrôleur | Réponse |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/users/me` | `UserController` | `UserContext` |
| `GET` | `/api/v1/company-profile/{ticker}` | `CompanyProfileController` | `CompanyProfileResponse` |
| `GET` | `/api/v1/analysis/{ticker}` | `FinancialAnalysisController` | `List<FullMetricsResponse>` |
| `GET` | `/api/v1/watchlist` | `WatchlistController` | `WatchlistResponse` |
| `POST` | `/api/v1/watchlist/{ticker}` | `WatchlistController` | `WatchlistResponse` (201) |
| `DELETE` | `/api/v1/watchlist/{ticker}` | `WatchlistController` | `WatchlistResponse` |
| `GET` | `/api/v1/watchlist/{ticker}/exists` | `WatchlistController` | `TickerExistsResponse` |
| `GET` | `/api/v1/insights/{ticker}` | `InsightController` | `List<InsightResponse>` (200), pending (202). Si les insights sont prêts, la consultation peut déclencher en arrière-plan une vérification de nouveaux rapports SEC, sans retarder la réponse. |
| `GET` | `/api/v1/insights/{ticker}/status` | `InsightController` | `IngestionStatusResponse` (200, 404) |
| `POST` | `/api/v1/margin-debt/collect` | `MarginDebtController` | `CollectReportResponse` (200, même si une source est en erreur) |
| `GET` | `/api/v1/margin-debt/series` | `MarginDebtController` | `MarginDebtSeriesResponse` (params `from`, `to`, `mode`, `threshold` ; 400, 409, 422) |
| `GET` | `/api/v1/margin-debt/latest` | `MarginDebtController` | `LatestMarginDebtResponse` (params `mode`, `threshold` ; 400, 409, 422) |

Les endpoints d'insights sont en lecture seule et nécessitent une authentification.
Le statut d'ingestion inclut `inProgress`; un ticker non pris en charge retourne 404.

Toutes les routes sont authentifiées, sauf `/actuator/health`, `/actuator/info`, `/v3/api-docs/**`, `/swagger-ui/**`, `/error` et les requêtes `OPTIONS`.

## Gestion des erreurs (`GlobalExceptionHandler`, RFC 7807)

| Exception | HTTP | Code |
| :--- | :--- | :--- |
| `TickerNotFoundException` | 404 | `TICKER_NOT_FOUND` |
| `TickerNotInWatchlistException` | 404 | `TICKER_NOT_IN_WATCHLIST` |
| `MarketDataUnavailableException` | 503 | `MARKET_DATA_UNAVAILABLE` |
| `TickerAlreadyInWatchlistException` | 409 | `TICKER_ALREADY_IN_WATCHLIST` |
| `InvalidTickerException` | 400 | `INVALID_TICKER` |
| `WatchlistException` | 400 | `WATCHLIST_ERROR` |
| `ConstraintViolationException` | 400 | `VALIDATION_ERROR` |
| `AccessDeniedException` | 403 | `ACCESS_DENIED` |
| `AuthenticationException` | 401 | `UNAUTHENTICATED` |
| `InvalidQueryParameterException` | 400 | `INVALID_QUERY_PARAMETER` |
| `DataNotCollectedException` | 409 | `DATA_NOT_COLLECTED` |
| `InsufficientHistoryException` | 422 | `INSUFFICIENT_HISTORY` |
| `ZeroStandardDeviationException` | 422 | `ZERO_STANDARD_DEVIATION` |

## Dette sur marge (`macro/margindebt`)

### Architecture

Hexagonale stricte, vérifiée par `MarginDebtArchitectureTest` :

- `domain` (`model`, `service`, `port/in`, `port/out`) : Java pur. `MarginDebtCalculator` et `CpiGapFiller` sont sans état.
- `application` : `CollectMarginDebtDataService` et `GetMarginDebtSeriesService` implémentent les ports in et n'utilisent que les ports out.
- `infrastructure` : `web` ne parle qu'aux ports in ; `finra`, `fred`, `shiller` et `store` n'implémentent que les ports out ; `http` porte le téléchargement borné et la traduction des erreurs.

### Calcul

- Réel : `ratio(t) = (D(t) − D(t−12) × CPI(t)/CPI(t−12)) / M(t)`. Nominal : sans le facteur CPI.
- D : dette FINRA en Md$. M : S&P 500. CPI : CPIAUCSL.
- `z = (ratio − moyenne) / écart-type échantillon (n−1)`, sur tout l'historique calculable (24 points au minimum).
- Statuts : z ≥ 2 `TRES_OPTIMISTE`, ≥ 1 `OPTIMISTE`, > −1 `NEUTRE`, > −2 `PESSIMISTE`, sinon `TRES_PESSIMISTE`.
- `dcaPaused = z > threshold` (strict ; défaut 0.65 ; accepté dans [−10, 10]).
- Les arrondis sont faits uniquement dans `MarginDebtWebMapper`. `status` et `dcaPaused` viennent du z non arrondi : un point affiché à `0.65` peut donc avoir `dcaPaused = true`.

### Contrat JSON

`GET /series` renvoie un objet à la racine, points triés par mois croissant. `from` et `to` (`AAAA-MM`, inclus) filtrent les points, pas les statistiques. `mode` vaut `real` (défaut) ou `nominal`.

```json
{
  "mode": "real", "threshold": 0.65,
  "statistics": { "mean": 0.0076, "stdDev": 0.048, "count": 347 },
  "points": [ { "month": "2026-10", "debtBillions": 1448.4, "marketIndex": 7580.07, "cpi": 337.476, "cpiEstimated": true,
                "ratioPct": 2.88, "zScore": 0.44, "status": "NEUTRE", "statusLabel": "Neutre", "dcaPaused": false } ],
  "sources": { "debt": "FINRA", "market": "S&P 500 (Shiller avant 2016-12, FRED ensuite)", "cpi": "FRED CPIAUCSL" },
  "collectedAt": "2026-12-12T15:00:00Z"
}
```

`GET /latest` renvoie `month`, `zScore`, `status`, `statusLabel`, `dcaPaused`, `threshold`, `mode`, `cpiEstimated`.

`POST /collect` renvoie `collectedAt` et `sources[]` (`name`, `status` `OK`/`ERROR`, `months`, `firstMonth`, `lastMonth`, `error`). En erreur, `months` vaut 0 et les mois sont `null`, même si les données précédentes sont conservées.

### Règles de données

- **FINRA** : xlsx margin-statistics, en M$ (convertis en Md$), en-tête cherché dans les 40 premières lignes, 20 Mo au maximum.
- **FRED** : `SP500` (dernier cours du mois ; le mois en cours est écarté) et `CPIAUCSL`. La clé est dans l'URL : toute erreur passe par `SourceHttp`, qui ne reprend ni URL, ni corps, ni cause. Ne pas contourner ce passage.
- **Shiller** (datahub.io) : utilisé seulement avant 2016-12, car FRED ne donne que 10 ans de `SP500`. Ne jamais utiliser `WILL5000PRFC` (retiré de FRED en 2024).
- **CPI interpolé** : un mois manquant entre deux mois publiés (octobre 2025) vaut `sqrt(CPI(t−1) × CPI(t+1))`. En mode réel, les points qui l'utilisent en t ou en t−12 ont `cpiEstimated = true`.
- **Stockage en mémoire uniquement** (`InMemoryMarginDebtDataStore`) : les conditions de FRED interdisent de conserver ses données en base. Ne pas ajouter d'entité JPA. Il faut recollecter après un redémarrage.
- Une source en échec garde ses données précédentes. `collectedAt` est la date de la dernière collecte où au moins une source a abouti.

### Limites

- **Fenêtre glissante de FRED** : `SP500` ne couvre que les 10 dernières années, alors que la bascule Shiller → FRED est fixée à 2016-12. À partir de janvier 2027, décembre 2016 n'aura plus de source et disparaîtra de la série, puis un mois de plus chaque mois. Il faudra avancer `MarginDebtCalculator.FRED_MARKET_START`.
- Le S&P 500 représente environ 80 % du marché US.
- Rupture de source en 2016-12 : Shiller publie la moyenne des cours du mois, FRED donne le dernier cours.
- z est calculé sur tout l'historique : les valeurs passées dépendent de données futures et changent à chaque nouveau mois. Ne pas s'en servir tel quel pour un backtest.
- `POST /collect` n'a pas de protection propre : tout utilisateur authentifié peut la lancer, sans limite de fréquence.
- `MarginDebtLiveIntegrationTest` échoue sur deux repères du cahier des charges, à réviser : z(2026-06) attendu 1,36 (calcul indépendant : 1,12) et minimum attendu en 2009-03 (réel : 2009-02).

## Métriques financières (`financialanalysis`)

- Les métriques sont calculées par `FinancialAnalysisServiceImpl`, avec `FinancialMath` dans `domain`. Les modèles sont `GrowthMetrics`, `ValueMetrics`, `QualityMetrics`, regroupés dans `FullMetrics`.
- **Deux ancres de temps** :
  - Growth et Quality utilisent `fiscalYearEndDate`, la date du dernier rapport publié. Elles restent figées jusqu'au prochain rapport.
  - Value et TTM utilisent `marketDataAsOf`, avec les données de marché et les 12 derniers mois. L'exercice courant est recalculé quand cette date dépasse `financial-analysis.market-data-ttl` (24 h par défaut) ; les exercices passés ne sont jamais recalculés.
- **Cache à deux niveaux** :
  1. `@Cacheable("analysis-metrics")` sur le service, clé = ticker en majuscules. Caffeine, 500 entrées max, expiration après 1h (`application.yaml`).
  2. La table JPA garde l'historique. Elle est interrogée via `metricsCache.findByTickerAndFiscalYear`, avec `fiscalYearEndDate` comme clé ; la ligne de l'exercice courant est mise à jour en place après expiration des données de marché.
- Les calculs sont parallélisés avec des Virtual Threads.

## Flux d'authentification côté backend

1. Spring Security valide le JWT via les clés JWKS de Keycloak, avec vérification de `iss` et `exp`.
2. `KeycloakJwtConverter` extrait `sub`, `email`, `preferred_username` et `realm_access.roles`.
3. `IUserSyncService.syncAndBuildContext` crée ou met à jour l'utilisateur en base, puis construit le `UserContext`.
4. Les rôles deviennent des authorities `ROLE_<NOM>`, et le `UserContext` est placé dans les details du `JwtAuthenticationToken`.

## Configuration

- `application.yaml` (local) : backend sur le port 8081, PostgreSQL sur `localhost:5434`, base `financeapp`. Pool Hikari à 20 connexions.
- `application-docker.yaml` (profil `docker`) : base `app-db:5432`. JWKS via `http://keycloak:8080`. `FMP_API_KEY` et `GEMINI_API_KEY` sont obligatoires, sans valeur par défaut.
- Module `macro` : `margin-debt.*` (`finra-url`, `fred-base-url`, `fred-api-key`, `shiller-url`, `connect-timeout`, `read-timeout`).
- Clés : `FRED_API_KEY` (facultative : sans elle, les sources FRED sont en erreur dans le rapport de collecte), `FMP_API_KEY` (client FMP), `GEMINI_API_KEY` (Spring AI, modèle `gemini-2.0-flash`).
- Module `intelligence` : chunking SEC EDGAR (taille 512, overlap 64), user-agent et TTL des filings (90 jours) dans `application.yaml`.

## Points à corriger ou à clarifier

- **Accès PREMIUM non appliqué** : aucun contrôle de rôle sur `/api/v1/analysis`, alors que l'ancienne doc le prévoit. À implémenter ou à retirer de la spécification.
- **Realm Keycloak** : `dev-realm` pour l'issuer, `finance-app` pour la redirection Swagger. À harmoniser.
- **Test d'architecture Modulith** : seul `ArchitectureRulesTest` existe. Le test `Documenter` (génération PlantUML) n'est pas présent.

## Ne pas faire

- Ne pas ajouter WebFlux, Mono ou Flux.
- Ne pas exposer une entité JPA dans un contrôleur ou un service de domaine.
- Ne pas modifier le `pom.xml` (versions du BOM) sans demande explicite.
