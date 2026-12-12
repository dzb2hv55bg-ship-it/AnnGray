import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { Text } from 'react-native';
import { MomentStrip } from '../components/ui/moment-strip';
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
    <Text className="text-muted dark:text-night-muted">{failed ? 'Не удалось открыть комнату' : 'Серия моментов'}</Text>
    {clips.length ? <MomentStrip moments={clips}
      onOpen={clip => router.push({pathname:'/player',params:{room:id,clip:String(clip)}})} /> :
      <Text className="text-ink dark:text-night-ink">В комнате пока нет клипов.</Text>}
  </Section>;
}
