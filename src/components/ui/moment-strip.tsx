import { Image, Pressable, Text, View } from 'react-native';
import type { Moment } from '../../features/types';

export function MomentStrip({ moments, onOpen }: { moments: Moment[]; onOpen: (id: number) => void }) {
  return <View className="flex-row flex-wrap gap-2">
    {moments.map(moment => <Pressable key={moment.id} onPress={() => onOpen(moment.id)} accessibilityRole="button"
      accessibilityLabel={'Открыть момент ' + new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit', minute:'2-digit'})}
      className="h-24 w-[30%] overflow-hidden rounded-xl bg-night-surface">
      {moment.poster && <Image source={{uri:moment.poster}} resizeMode="cover" style={{width:'100%',height:'100%'}} />}
      <Text className="absolute bottom-1 right-1 rounded bg-graphite px-1 text-xs text-white">{moment.duration.toFixed(1)} с</Text>
    </Pressable>)}
  </View>;
}
