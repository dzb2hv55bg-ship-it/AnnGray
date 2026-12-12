let session: string | null = null;
export async function readSession() { return session; }
export async function saveSession(value: string) { session = value; }
export async function eraseSession() { session = null; }
