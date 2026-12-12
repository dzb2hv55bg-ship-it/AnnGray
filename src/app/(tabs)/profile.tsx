import { useCallback, useEffect, useState } from 'react';
import { useFocusEffect, useRouter } from 'expo-router';
import { Field } from '../../components/ui/field';
import { useAccount } from '../../features/account';
import { listMoments, readProfile, writeProfile } from '../../features/store';
import { Platform, Text, View } from 'react-native';
import { Choice } from '../../components/ui/choice';
import { Section } from '../../components/ui/section';
import { remindersEnabled, setReminders } from '../../features/reminders';

export default function Profile() {
  const router = useRouter();
  const account = useAccount();
  const [name, setName] = useState('');
  const [bio, setBio] = useState('');
  const [profileReady, setProfileReady] = useState(false);
  const [message, setMessage] = useState('');
  const [stats, setStats] = useState({total:0, days:0, seconds:0, streak:0, year:0});
  useFocusEffect(useCallback(() => {
    let active = true;
    readProfile().then(profile => {
      if (active) { setName(profile.name); setBio(profile.bio); setProfileReady(true); }
    }).catch(() => { if (active) setMessage('Не удалось прочитать профиль.'); });
    listMoments().then(moments => {
      if (!active) return;
      const days = new Set(moments.map(moment => new Date(moment.capturedAt).toDateString()));
      const day = new Date();
      const year = day.getFullYear();
      if (!days.has(day.toDateString())) day.setDate(day.getDate()-1);
      let streak = 0;
      while (days.has(day.toDateString())) { streak++; day.setDate(day.getDate()-1); }
      setStats({total:moments.length, days:days.size, seconds:Math.round(moments.reduce((sum, moment) => sum + moment.duration, 0)),
        streak, year:moments.filter(moment => new Date(moment.capturedAt).getFullYear() === year).length});
    }).catch(() => { if (active) setMessage('Не удалось прочитать статистику.'); });
    return () => { active = false; };
  }, []));
  const [enabled, setEnabled] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(false);
  useEffect(() => { remindersEnabled().then(setEnabled).catch(() => setError(true)); }, []);
  return <Section title="Профиль">
    <View className="gap-3">
      <Text className="text-muted dark:text-night-muted">{account.session?.user.display_name ?? 'Гостевой режим'}</Text>
      <Choice label={account.session ? 'Способы входа' : 'Войти или продолжить как гость'} selected={false} onPress={() => router.push('/account')} />
      <Field accessibilityLabel="Имя на устройстве" value={name} onChangeText={setName} placeholder="Имя на устройстве" maxLength={60} editable={profileReady} />
      <Field accessibilityLabel="Описание" value={bio} onChangeText={setBio} placeholder="О себе" maxLength={240} multiline editable={profileReady} />
      <Choice label="Сохранить локальный профиль" selected={false} onPress={() => {
        if (profileReady) void writeProfile({name:name.trim(),bio:bio.trim()}).then(() => setMessage('Профиль сохранён на устройстве.')).catch(() => setMessage('Не удалось сохранить профиль.'));
      }} />
      {!!message && <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{message}</Text>}
      <Text className="text-ink dark:text-night-ink">Жизнь в секундах · {stats.seconds} с</Text>
      <Text className="text-muted dark:text-night-muted">Моменты: {stats.total} · Дни: {stats.days} · Серия: {stats.streak}</Text>
      <Text className="text-ink dark:text-night-ink">Год в моментах · {stats.year}</Text>
      {stats.total > 0 && <Text className="text-muted dark:text-night-muted">Достижение · Первый момент</Text>}
      {stats.days >= 7 && <Text className="text-muted dark:text-night-muted">Достижение · Семь дней с моментами</Text>}
      <Choice label="Капсулы времени" selected={false} onPress={() => router.push('/capsules')} />
    </View>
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
