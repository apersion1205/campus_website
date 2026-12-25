import { get } from './http'

export interface HealthInfo {
  status: string
  app: string
  time: string
}

export function fetchHealth(): Promise<HealthInfo> {
  return get<HealthInfo>('/health')
}
