import { FlatList, Pressable, Text, View } from 'react-native';
import type { ReactNode } from 'react';

import { FilmFrame } from './film-frame';
import { MomentPoster } from './moment-poster';
import type { Moment } from '../../features/types';

export function MomentStrip({ moments, onOpen, large = false, footer }: {
  moments: Moment[];
  onOpen: (id: number) => void;
  large?: boolean;
  footer?: (moment:Moment) => ReactNode;
}) {
  const size = large ? 'w-40' : 'w-28';
  return <FlatList horizontal showsHorizontalScrollIndicator={false} data={moments}
    initialNumToRender={3} maxToRenderPerBatch={3} windowSize={3}
    contentContainerStyle={{gap:8}} keyExtractor={moment => String(moment.id)}
    renderItem={({item:moment}) => {
      const time = new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit', minute:'2-digit'});
      return <View className={size}><Pressable onPress={() => onOpen(moment.id)} accessibilityRole="button"
        accessibilityLabel={'Открыть момент ' + time}
        className={'w-full aspect-[4/5] items-center justify-center overflow-hidden rounded-3xl bg-night-surface active:opacity-80'}>
        <FilmFrame filterId={moment.filterId}>
          <MomentPoster key={moment.uri} poster={moment.poster} uri={moment.uri} />
        </FilmFrame>
        <Text className="absolute bottom-2 left-2 rounded-full bg-graphite/80 px-2 py-1 text-xs text-white">{time}</Text>
      </Pressable>{footer?.(moment)}</View>;
    }} />;
}
