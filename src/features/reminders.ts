import { savePreferences, type DailyReminder } from './app-preferences';

export async function initializeDailyReminder() {
  // The browser stores preferences locally; OS notifications run on mobile.
}
export function configureDailyReminder(reminder:DailyReminder) {
  return savePreferences({reminder});
}
