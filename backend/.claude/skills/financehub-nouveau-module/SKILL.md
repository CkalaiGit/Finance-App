---
name: financehub-nouveau-module
description: Génère le squelette d'un module Spring Modulith de Finance Hub (hexagonal, sécurité, exceptions, tests d'architecture). À utiliser quand on demande de créer, ajouter ou scaffolder un nouveau module backend.
---

# Nouveau module Finance Hub

Racine : `com.cairedine.finance.app`, classe `FinanceApp`. Le code et `pom.xml` priment sur la doc : signaler tout écart.
Référence récente à imiter : `macro/margindebt`.

## 1. Questions avant de générer

Poser en une fois (`AskUserQuestion`), sans redemander ce qui est déjà dit :
nom (package Java valide, minuscules, sans tiret), responsabilité, modules dont il dépend, endpoints,
accès (public / JWT / X-Admin-Key), persistance (aucune / mémoire / table), appels externes, événements publiés ou écoutés.
Vérifier aussi les conditions d'usage de chaque source (FRED interdit de stocker ses données en base).

## 2. Arborescence (seulement les dossiers utiles)

```
<module>/
  package-info.java    @ApplicationModule
  <Evenement>.java     seuls types publics : contrats inter-modules
  domain/              model/, port/in/, port/out/, service/ (calculs purs, sans Spring ni JPA)
  application/         cas d'usage (implémentent port/in, n'utilisent que port/out)
  infrastructure/
    persistence/       entity, repository, adapter, mapper
    web/               controller, dto, mapper
    client/            RestClient sortant
    config/            beans, sécurité, CORS, @Scheduled
```

```java
@ApplicationModule(allowedDependencies = {"shared::exceptions"})
package com.cairedine.finance.app.<module>;

import org.springframework.modulith.ApplicationModule;
```

## 3. Règles

- Package racine = API publique ; le reste est interne. Pour exposer un sous-package à un autre module, `@NamedInterface("port")` ou `("model")` dans son `package-info.java`.
- `allowedDependencies` minimales : `shared::exceptions`, jamais `shared`. `shared::web` seulement si le module l'importe.
- Entre modules : ports exposés ou événements (`record` à la racine, ex. `TickerAddedEvent`), écouteur en `@TransactionalEventListener(phase = AFTER_COMMIT)`.
- DTO et modèles en `record` (`@Schema` sur les réponses) ; entités JPA jamais exposées ; injection par `@RequiredArgsConstructor`.
- `@Transactional(readOnly = true)` sur les lectures, `@Transactional` sur les écritures.
- HTTP sortant : `RestClient` synchrone (Virtual Threads), délais et taille bornés, clé API jamais dans les logs ni les messages d'erreur. Calculs coûteux : cache Caffeine (nom à ajouter à `spring.cache.cache-names`).
- Secrets : `${VARIABLE:}` dans le YAML, jamais de valeur, y compris en profil de test.
- Nouvelle table : migration `src/main/resources/db/migration/V<n>__*.sql`, noms réservés quotés (`"month"` pour H2).
  **Flyway n'est pas encore dans le projet** (`ddl-auto: update`). Vérifier `pom.xml` ; s'il manque, demander avant de l'ajouter
  (`spring-boot-starter-flyway`, `flyway-database-postgresql`, `baseline-on-migrate` sur une base existante, profil de test à adapter).

## 4. Exceptions et contrôleur

Exceptions dans `shared/exceptions`, mappées dans `shared/web/GlobalExceptionHandler` :
400 entrée invalide, 404 introuvable, 422 règle métier violée (409 : état incompatible). Code stable en MAJUSCULES.

```java
public class <Cas>Exception extends RuntimeException {
    public <Cas>Exception(String message) { super(message); }
}

@ExceptionHandler(<Cas>Exception.class)
@ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
public ProblemDetail handle<Cas>(<Cas>Exception ex) {
    return problemDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage(), "<CODE>");
}
```

Jamais d'identifiant utilisateur en paramètre : le keycloakId est le `sub` du JWT.

