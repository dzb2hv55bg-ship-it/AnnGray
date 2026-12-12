import * as SecureStore from 'expo-secure-store';

const key = 'momento.session';
export const readSession = () => SecureStore.getItemAsync(key);
export const saveSession = (value: string) => SecureStore.setItemAsync(key, value);
export const eraseSession = () => SecureStore.deleteItemAsync(key);
