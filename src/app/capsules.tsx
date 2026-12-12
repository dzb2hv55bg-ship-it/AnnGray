import { useFocusEffect, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { Text } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Field } from '../components/ui/field';
import { Section } from '../components/ui/section';
import { createCapsule, listCapsules, listMoments } from '../features/store';
import type { Capsule, Moment } from '../features/types';

export default function Capsules() {
  const router = useRouter();
  const [capsules, setCapsules] = useState<Capsule[]>([]);
  const [moments, setMoments] = useState<Moment[]>([]);
  const [selected, setSelected] = useState<number>();
  const [title, setTitle] = useState('');
  const [date, setDate] = useState('');
  const [notice, setNotice] = useState('');
  const [saving, setSaving] = useState(false);
  useFocusEffect(useCallback(() => {
    let active = true;
    Promise.all([listCapsules(), listMoments()]).then(([saved, clips]) => {
      if (active) { setCapsules(saved); setMoments(clips); }
    }).catch(() => { if (active) setNotice('Не удалось открыть капсулы.'); });
    return () => { active = false; };
  }, []));
  async function save() {
    const unlock = new Date(date + 'T00:00:00');
    const parts = date.split('-').map(Number);
    if (!selected || !title.trim() || !/^\d{4}-\d{2}-\d{2}$/.test(date) || unlock.getFullYear() !== parts[0] ||
      unlock.getMonth() + 1 !== parts[1] || unlock.getDate() !== parts[2] || unlock.getTime() <= Date.now()) {
      setNotice('Выбери момент, введи название и будущую дату.');
      return;
    }
    setSaving(true);
    try {
      await createCapsule(title.trim(), selected, unlock.getTime());
      setCapsules(await listCapsules());
      setTitle(''); setDate(''); setSelected(undefined); setNotice('');
    } catch { setNotice('Не удалось сохранить капсулу.'); }
    finally { setSaving(false); }
  }
  return <Section title="Капсулы времени">
    {capsules.map(item => item.unlockAt <= Date.now()
      ? <Choice key={item.id} label={item.title} selected={false} onPress={() => router.push({pathname:'/player',params:{capsule:String(item.id)}})} />
      : <Text key={item.id} className="text-muted dark:text-night-muted">{item.title} · откроется {new Date(item.unlockAt).toLocaleDateString('ru-RU')}</Text>)}
    <Text className="text-ink dark:text-night-ink">Новая капсула</Text>
    {moments.length === 0 && <Text className="text-muted dark:text-night-muted">Сними первый момент, чтобы создать капсулу.</Text>}
    {moments.slice(0, 12).map(moment => <Choice key={moment.id} label={new Date(moment.capturedAt).toLocaleString('ru-RU')}
      selected={selected === moment.id} onPress={() => setSelected(moment.id)} />)}
    <Field accessibilityLabel="Название капсулы" value={title} onChangeText={setTitle} maxLength={60} placeholder="Название" />
    <Field accessibilityLabel="Дата открытия" value={date} onChangeText={setDate} maxLength={10} placeholder="ГГГГ-ММ-ДД" />
    <Choice label={saving ? 'Сохраняем…' : 'Создать капсулу'} selected onPress={() => { if (!saving) void save(); }} />
    {!!notice && <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{notice}</Text>}
  </Section>;
}
