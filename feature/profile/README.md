# Profile feature

Owns the Profile tab: level, totals, Territory cards, the Achievements that are not about a Territory, stops by mode, and the app's own rows: crash and problem reports with their consent question, map and data credits, and the full progress reset. Progression values and the reset come from `ProgressionRepository` (never calculated locally), and transit data receive timestamps come from `DataAttributionRepository`. Journey history lives in `:feature:journey`.

A new Territory needs a line drawing in `TerritoryDrawings.kt`, by Territory ID. `TerritoryDrawingsTest` fails until it has one, and the app shows a map icon instead.
