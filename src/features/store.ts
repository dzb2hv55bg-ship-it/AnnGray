import type { Moment, Room } from './types';

const rooms: Room[] = [];
export async function listRooms() { return [...rooms]; }
export async function createRoom(name: string) { rooms.unshift({ id: rooms.length + 1, name }); }
export async function listMoments(): Promise<Moment[]> { return []; }
