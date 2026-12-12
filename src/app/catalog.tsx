import { useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { Text, View } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Field } from '../components/ui/field';
import { Section } from '../components/ui/section';
import { useAccount } from '../features/account';
import { api, apiAvailable, segment, type RemoteRoom, type User } from '../features/api';

type Catalog = {items:RemoteRoom[]; rooms:RemoteRoom[]; authors:User[]};
const initial: Catalog = {items:[], rooms:[], authors:[]};

export default function CatalogScreen() {
  const account = useAccount();
  const router = useRouter();
  const owner = account.session?.user.id;
  const [values, setValues] = useState(initial);
  const [query, setQuery] = useState('');
  const [invite, setInvite] = useState('');
  const [tab, setTab] = useState<'public'|'following'>('public');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(false);
  const [reload, setReload] = useState(0);
  const [notice, setNotice] = useState('');
  useEffect(() => {
    setValues(initial);
    if (!apiAvailable || !account.ready) return;
    let active = true;
    const controller = new AbortController();
    setLoading(true);
    const task = setTimeout(async () => {
      try {
        const token = owner ? await account.accessToken() : undefined;
        const {items} = await api<{items:RemoteRoom[]}>('/v1/discovery/spaces?q='+segment(query.trim()),'GET',undefined,token,controller.signal);
        const subscriptions = token ? await api<{rooms:RemoteRoom[]; authors:User[]}>('/v1/me/subscriptions','GET',undefined,token,controller.signal) : initial;
        if (active) setValues({items,rooms:subscriptions.rooms,authors:subscriptions.authors});
      } catch {
        if (active) setNotice('Не удалось обновить каталог.');
      } finally { if (active) setLoading(false); }
    }, 250);
    return () => {active = false; clearTimeout(task); controller.abort();};
  }, [query, reload, owner, account.ready, account.accessToken]);
  async function change(path:string, method:string, body?:object) {
    if (busy) return;
    if (!owner) {router.push('/account');return;}
    setBusy(true);setNotice('');
    try {
      await api(path,method,body,await account.accessToken());
      setReload(value => value + 1);
      setNotice('Готово.');
      if (path.startsWith('/v1/invites/')) setInvite('');
    } catch (error) {setNotice(error instanceof Error ? error.message : 'Не удалось сохранить изменение.');}
    finally {setBusy(false);}
  }
  const visible = tab === 'public' ? values.items : values.rooms;
  return <Section title="Каталог дневников">
    <Choice label="Назад" selected={false} onPress={() => router.canGoBack() ? router.back() : router.replace('/(tabs)/rooms')} />
    {apiAvailable ? <>
      <View className="flex-row gap-2">
        <Choice chip label="Открытые" selected={tab === 'public'} onPress={() => setTab('public')} />
        <Choice chip label="Подписки" selected={tab === 'following'} onPress={() => setTab('following')} />
      </View>
      {tab === 'public' && <Field accessibilityLabel="Поиск открытых дневников" placeholder="Поиск по названию" maxLength={80} value={query} onChangeText={setQuery} />}
      {loading && <Text className="text-muted dark:text-night-muted">Обновляем каталог…</Text>}
      {!loading && visible.length === 0 && <Text className="text-muted dark:text-night-muted">{tab === 'following' && !owner ? 'Войди, чтобы посмотреть подписки.' : 'Дневники не найдены.'}</Text>}
      {!loading && visible.map(room => {
        const followed = values.rooms.some(item => item.id === room.id);
        const path = '/v1/spaces/'+segment(room.id);
        const authorFollowed = values.authors.some(item => item.id === room.owner_id);
        return <View key={room.id} className="gap-2 rounded-3xl bg-paper p-4 dark:bg-night-surface">
          <Text className="text-lg font-semibold text-ink dark:text-night-ink">{room.name}</Text>
          {!!room.description && <Text className="text-muted dark:text-night-muted">{room.description}</Text>}
          <Choice label={followed ? 'Отписаться от дневника' : 'Подписаться на дневник'} selected={followed} onPress={() => void change(path+'/subscription',followed?'DELETE':'PUT')} />
          {room.owner_id && room.owner_id !== owner && <Choice label={authorFollowed ? 'Отписаться от автора' : 'Подписаться на автора'} selected={authorFollowed}
            onPress={() => void change('/v1/authors/'+segment(room.owner_id!)+'/subscription',authorFollowed?'DELETE':'PUT')} />}
          {tab === 'public' && !room.isMember && !room.requestPending && <Choice label="Вступить" selected={false} onPress={() => void change(path+'/join','POST',{})} />}
          {room.requestPending && <Text className="text-muted dark:text-night-muted">Заявка на рассмотрении</Text>}
        </View>;
      })}
      {tab === 'following' && values.authors.map(author => <Choice key={author.id} label={'Отписаться · '+author.display_name} selected={false}
        onPress={() => void change('/v1/authors/'+segment(author.id)+'/subscription','DELETE')} />)}
      {!!notice && <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{notice}</Text>}
      <Field accessibilityLabel="Код приглашения" placeholder="Код приглашения" autoCapitalize="none" maxLength={64} value={invite} onChangeText={setInvite} />
      <Choice label="Принять приглашение" selected={false} onPress={() => {
        const code = invite.trim();
        if (!/^[A-Za-z0-9_-]{40,64}$/.test(code)) {setNotice('Проверь код приглашения.');return;}
        void change('/v1/invites/'+segment(code)+'/accept','POST',{});
      }} />
      <Choice label="Обновить" selected={false} onPress={() => {setNotice('');setReload(value => value + 1);}} />
    </> : <Text className="text-muted dark:text-night-muted">Для каталога нужен настроенный сервер MOMENTO.</Text>}
  </Section>;
}
