export async function remindersEnabled() { return false; }
export async function setReminders(_enabled: boolean) { throw new Error('Device required'); }
