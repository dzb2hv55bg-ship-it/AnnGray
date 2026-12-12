import type { Capsule, Moment, Profile, Room } from './types';

const rooms: Room[] = [];
const capsules: Capsule[] = [];
const demoMoments: Moment[] = [];
let nextDemoId = -1;
let profile: Profile = {name:'',bio:''};
const fixture = process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS === '1' ?
  (globalThis as typeof globalThis & { __momentoPreview?: { rooms: Room[]; moments: Moment[] } }).__momentoPreview : undefined;
export async function listRooms() { return [...(fixture?.rooms ?? []), ...rooms]; }
export async function createRoom(name: string) { rooms.unshift({ id: rooms.length + 100, name }); }
export async function listMoments(): Promise<Moment[]> { return [...demoMoments, ...(fixture?.moments ?? [])]; }
export function saveDemoMoment(moment: Omit<Moment, 'id' | 'uri'>) {
  if (process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS === '1') demoMoments.unshift({ ...moment, id:nextDemoId--, uri:'' });
}
export async function readProfile() { return profile; }
export async function writeProfile(value: Profile) { profile = value; }
export async function listCapsules() { return [...capsules]; }
export async function createCapsule(title: string, momentId: number, unlockAt: number) {
  if (unlockAt <= Date.now() || !(await listMoments()).some(moment => moment.id === momentId)) throw new Error('Invalid capsule');
  capsules.push({id:capsules.length + 1,title,momentId,unlockAt});
}
