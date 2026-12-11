import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import { plannedMinutes } from './reminder-plan';

const prefix = 'momento-local-';
export async function remindersEnabled() {
  const requests = await Notifications.getAllScheduledNotificationsAsync();
  return requests.some(item => item.identifier.startsWith(prefix));
}
export async function setReminders(enabled: boolean) {
  if (enabled) {
    if (Platform.OS === 'android') await Notifications.setNotificationChannelAsync('momento-reminders', {
      name: 'Напоминания MOMENTO', importance: Notifications.AndroidImportance.DEFAULT,
    });
    if (!(await Notifications.requestPermissionsAsync()).granted) throw new Error('Permission required');
  }
  const previous = (await Notifications.getAllScheduledNotificationsAsync()).filter(item => item.identifier.startsWith(prefix));
  await Promise.all(previous.map(item => Notifications.cancelScheduledNotificationAsync(item.identifier)));
  if (!enabled) return;
  for (let offset = 0; offset < 7; offset++) {
    for (const [index, minute] of plannedMinutes().entries()) {
      const date = new Date();
      date.setDate(date.getDate() + offset);
      date.setHours(Math.floor(minute / 60), minute % 60, 0, 0);
      if (date.getTime() <= Date.now()) continue;
      await Notifications.scheduleNotificationAsync({
        identifier: prefix + date.getTime() + '-' + index,
        content: { title: 'MOMENTO', body: 'Сохрани этот момент' },
        trigger: { type: Notifications.SchedulableTriggerInputTypes.DATE, date, channelId: 'momento-reminders' },
      });
    }
  }
}
