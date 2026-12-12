import '../../global.css';
import { useEffect } from 'react';
import { useColorScheme } from 'nativewind';
import { useAppPreferences } from '../features/app-preferences';
import { initializeDailyReminder } from '../features/reminders';
import { AppState, Platform, useColorScheme as useSystemScheme } from 'react-native';
import { startRoomSync } from '../features/room-repository';
import colors from '../features/colors.json';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { AccountProvider } from '../features/account';

export default function RootLayout() {
  const {theme}=useAppPreferences();
  const {colorScheme,setColorScheme}=useColorScheme();
  const systemScheme=useSystemScheme();
  const chosen=Platform.OS==='web' && theme==='system' ? systemScheme ?? 'light' : theme;
  useEffect(()=>{setColorScheme(chosen);},[chosen,setColorScheme]);
  useEffect(()=>{
    startRoomSync();
    void initializeDailyReminder().catch(()=>undefined);
    const subscription=AppState.addEventListener('change',value=>{if(value==='active')startRoomSync();});
    return ()=>subscription.remove();
  },[]);
  return (
    <AccountProvider>
      <StatusBar style={colorScheme==='dark'?'light':'dark'} />
      <Stack screenOptions={{ headerShown: false, contentStyle:{backgroundColor:colorScheme==='dark'?colors.graphite:colors.canvas} }} />
    </AccountProvider>
  );
}
