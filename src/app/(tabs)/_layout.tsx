import { useColorScheme } from 'nativewind';
import colors from '../../features/colors.json';
import { Tabs } from 'expo-router';
import { icons } from '../../features/icons';

export default function TabLayout() {
  const dark = useColorScheme().colorScheme === 'dark';
  return (
    <Tabs screenOptions={{
      headerShown: false,
      tabBarActiveTintColor: dark ? colors['night-brand'] : colors.brand,
      tabBarInactiveTintColor: dark ? colors['night-muted'] : colors.muted,
      tabBarStyle: { backgroundColor: dark ? colors['night-surface'] : colors.paper },
    }}>
      <Tabs.Screen name="index" options={{ title: 'Дневник', tabBarIcon: (p) => <icons.BookOpen {...p} /> }} />
      <Tabs.Screen name="camera" options={{ title: 'Камера', tabBarIcon: (p) => <icons.Camera {...p} /> }} />
      <Tabs.Screen name="rooms" options={{ title: 'Комнаты', tabBarIcon: (p) => <icons.UsersRound {...p} /> }} />
      <Tabs.Screen name="profile" options={{ title: 'Профиль', tabBarIcon: (p) => <icons.UserRound {...p} /> }} />
    </Tabs>
  );
}
