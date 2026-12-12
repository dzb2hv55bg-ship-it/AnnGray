import { useColorScheme } from 'nativewind';
import colors from '../../features/colors.json';
import { Tabs } from 'expo-router';
import { icons } from '../../features/icons';

export default function TabLayout() {
  const dark = useColorScheme().colorScheme === 'dark';
  const iconTint = (focused: boolean, color: string) => focused ? color : dark ? colors['night-nav-muted'] : colors['nav-muted'];
  return (
    <Tabs screenOptions={{
      headerShown: false,
      sceneStyle: {backgroundColor:dark?colors.graphite:colors.canvas},
      tabBarActiveTintColor: dark ? colors['night-brand'] : colors.brand,
      tabBarInactiveTintColor: dark ? colors['night-muted'] : colors.muted,
      tabBarStyle: { backgroundColor: dark ? colors['night-surface'] : colors.paper, borderTopColor: dark ? colors['night-outline'] : colors.outline },
    }}>
      <Tabs.Screen name="index" options={{ title: 'Дневник', tabBarIcon: (p) => <icons.BookOpen size={p.size} color={iconTint(p.focused,p.color)} /> }} />
      <Tabs.Screen name="camera" options={{ title: 'Камера', tabBarIcon: (p) => <icons.Camera size={p.size} color={iconTint(p.focused,p.color)} /> }} />
      <Tabs.Screen name="rooms" options={{ title: 'Комнаты', tabBarIcon: (p) => <icons.UsersRound size={p.size} color={iconTint(p.focused,p.color)} /> }} />
      <Tabs.Screen name="profile" options={{ title: 'Профиль', tabBarIcon: (p) => <icons.UserRound size={p.size} color={iconTint(p.focused,p.color)} /> }} />
    </Tabs>
  );
}
