import { Text } from 'react-native';
import { Section } from '../components/ui/section';

export default function Capture() {
  return <Section title="Камера">
    <Text className="text-muted dark:text-night-muted">Живая запись 2–5 секунд доступна в Android и iOS.</Text>
  </Section>;
}
