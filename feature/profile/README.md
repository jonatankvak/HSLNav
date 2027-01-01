# Profile feature

Owns the Profile tab: level, XP, discoveries, Mode Stop Catalog and Territory progress, Achievements, and the app's own rows: crash and problem reports with their consent question, map and data credits, and the full progress reset. Progression values and the reset come from `ProgressionRepository` (never calculated locally), and transit data receive timestamps come from `DataAttributionRepository`. Journey history lives in `:feature:journey`.
