import { useColorScheme } from 'nativewind';
import { useCallback, useEffect, useState } from 'react';
import { useFocusEffect, useRouter } from 'expo-router';
import { Field } from '../../components/ui/field';
import { useAccount } from '../../features/account';
import { listMoments, readProfile } from '../../features/store';
import { Platform, Pressable, Switch, Text, View } from 'react-native';
import { Choice } from '../../components/ui/choice';
import { Section } from '../../components/ui/section';
import { configureDailyReminder } from '../../features/reminders';
import { avatarAccent, avatarAccents, type AvatarAccent } from '../../features/author-identity';
import { defaultReminder, savePreferences, useAppPreferences, type ThemeMode } from '../../features/app-preferences';
import { saveRoomIdentity } from '../../features/room-repository';
import colors from '../../features/colors.json';

const themeLabels: Record<ThemeMode,string>={system:'Как в системе',light:'Светлая',dark:'Тёмная'};

export default function Profile() {
  const router = useRouter();
  const themeAccent = useColorScheme().colorScheme === 'dark' ? colors['night-brand'] : colors.brand;
  const account = useAccount();
  const [name, setName] = useState('');
  const [accent,setAccent]=useState<AvatarAccent>('blue');
  const [bio, setBio] = useState('');
  const [profileReady, setProfileReady] = useState(false);
  const [message, setMessage] = useState('');
  const [stats, setStats] = useState({total:0, days:0, seconds:0, streak:0, year:0});
  useFocusEffect(useCallback(() => {
    let active = true;
    readProfile().then(profile => {
      if (active) { setName(profile.name); setBio(profile.bio); setAccent(avatarAccent(profile.avatarColor)); setProfileReady(true); }
    }).catch(() => { if (active) setMessage('Не удалось прочитать профиль.'); });
    listMoments().then(moments => {
      if (!active) return;
      const days = new Set(moments.map(moment => new Date(moment.capturedAt).toDateString()));
      const day = new Date();
      const year = day.getFullYear();
      if (!days.has(day.toDateString())) day.setDate(day.getDate()-1);
      let streak = 0;
      while (days.has(day.toDateString())) { streak++; day.setDate(day.getDate()-1); }
      setStats({total:moments.length, days:days.size, seconds:Math.round(moments.reduce((sum, moment) => sum + moment.duration, 0)),
        streak, year:moments.filter(moment => new Date(moment.capturedAt).getFullYear() === year).length});
    }).catch(() => { if (active) setMessage('Не удалось прочитать статистику.'); });
    return () => { active = false; };
  }, []));
  const settings=useAppPreferences();
  const reminder=settings.reminder ?? defaultReminder;
  const [hour,setHour]=useState('20');
  const [minute,setMinute]=useState('00');
  const [busy,setBusy]=useState(false);
  const [settingsError,setSettingsError]=useState('');
  useEffect(()=>{
    setHour(String(reminder.hour).padStart(2,'0'));
    setMinute(String(reminder.minute).padStart(2,'0'));
  },[reminder.hour,reminder.minute]);
  async function applyReminder(enabled:boolean,keepSavedTime=false) {
    if (busy) return;
    const h=keepSavedTime?reminder.hour:Number(hour),m=keepSavedTime?reminder.minute:Number(minute);
    if (!keepSavedTime && (!/^\d{1,2}$/.test(hour)||!/^\d{1,2}$/.test(minute)||h>23||m>59)) {
      setSettingsError('Введи время от 00:00 до 23:59.');
      return;
    }
    setBusy(true);
    setSettingsError('');
    try {await configureDailyReminder({enabled,hour:h,minute:m});}
    catch {setSettingsError('Не удалось настроить напоминание. Проверь разрешение на уведомления.');}
    finally {setBusy(false);}
  }
  function changeSetting(patch:Parameters<typeof savePreferences>[0]) {
    setSettingsError('');
    void savePreferences(patch).catch(()=>setSettingsError('Не удалось сохранить настройку.'));
  }
  return <Section title="Профиль">
    <View className="gap-3">
      <Text className="text-muted dark:text-night-muted">{account.session?.user.display_name ?? 'Гостевой режим'}</Text>
      <Choice label={account.session ? 'Способы входа' : 'Войти или продолжить как гость'} selected={false} onPress={() => router.push('/account')} />
      <Field accessibilityLabel="Имя автора" value={name} onChangeText={setName} placeholder="Имя автора" maxLength={60} editable={profileReady} />
      <Field accessibilityLabel="Описание" value={bio} onChangeText={setBio} placeholder="О себе" maxLength={240} multiline editable={profileReady} />
      <Text className="font-semibold text-ink dark:text-night-ink">Цвет аватара</Text>
      <View className="flex-row flex-wrap gap-2">
        {(Object.keys(avatarAccents) as AvatarAccent[]).map(color=>{
          const swatch=avatarAccents[color];
          return <Pressable key={color} accessibilityRole="button" accessibilityLabel={swatch.label} aria-pressed={accent===color}
            onPress={()=>setAccent(color)} className="min-h-12 min-w-12 items-center justify-center rounded-full border-2"
            style={{backgroundColor:swatch.background,borderColor:accent===color?themeAccent:'transparent'}}>
            <Text className="font-semibold" style={{color:swatch.foreground}}>{(name.trim().replace(/^@/,'')||'Я').slice(0,2).toUpperCase()}</Text>
          </Pressable>;
        })}
      </View>
      <Choice label="Сохранить профиль" selected={false} onPress={() => {
        const displayName=name.trim();
        if (!profileReady) return;
        if (!displayName || displayName==='@') {setMessage('Введи имя автора.');return;}
        void saveRoomIdentity({name:displayName,bio:bio.trim(),avatarColor:accent})
          .then(()=>setMessage('Профиль сохранён.')).catch(()=>setMessage('Не удалось сохранить профиль.'));
      }} />
      {!!message && <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{message}</Text>}
      <Text className="text-ink dark:text-night-ink">Жизнь в секундах · {stats.seconds} с</Text>
      <Text className="text-muted dark:text-night-muted">Моменты: {stats.total} · Дни: {stats.days} · Серия: {stats.streak}</Text>
      <Text className="text-ink dark:text-night-ink">Год в моментах · {stats.year}</Text>
      {stats.total > 0 && <Text className="text-muted dark:text-night-muted">Достижение · Первый момент</Text>}
      {stats.days >= 7 && <Text className="text-muted dark:text-night-muted">Достижение · Семь дней с моментами</Text>}
      <Choice label="Капсулы времени" selected={false} onPress={() => router.push('/capsules')} />
    </View>
    <View className="gap-3 rounded-3xl bg-paper p-5 dark:bg-night-surface">
      <View className="flex-row flex-wrap items-center justify-between gap-2">
        <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">Ежедневное напоминание</Text>
        <Switch accessibilityLabel="Ежедневное напоминание" disabled={busy} value={reminder.enabled}
          onValueChange={value=>void applyReminder(value,!value)} trackColor={{true:themeAccent}} />
      </View>
      <View className="flex-row flex-wrap items-center gap-2">
        <Field accessibilityLabel="Часы" inputMode="numeric" maxLength={2} value={hour} onChangeText={setHour} />
        <Text className="text-ink dark:text-night-ink">:</Text>
        <Field accessibilityLabel="Минуты" inputMode="numeric" maxLength={2} value={minute} onChangeText={setMinute} />
        <Choice label="Сохранить время" selected={false} onPress={()=>void applyReminder(reminder.enabled)} />
      </View>
      {Platform.OS==='web' && <Text className="text-muted dark:text-night-muted">Уведомления доставляются в приложении Android и iOS.</Text>}
    </View>
    <View className="gap-3 rounded-3xl bg-paper p-5 dark:bg-night-surface">
      <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">Тема</Text>
      <View className="flex-row flex-wrap gap-2">
        {(Object.keys(themeLabels) as ThemeMode[]).map(theme=><Choice chip key={theme} label={themeLabels[theme]}
          selected={settings.theme===theme} onPress={()=>changeSetting({theme})} />)}
      </View>
      <View className="flex-row flex-wrap items-center justify-between gap-2">
        <Text className="text-ink dark:text-night-ink">Дата и время на видео</Text>
        <Switch accessibilityLabel="Дата и время на видео" value={settings.watermark}
          onValueChange={watermark=>changeSetting({watermark})} trackColor={{true:themeAccent}} />
      </View>
    </View>
    {!!settingsError && <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">{settingsError}</Text>}
  </Section>;
}
