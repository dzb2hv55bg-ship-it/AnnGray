import '../../global.css';
import { useEffect } from 'react';
import { AppState } from 'react-native';
import { startRoomSync } from '../features/room-repository';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { AccountProvider } from '../features/account';

export default function RootLayout() {
  useEffect(()=>{
    startRoomSync();
    const subscription=AppState.addEventListener('change',value=>{if(value==='active')startRoomSync();});
    return ()=>subscription.remove();
  },[]);
  return (
    <AccountProvider>
      <StatusBar style="auto" />
      <Stack screenOptions={{ headerShown: false }} />
    </AccountProvider>
  );
}
