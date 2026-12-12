import type { AvatarAccent } from './author-identity';
import type { FilmPreset } from './camera-presets';

export type Room = { id: number; name: string };
export type Moment = { id: number; uri: string; capturedAt: number; duration: number; roomId?: number | null; filterId?: FilmPreset; poster?: string; location?: string };
export type Profile = { name: string; bio: string; avatarColor?:AvatarAccent };
export type Capsule = { id: number; title: string; momentId: number; unlockAt: number };