```java
@RestController
@RequestMapping("/api/v1/<ressource>")
@RequiredArgsConstructor
@Tag(name = "<Module>")
class <Module>Controller {
    private final IGet<Cas>UseCase useCase;
    private final <Module>WebMapper mapper;

    @GetMapping
    <Cas>Response get(@Parameter(hidden = true) JwtAuthenticationToken auth) {
        return mapper.toResponse(useCase.get(auth.getToken().getSubject()));
    }
}
```

## 5. Sécurité : choisir un modèle

- **JWT Keycloak** (défaut) : rien à configurer, la chaîne générale (`user/infrastructure/security/SecurityConfig`) exige le token.
- **Lecture publique + import admin** : chaîne dédiée dans `infrastructure/config`, en `@Order(1)` avec `securityMatcher` limité aux chemins du module
  (`/api/v1/<ressource>/**`, `/api/v1/admin/<ressource>/**`), stateless, CSRF désactivé.
  - Clé `X-Admin-Key` : comparaison par `MessageDigest.isEqual` (temps constant), refus si la clé configurée est vide, jamais loguée ; 401 en `ProblemDetail`.
  - CORS `<module>.cors.allowed-origins` : construire la source dans la méthode de la chaîne, sans second bean `CorsConfigurationSource` (ambiguïté avec `WebConfig`).

N'élargir les chemins publics qu'au strict nécessaire ; ne pas toucher à la liste de la chaîne générale si la chaîne dédiée suffit. Ni chaîne dédiée ni `X-Admin-Key` n'existent encore dans le code.

## 6. Tests (toujours)

1. `modules.verify()` : déjà dans `FinanceappApplicationTests`, ne pas le dupliquer.
2. API publique : y ajouter `verify<Module>ModulePublicAPI`, sur le modèle de `verifyWatchlistModulePublicAPI` (liste exacte des types racine, vide si aucun).
3. ArchUnit, `<Module>ArchitectureTest` :

```java
@AnalyzeClasses(packages = "com.cairedine.finance.app.<module>", importOptions = ImportOption.DoNotIncludeTests.class)
class <Module>ArchitectureTest {
    @ArchTest
    static final ArchRule domainIsPure = noClasses().that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "jakarta.persistence..", "..infrastructure..", "..application..");
}
```
4. Domaine : JUnit et AssertJ sans Spring.
5. Contrôleur : codes HTTP, `application/problem+json`, `$.code`, et requête sans token.

```java
@WebMvcTest(<Module>Controller.class)
@Import({<Module>WebMapper.class, SecurityConfig.class, WebConfig.class}) // + la chaîne dédiée
class <Module>ControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean IGet<Cas>UseCase useCase;
    @MockitoBean IUserSyncService userSyncService;

    @Test
    void withoutTokenIsUnauthorized() throws Exception { // route publique : attendre 200
        mockMvc.perform(get("/api/v1/<ressource>")).andExpect(status().isUnauthorized());
    }
}
```
6. Profil `application-test.yaml` : H2 en mémoire et `spring.cache.type: none` (déjà en place) ; ajouter seulement les propriétés du module.

## 7. Documentation à produire

- Note de module `module-<nom>` pour le Projet, modèle `module-macro-dette-sur-marge` (demander à la coller si elle n'est pas lisible) :
  statut, architecture, décisions, contraintes de données, reste à faire.
- Ligne pour le tableau « Responsabilité et dépendances de chaque module » (chapitre 1 de FinanceHub_Architecture) :
  `| <module> | <responsabilité> | <allowedDependencies> |`
- Rappeler de passer la doc à la version suivante (v3.0 au moment de la rédaction), et de mettre à jour le chapitre 3 si des chemins deviennent publics.
- Mettre à jour `backend/CLAUDE.md` : structure, API, codes d'erreur.

## 8. Checklist finale

Exécuter et rapporter le résultat réel ; ne rien cocher sans vérification.

- [ ] `./mvnw test` passe
- [ ] `modules.verify()` vert, aucune dépendance interdite
- [ ] Endpoints visibles dans Swagger UI (`/swagger-ui.html`, application lancée)
- [ ] Aucun secret en dur (`git diff` relu, YAML compris)
- [ ] Note de module et ligne du tableau livrées
