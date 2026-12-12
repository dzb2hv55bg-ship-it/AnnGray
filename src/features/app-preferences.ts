import { useEffect, useSyncExternalStore } from 'react';
import { readAppPreferences, writeAppPreferences } from './store';

export type ThemeMode='system'|'light'|'dark';
export type DailyReminder={enabled:boolean;hour:number;minute:number};
export const defaultReminder:DailyReminder={enabled:false,hour:20,minute:0};
type Preferences={theme:ThemeMode; watermark:boolean; reminder?:DailyReminder};
const defaults:Preferences={theme:'system',watermark:false};
let current=defaults;
let hydrated:Promise<Preferences>|undefined;
let queue=Promise.resolve();
const listeners=new Set<()=>void>();

function subscribe(listener:()=>void) {
  listeners.add(listener);
  return ()=>{listeners.delete(listener);};
}
const snapshot=()=>current;
function publish(value:Preferences) {
  current=value;
  listeners.forEach(listener=>listener());
}

export function loadPreferences() {
  hydrated ??= readAppPreferences().then(raw=>{
    if (!raw) return current;
    const value=JSON.parse(raw) as Partial<Preferences>;
    const reminder=value.reminder;
    publish({
      theme:value.theme==='light'||value.theme==='dark'?value.theme:'system',
      watermark:value.watermark===true,
      reminder:reminder && Number.isInteger(reminder.hour) && reminder.hour>=0 && reminder.hour<24 &&
        Number.isInteger(reminder.minute) && reminder.minute>=0 && reminder.minute<60 ?
        {...reminder,enabled:reminder.enabled===true} : undefined,
    });
    return current;
  }).catch(()=>current);
  return hydrated;
}

export function savePreferences(patch:Partial<Preferences>) {
  const operation=queue.then(async()=>{
    await loadPreferences();
    const next={...current,...patch};
    await writeAppPreferences(JSON.stringify(next));
    publish(next);
  });
  queue=operation.catch(()=>undefined);
  return operation;
}

export function useAppPreferences() {
  useEffect(()=>{void loadPreferences();},[]);
  return useSyncExternalStore(subscribe,snapshot,()=>defaults);
}
