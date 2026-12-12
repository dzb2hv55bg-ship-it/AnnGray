import { useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { Text, TextInput, View } from 'react-native';
import { Field } from '../../components/ui/field';
import { Choice } from '../../components/ui/choice';
import { Section } from '../../components/ui/section';
import { roomRepository } from '../../features/room-repository';
import type { Room } from '../../features/types';

export default function Rooms() {
  const router = useRouter();
  const [search, setSearch] = useState('');
  const [rooms, setRooms] = useState<Room[]>([]);
  const [codeOpen,setCodeOpen]=useState(false);
  const [code,setCode]=useState('');
  const [name, setName] = useState('');
  const [error, setError] = useState(false);
  const [busy, setBusy] = useState(false);
  useEffect(() => { roomRepository.listRooms().then(setRooms).catch(() => setError(true)); }, []);
  async function save() {
    if (!name.trim() || busy) return;
    setBusy(true);
    setError(false);
    try {
      const id=await roomRepository.createRoom(name.trim());
      setName('');
      setRooms(await roomRepository.listRooms());
      router.push({pathname:'/room',params:{id:String(id)}});
    } catch { setError(true); }
    finally { setBusy(false); }
  }
  return <Section title="Комнаты">
    <Choice label="Открытые дневники и подписки" selected={false} onPress={() => router.push("/catalog")} />
    <View className="gap-3 rounded-3xl bg-paper p-4 dark:bg-night-surface">
      <TextInput className="min-h-12 rounded-xl border border-slate-400 px-3 text-ink dark:text-night-ink"
        accessibilityLabel="Название комнаты" placeholder="Название комнаты" placeholderTextColor="#727986"
        maxLength={60} value={name} onChangeText={setName} />
      <Choice label={busy ? 'Сохраняем…' : 'Создать комнату'} selected onPress={() => void save()} />
    </View>
    <View className="self-start"><Choice label={codeOpen?'Скрыть поле кода':'Открыть по коду'} selected={false} onPress={()=>setCodeOpen(value=>!value)} /></View>
    {codeOpen && <View className="gap-2">
      <Field accessibilityLabel="Код комнаты" placeholder="Код комнаты" autoCapitalize="none" maxLength={36} value={code} onChangeText={setCode} />
      <View className="self-start"><Choice label="Открыть комнату" selected={false} onPress={()=>{
        const invite=code.trim();
        if (invite) router.push({pathname:'/room',params:{invite}});
      }} /></View>
    </View>}
    {error && <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">Возникла ошибка при работе с комнатами.</Text>}
    <TextInput className="min-h-12 rounded-xl border border-slate-400 px-3 text-ink dark:text-night-ink"
      accessibilityLabel="Поиск комнат" placeholder="Поиск комнат" placeholderTextColor="#727986" value={search} onChangeText={setSearch} />
    {rooms.filter(room => room.name.toLowerCase().includes(search.trim().toLowerCase())).map(room =>
      <Choice key={room.id} label={room.name} selected={false} onPress={() => router.push({ pathname:'/room',params:{id:String(room.id)} })} />)}
  </Section>;
}
