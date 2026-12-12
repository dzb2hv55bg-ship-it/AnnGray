import { useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { Text, TextInput, View } from 'react-native';
import { Choice } from '../../components/ui/choice';
import { Section } from '../../components/ui/section';
import { createRoom, listRooms } from '../../features/store';
import type { Room } from '../../features/types';

export default function Rooms() {
  const router = useRouter();
  const [search, setSearch] = useState('');
  const [rooms, setRooms] = useState<Room[]>([]);
  const [name, setName] = useState('');
  const [error, setError] = useState(false);
  const [busy, setBusy] = useState(false);
  useEffect(() => { listRooms().then(setRooms).catch(() => setError(true)); }, []);
  async function save() {
    if (!name.trim() || busy) return;
    setBusy(true);
    setError(false);
    try {
      await createRoom(name.trim());
      setName('');
      setRooms(await listRooms());
    } catch { setError(true); }
    finally { setBusy(false); }
  }
  return <Section title="Комнаты">
    <Choice label="Открытые дневники и подписки" selected={false} onPress={() => router.push("/catalog")} />
    <Text className="text-muted dark:text-night-muted">Локальные черновики для будущих общих дневников.</Text>
    <View className="gap-3 rounded-3xl bg-paper p-4 dark:bg-night-surface">
      <TextInput className="min-h-12 rounded-xl border border-slate-400 px-3 text-ink dark:text-night-ink"
        accessibilityLabel="Название комнаты" placeholder="Название комнаты" placeholderTextColor="#727986"
        maxLength={60} value={name} onChangeText={setName} />
      <Choice label={busy ? 'Сохраняем…' : 'Создать черновик'} selected onPress={() => void save()} />
    </View>
    {error && <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">Возникла ошибка при работе с комнатами.</Text>}
    <TextInput className="min-h-12 rounded-xl border border-slate-400 px-3 text-ink dark:text-night-ink"
      accessibilityLabel="Поиск комнат" placeholder="Поиск комнат" placeholderTextColor="#727986" value={search} onChangeText={setSearch} />
    {rooms.filter(room => room.name.toLowerCase().includes(search.trim().toLowerCase())).map(room =>
      <Choice key={room.id} label={room.name} selected={false} onPress={() => router.push({ pathname:'/room',params:{id:String(room.id)} })} />)}
  </Section>;
}
