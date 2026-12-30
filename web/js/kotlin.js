// Facade over the Kotlin Multiplatform module in /shared, compiled to ./shared/shared.mjs
// (`./gradlew :shared:buildWeb`). The Android app uses the same code on the JVM.
import * as K from './shared/shared.mjs';

export const StudyStatus = K.StudyStatus;
export const Defaults = K.Defaults.getInstance();
export const FlagReasons = K.FlagReasons.getInstance();
export const StudyRules = K.StudyRules.getInstance();
export const Rewards = K.Rewards.getInstance();
export const LockRules = K.LockRules.getInstance();
export const AlbumPaths = K.AlbumPaths.getInstance();
export const AnkiNotes = K.AnkiNotes.getInstance();
export const CardDocument = K.CardDocument.getInstance();
export const SeedData = K.SeedData.getInstance();
export const Palette = K.Palette.getInstance();

/** StudyStatus for a stored name, e.g. "WRONG". */
export const status = (name) => K.StudyStatus.valueOf(name);

/** Statuses shown in count bars and filters (everything but FLAGGED), in draw order. */
export const COUNTED_STATUSES = K.StudyStatus.values()
  .filter((s) => s !== K.StudyStatus.FLAGGED)
  .sort((a, b) => a.drawPriority - b.drawPriority);
