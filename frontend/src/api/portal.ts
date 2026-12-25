import { get } from './http'

export type ServiceCategory = 'CAMPUS' | 'TOOL' | 'DEV'

export interface ServiceLink {
  id: number
  name: string
  description?: string
  url: string
  iconUrl?: string
  category: ServiceCategory
  sortOrder: number
  enabled: number
}

export function fetchServices(): Promise<ServiceLink[]> {
  return get<ServiceLink[]>('/public/services')
}
