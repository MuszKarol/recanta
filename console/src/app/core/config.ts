import { InjectionToken } from '@angular/core';

/** Read from config.json at startup, so one build serves every environment. */
export interface AppConfig {
  apiUrl: string;
  issuer: string;
  clientId: string;
  scope: string;
}

export const APP_CONFIG = new InjectionToken<AppConfig>('APP_CONFIG');

export async function loadConfig(url = 'config.json'): Promise<AppConfig> {
  const response = await fetch(url, { cache: 'no-store' });
  if (!response.ok) {
    throw new Error(`Cannot load ${url}: ${response.status}`);
  }
  const config = (await response.json()) as AppConfig;
  return { ...config, apiUrl: config.apiUrl.replace(/\/$/, '') };
}
