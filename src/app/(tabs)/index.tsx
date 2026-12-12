import { MomentStrip } from '../../components/ui/moment-strip';
import colors from '../../features/colors.json';
import { useFocusEffect, useRouter } from 'expo-router';
import { listMoments } from '../../features/store';
import type { Moment } from '../../features/types';
import { icons } from '../../features/icons';
import { useCallback, useState } from 'react';
import { Text, useColorScheme, View } from 'react-native';
import { Choice } from '../../components/ui/choice';
import { Screen } from '../../components/ui/screen';

const periods = ['Сегодня', 'Неделя', 'Всё время'] as const;
type Period = (typeof periods)[number];

const emptyTitle: Record<Period, string> = {
  'Сегодня': 'Сегодня пока нет моментов',
  'Неделя': 'За неделю пока нет моментов',
  'Всё время': 'Дневник пока пуст',
};

export default function DiaryScreen() {
  const [period, setPeriod] = useState<Period>('Сегодня');
  const router = useRouter();
  const [moments, setMoments] = useState<Moment[]>([]);
  const [failed, setFailed] = useState(false);
  useFocusEffect(useCallback(() => {
    let active = true;
    listMoments().then(items => { if (active) { setFailed(false); setMoments(items); } })
      .catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, []));
  const start = new Date();
  start.setHours(0, 0, 0, 0);
  if (period === 'Неделя') start.setDate(start.getDate() - 6);
  const days = [...new Set(moments.filter(item => period === 'Всё время' || item.capturedAt >= start.getTime())
    .map(item => new Date(item.capturedAt).toDateString()))];
  const dark = useColorScheme() === 'dark';

  return (
    <Screen>
      <View className="mx-auto w-full max-w-xl gap-6 px-5 pb-8 pt-4">
        <Text className="text-sm font-bold tracking-widest text-brand dark:text-night-brand">MOMENTO</Text>
        <View className="gap-2">
          <Text accessibilityRole="header" className="text-4xl font-bold text-ink dark:text-night-ink">
            Мой дневник
          </Text>
          <Text className="text-base text-muted dark:text-night-muted">
            Короткие видео из твоей жизни, собранные по дням.
          </Text>
        </View>
        <View className="flex-row flex-wrap gap-2">
          {periods.map((option) => (
            <Choice key={option} label={option} selected={period === option} onPress={() => setPeriod(option)} />
          ))}
        </View>
        {days.length ? days.map(day => <View key={day} className="gap-2">
          <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">
            {new Date(day).toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' })}
          </Text>
          <MomentStrip moments={moments.filter(item => new Date(item.capturedAt).toDateString() === day)}
            onOpen={id => router.push({ pathname: '/player', params: { day, clip: String(id) } })} />
        </View>) :
        <View className="items-center gap-3 rounded-3xl bg-paper px-6 py-10 dark:bg-night-surface">
          <View accessible={false} className="rounded-2xl bg-brand-soft p-4 dark:bg-slate-800">
            <icons.Clapperboard size={28} color={dark ? colors['night-brand'] : colors.brand} />
          </View>
          <Text accessibilityRole="header" accessibilityLiveRegion="polite" className="text-center text-xl font-semibold text-ink dark:text-night-ink">
            {failed ? 'Не удалось открыть дневник' : emptyTitle[period]}
          </Text>
          <Text className="text-center text-base text-muted dark:text-night-muted">
            Здесь будут твои сохранённые моменты.
          </Text>
        </View>}
      </View>
    </Screen>
  );
}
