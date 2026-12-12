import { TextInput, type TextInputProps } from 'react-native';

export function Field(props: TextInputProps) {
  return <TextInput className="min-h-12 rounded-xl border border-slate-400 px-3 text-ink dark:text-night-ink"
    placeholderTextColor="#727986" {...props} />;
}
