import { Play } from 'lucide-react-native';
import { Image, Pressable, ScrollView, Text, View } from 'react-native';
import type { Moment } from '../../features/types';

export function MomentStrip({ moments, onOpen, large = false }: {
  moments: Moment[];
  onOpen: (id: number) => void;
  large?: boolean;
}) {
  const size = large ? 'w-40' : 'w-28';
  return <ScrollView horizontal showsHorizontalScrollIndicator={false}>
    <View className="flex-row gap-2">
      {moments.map(moment => {
        const time = new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit', minute:'2-digit'});
        return <Pressable key={moment.id} onPress={() => onOpen(moment.id)} accessibilityRole="button"
          accessibilityLabel={'Открыть момент ' + time}
          className={size + ' aspect-[4/5] items-center justify-center overflow-hidden rounded-3xl bg-night-surface active:opacity-80'}>
          {moment.poster ? <Image source={{uri:moment.poster}} resizeMode="cover" style={{width:'100%',height:'100%'}} />
            : <Play color="white" size={20} />}
          <Text className="absolute bottom-2 left-2 rounded-full bg-graphite/80 px-2 py-1 text-xs text-white">{time}</Text>
        </Pressable>;
      })}
    </View>
  </ScrollView>;
}
