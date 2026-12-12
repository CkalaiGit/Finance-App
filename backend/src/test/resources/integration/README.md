# Fixtures de `MarginDebtIntegrationTest`

**Toutes les données de ce dossier sont synthétiques.** Elles reprennent la structure des vraies sources, pas leurs valeurs :
ne pas s'en servir comme données de marché.

| Fichier | Contenu |
| :--- | :--- |
| `finra-margin-statistics.xlsx` | 40 mois (2023-01 à 2026-04), mêmes feuille, en-têtes, unités (M$) et ordre décroissant que le fichier FINRA |
| `fred-sp500.json` | S&P 500 de fin de mois, même période |
| `fred-cpiaucsl.json` | CPI, même période ; 2025-10 n'est pas publié, représenté par `"."` comme dans l'API FRED |
| `shiller-sp500.csv` | 3 mois avant 2016-12, collectés mais sans effet sur la série (aucune dette FINRA à ces dates) |
| `expected-*.json` | Résultats attendus, calculés par `compute_expected.py` |

Les scripts utilisent seulement la bibliothèque standard de Python et ne sont pas exécutés par Maven :

```
python generate_fixtures.py   # recrée les fixtures (et les xlsx de ../margindebt)
python compute_expected.py    # recalcule les JSON attendus à partir des fixtures
```

`compute_expected.py` réimplémente la méthode sans rien reprendre du code Java. Si le test échoue, chercher l'erreur
dans l'une des deux implémentations ; ne jamais recopier la réponse de l'API dans les fichiers attendus.
