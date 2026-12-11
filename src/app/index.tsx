import { Clapperboard } from 'lucide-react-native';
import { useState } from 'react';
import { Text, useColorScheme, View } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Screen } from '../components/ui/screen';

const periods = ['Сегодня', 'Неделя', 'Всё время'] as const;
type Period = (typeof periods)[number];

const emptyTitle: Record<Period, string> = {
  'Сегодня': 'Сегодня пока нет моментов',
  'Неделя': 'За неделю пока нет моментов',
  'Всё время': 'Дневник пока пуст',
};

export default function DiaryScreen() {
  const [period, setPeriod] = useState<Period>('Сегодня');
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
        <View className="items-center gap-3 rounded-3xl bg-white px-6 py-10 dark:bg-night-surface">
          <View accessible={false} className="rounded-2xl bg-brand-soft p-4 dark:bg-slate-800">
            <Clapperboard size={28} color={dark ? '#9FC6FF' : '#1764C0'} />
          </View>
          <Text accessibilityRole="header" accessibilityLiveRegion="polite" className="text-center text-xl font-semibold text-ink dark:text-night-ink">
            {emptyTitle[period]}
          </Text>
          <Text className="text-center text-base text-muted dark:text-night-muted">
            Здесь будут твои сохранённые моменты.
          </Text>
        </View>
      </View>
    </Screen>
  );
}
