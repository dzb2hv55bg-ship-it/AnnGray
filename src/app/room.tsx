import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { Text, View } from 'react-native';
import { MomentStrip } from '../components/ui/moment-strip';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { listMoments, listRooms } from '../features/store';
import type { Moment, Room } from '../features/types';

export default function RoomScreen() {
  const router = useRouter();
  const {id} = useLocalSearchParams<{id: string}>();
  const [room, setRoom] = useState<Room>();
  const [clips, setClips] = useState<Moment[]>([]);
  const [failed, setFailed] = useState(false);
  useFocusEffect(useCallback(() => {
    let active = true;
    Promise.all([listRooms(), listMoments()]).then(([rooms, moments]) => {
      if (!active) return;
      setRoom(rooms.find(item => String(item.id) === id));
      setClips(moments.filter(item => String(item.roomId) === id).reverse());
    }).catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, [id]));
  return <Section title={room?.name ?? 'Комната'}>
    <View className="self-start"><Choice label="Назад" selected={false} onPress={() => router.canGoBack() ? router.back() : router.replace('/rooms')} /></View>
    {failed ? <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">Не удалось открыть комнату.</Text> :
      clips.length ? <MomentStrip moments={clips} large
      onOpen={clip => router.push({pathname:'/player',params:{room:id,clip:String(clip)}})} /> :
      <Text className="text-ink dark:text-night-ink">В комнате пока нет клипов.</Text>}
  </Section>;
}
