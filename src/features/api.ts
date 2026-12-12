const configured = process.env.EXPO_PUBLIC_MOMENTO_API_URL?.trim().replace(/\/+$/, '') ?? '';
export const apiAvailable = /^https:\/\/[^/]+(?:\/[^?#]*)?$/.test(configured);
export const segment = encodeURIComponent;

export function apiUrl(path: string) {
  if (!apiAvailable) throw new Error('Сервер MOMENTO не настроен.');
  return configured + path;
}

export async function api<T>(path: string, method = 'GET', body?: object, token?: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(apiUrl(path), {
    method, signal,
    headers: {
      Accept: 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(body ? {'Content-Type':'application/json'} : {}),
    }, body: body && JSON.stringify(body),
  });
  const result = await response.json();
  if (!response.ok) {
    if (result.error === 'AGE_PROFILE_REQUIRED') throw new Error('Для вступления нужен возрастной профиль.');
    throw new Error(`Сервер отклонил запрос (${response.status}).`);
  }
  return result as T;
}

export type User = {id:string;display_name:string};
export type Tokens = {accessToken:string;refreshToken:string;expiresIn:number};
export type RemoteRoom = {id:string;name:string;description:string;owner_id?:string;author_name?:string;isMember?:boolean;requestPending?:boolean;visibility?:string};
