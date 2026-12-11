import { useEffect, useState } from 'react';
import { Platform, Text, View } from 'react-native';
import { Choice } from '../../components/ui/choice';
import { Section } from '../../components/ui/section';
import { remindersEnabled, setReminders } from '../../features/reminders';

export default function Profile() {
  const [enabled, setEnabled] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(false);
  useEffect(() => { remindersEnabled().then(setEnabled).catch(() => setError(true)); }, []);
  return <Section title="Профиль">
    <View className="gap-3 rounded-3xl bg-paper p-5 dark:bg-night-surface">
      <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">Напоминания</Text>
      <Text className="text-muted dark:text-night-muted">5 запланированных напоминаний с 09:00 до 21:00. Между ними минимум 45 минут.</Text>
      <Text className="text-muted dark:text-night-muted">При включении создаётся график на ближайшие 7 дней.</Text>
      {Platform.OS === 'web' ? <Text className="text-muted dark:text-night-muted">Уведомления доступны в Android и iOS.</Text> :
        <Choice label={busy ? 'Обновляем…' : enabled ? 'Выключить напоминания' : 'Включить напоминания'} selected={enabled} onPress={() => {
          if (busy) return;
          setBusy(true);
          setError(false);
          setReminders(!enabled).then(() => setEnabled(!enabled)).catch(() => setError(true)).finally(() => setBusy(false));
        }} />}
      {error && <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">Не удалось обновить график. Проверь разрешение на уведомления.</Text>}
    </View>
  </Section>;
}
