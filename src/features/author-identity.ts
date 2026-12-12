export const avatarAccents = {
  blue: {label:'Песочный',background:'#F2E2CF',foreground:'#2E2415'},
  sage: {label:'Шалфей',background:'#DFEDE4',foreground:'#27583F'},
  clay: {label:'Глиняный',background:'#F5E3D8',foreground:'#82422B'},
  plum: {label:'Сливовый',background:'#F0E3EF',foreground:'#69436A'},
} as const;

export type AvatarAccent=keyof typeof avatarAccents;
export function avatarAccent(value:unknown):AvatarAccent {
  return typeof value==='string' && Object.hasOwn(avatarAccents,value)?value as AvatarAccent:'blue';
}
