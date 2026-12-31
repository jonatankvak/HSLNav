# Profile feature

Owns the Profile tab: level, XP, discoveries, Mode Stop Catalog and Territory progress, Achievements, data and map credits, and the full progress reset. Progression values and the reset come from `ProgressionRepository` (never calculated locally), and transit data receive timestamps come from `DataAttributionRepository`. Journey history lives in `:feature:journey`.
