import '../../global.css';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { AccountProvider } from '../features/account';

export default function RootLayout() {
  return (
    <AccountProvider>
      <StatusBar style="auto" />
      <Stack screenOptions={{ headerShown: false }} />
    </AccountProvider>
  );
}
