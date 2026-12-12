import { useColorScheme } from 'nativewind';
import { MomentStrip } from '../../components/ui/moment-strip';
import colors from '../../features/colors.json';
import { useFocusEffect, useRouter } from 'expo-router';
import { listMoments } from '../../features/store';
import type { Moment } from '../../features/types';
import { icons } from '../../features/icons';
import { useCallback, useState } from 'react';
import { Pressable, ScrollView, Text, View } from 'react-native';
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
  const [selectedDate, setSelectedDate] = useState<string>();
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
  const byDay = new Map<string, Moment[]>();
  for (const moment of moments) {
    if (period !== 'Всё время' && moment.capturedAt < start.getTime()) continue;
    const day = new Date(moment.capturedAt).toDateString();
    const clips = byDay.get(day);
    if (clips) clips.push(moment);
    else byDay.set(day, [moment]);
  }
  const dates = Array.from({length: 7}, (_, index) => {
    const date = new Date(start);
    date.setDate(start.getDate() + index);
    return date;
  });
  const days = [...byDay.keys()].filter(day => !selectedDate || selectedDate === day);
  const dark = useColorScheme().colorScheme === 'dark';

  return (
    <Screen>
      <View className="mx-auto w-full max-w-xl gap-6 px-5 pb-8 pt-4">
        <View className="flex-row flex-wrap items-center justify-between gap-2">
          <Text accessibilityRole="header" className="text-4xl font-bold text-ink dark:text-night-ink">Мой дневник</Text>
          <Pressable accessibilityRole="button" accessibilityLabel="Профиль и настройки" onPress={()=>router.navigate('/profile')}
            className="h-12 w-12 items-center justify-center rounded-full bg-paper dark:bg-night-surface">
            <icons.UserRound size={22} color={dark?colors['night-brand']:colors.brand} />
          </Pressable>
        </View>
        <View className="flex-row flex-wrap gap-2">
          {periods.map((option) => (
            <Choice chip key={option} label={option} selected={period === option} onPress={() => {setPeriod(option); setSelectedDate(undefined);}} />
          ))}
        </View>
        {period === 'Неделя' && <ScrollView horizontal showsHorizontalScrollIndicator={false}>
          <View className="flex-row gap-0.5">
            {dates.map(date => {
              const key = date.toDateString();
              const selected = selectedDate === key;
              const count = byDay.get(key)?.length ?? 0;
              return <Pressable key={key} accessibilityRole="button" accessibilityState={{selected}}
                accessibilityLabel={date.toLocaleDateString('ru-RU', {day:'numeric', month:'long', weekday:'long'}) + ' · ' + count}
                onPress={() => setSelectedDate(selected ? undefined : key)}
                className={'min-h-12 min-w-11 items-center justify-center rounded-2xl px-2 py-2 ' + (selected ? 'bg-chip-active dark:bg-night-chip-active' : 'bg-brand-soft dark:bg-night-chip')}>
                <Text className={selected ? "text-xs text-ink dark:text-night-ink" : "text-xs text-muted dark:text-night-muted"}>{date.toLocaleDateString('ru-RU', {weekday:'short'})}</Text>
                <Text className={'font-semibold ' + (selected ? 'text-on-brand dark:text-night-ink' : count ? 'text-ink dark:text-night-brand' : 'text-ink dark:text-night-ink')}>{date.getDate()}</Text>
              </Pressable>;
            })}
          </View>
        </ScrollView>}
        {period === 'Неделя' && byDay.size > 0 && <View className="self-start">
          <Choice label="Смотреть неделю" selected={false} onPress={() => router.push({
            pathname:'/player', params:{ recap:'week', from:String(start.getTime()) },
          })} />
        </View>}
        {days.length ? days.map(day => <View key={day} className="gap-2">
          <View className="flex-row flex-wrap items-center justify-between gap-2">
            <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">
              {new Date(day).toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' })}
            </Text>
            <Choice label="Смотреть день" selected={false} onPress={() => router.push({pathname:'/player',params:{day,recap:'day'}})} />
          </View>
          <MomentStrip moments={byDay.get(day) ?? []}
            onOpen={id => router.push({ pathname: '/player', params: { day, clip: String(id) } })} />
        </View>) :
        <View className="items-center gap-3 rounded-3xl bg-paper px-6 py-10 dark:bg-night-surface">
          <View accessible={false} className="rounded-2xl bg-brand-soft p-4 dark:bg-night-chip">
            <icons.Clapperboard size={28} color={dark ? colors['night-brand'] : colors.brand} />
          </View>
          <Text accessibilityRole="header" accessibilityLiveRegion="polite" className="text-center text-xl font-semibold text-ink dark:text-night-ink">
            {failed ? 'Не удалось открыть дневник' : selectedDate ? 'За этот день нет моментов' : emptyTitle[period]}
          </Text>
          {!failed && <Choice label="Открыть камеру" selected onPress={() => router.navigate('/camera')} />}
        </View>}
      </View>
    </Screen>
  );
}
