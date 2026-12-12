import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import { defaultReminder, loadPreferences, savePreferences, type DailyReminder } from './app-preferences';

const prefix='momento-daily-';
const legacy='momento-local-';
let pending=Promise.resolve();

function serialize(action:()=>Promise<void>) {
  const operation=pending.then(action);
  pending=operation.catch(()=>undefined);
  return operation;
}

async function applySchedule(reminder:DailyReminder, requestPermission:boolean) {
  const requests=(await Notifications.getAllScheduledNotificationsAsync())
    .filter(item=>item.identifier.startsWith(prefix)||item.identifier.startsWith(legacy));
  if (!reminder.enabled) {
    await Promise.all(requests.map(item=>Notifications.cancelScheduledNotificationAsync(item.identifier)));
    return;
  }
  if (Platform.OS==='android') await Notifications.setNotificationChannelAsync('momento-reminders',{
    name:'Напоминания MOMENTO',importance:Notifications.AndroidImportance.DEFAULT,
  });
  const permission=await Notifications.getPermissionsAsync();
  if (!permission.granted && (!requestPermission || !(await Notifications.requestPermissionsAsync()).granted)) {
    throw new Error('Разреши уведомления в настройках устройства.');
  }
  const identifier=prefix+reminder.hour+'-'+reminder.minute;
  if (!requests.some(item=>item.identifier===identifier)) {
    await Notifications.scheduleNotificationAsync({
      identifier,
      content:{title:'MOMENTO',body:'Сохрани несколько секунд сегодняшнего дня.'},
      trigger:{type:Notifications.SchedulableTriggerInputTypes.DAILY,hour:reminder.hour,minute:reminder.minute,channelId:'momento-reminders'},
    });
  }
  await Promise.all(requests.filter(item=>item.identifier!==identifier)
    .map(item=>Notifications.cancelScheduledNotificationAsync(item.identifier)));
}

export function configureDailyReminder(reminder:DailyReminder) {
  return serialize(async()=>{
    await applySchedule(reminder,true);
    await savePreferences({reminder});
  });
}

export function initializeDailyReminder() {
  return serialize(async()=>{
    const {reminder}=await loadPreferences();
    if (reminder) {await applySchedule(reminder,false);return;}
    const requests=await Notifications.getAllScheduledNotificationsAsync();
    if (requests.some(item=>item.identifier.startsWith(legacy)||item.identifier.startsWith(prefix))) {
      const replacement={...defaultReminder,enabled:true};
      await applySchedule(replacement,false);
      await savePreferences({reminder:replacement});
    }
  });
}
