import { useState } from 'react';
import { Text, View } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Field } from '../components/ui/field';
import { Section } from '../components/ui/section';
import { useAccount } from '../features/account';
import { api, apiAvailable, type Tokens } from '../features/api';

export default function AccountScreen() {
  const account = useAccount();
  const [type, setType] = useState<'EMAIL'|'PHONE'>('EMAIL');
  const [contact, setContact] = useState('');
  const [challenge, setChallenge] = useState<{id:string;owner?:string}|null>(null);
  const [code, setCode] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit() {
    if (!account.ready || busy || (!challenge && !contact.trim()) || (challenge && !/^\d{6}$/.test(code))) return;
    setBusy(true);
    setNotice('');
    try {
      if (challenge) {
        if (challenge.owner !== account.session?.user.id) {
          setChallenge(null);
          throw new Error('Аккаунт изменился. Запроси новый код.');
        }
        const token = challenge.owner ? await account.accessToken() : undefined;
        if (challenge.owner) await api('/v1/auth/link/otp/verify','POST',{challengeId:challenge.id,code},token);
        else await account.authenticate(await api<Tokens>('/v1/auth/otp/verify','POST',{challengeId:challenge.id,code}));
        setChallenge(null); setCode(''); setContact('');
        setNotice(challenge.owner ? 'Способ входа привязан.' : 'Вход подтверждён.');
      } else {
        const owner = account.session?.user.id;
        const token = owner ? await account.accessToken() : undefined;
        const result = await api<{challengeId:string}>(owner ? '/v1/auth/link/otp/request' : '/v1/auth/otp/request',
          'POST',{contactType:type,value:contact.trim()}, token);
        setChallenge({id:result.challengeId,owner});
      }
    } catch (error) { setNotice(error instanceof Error ? error.message : 'Операцию не удалось завершить.'); }
    finally { setBusy(false); }
  }
  return <Section title={account.session ? 'Способы входа' : 'Вход в MOMENTO'}>
    <Text className="text-muted dark:text-night-muted">{account.session?.user.display_name ?? 'Гостевой режим'}</Text>
    {apiAvailable ? <>
      {!challenge ? <>
        <View className="flex-row gap-2">
          <Choice label="Почта" selected={type==='EMAIL'} onPress={() => { if (!busy) {setType('EMAIL');setContact('');} }} />
          <Choice label="Телефон" selected={type==='PHONE'} onPress={() => { if (!busy) {setType('PHONE');setContact('');} }} />
        </View>
        <Field accessibilityLabel="Контакт" value={contact} onChangeText={setContact} editable={!busy} maxLength={120}
          placeholder={type==='EMAIL' ? 'Почта' : '+7…'} keyboardType={type==='EMAIL'?'email-address':'phone-pad'} autoCapitalize="none" />
      </> : <>
        <Field accessibilityLabel="Код из сообщения" value={code} onChangeText={setCode} editable={!busy} maxLength={6} keyboardType="number-pad" placeholder="Код из сообщения" />
        <Choice label="Изменить контакт" selected={false} onPress={() => { if (!busy) {setChallenge(null);setCode('');} }} />
      </>}
      <Choice label={challenge ? 'Подтвердить код' : 'Получить код'} selected onPress={() => void submit()} />
      {account.session && !challenge && <Choice label="Выйти" selected={false} onPress={() => {
        if (busy) return;
        setBusy(true); void account.logout().catch(() => setNotice('Выход на сервере не подтверждён.')).finally(() => setBusy(false));
      }} />}
    </> : <Text className="text-muted dark:text-night-muted">Сервер не настроен. Личный дневник доступен локально.</Text>}
    {notice && <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{notice}</Text>}
  </Section>;
}
