export type Room = { id: number; name: string };
export type Moment = { id: number; uri: string; capturedAt: number; duration: number; roomId?: number | null; poster?: string; location?: string };
export type Profile = { name: string; bio: string };
export type Capsule = { id: number; title: string; momentId: number; unlockAt: number };
