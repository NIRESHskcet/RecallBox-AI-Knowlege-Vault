import { env } from '@/config/env';
import * as real from './real';
import * as mock from '@/mocks/mockServices';

/** Single switch point: VITE_USE_MOCK_API=true -> mock services, otherwise real HTTP services. */
export const isMockApi = env.useMockApi;

export const authService = isMockApi ? mock.mockAuth : real.realAuth;
export const userService = isMockApi ? mock.mockUsers : real.realUsers;
export const resourceService = isMockApi ? mock.mockResources : real.realResources;
export const collectionService = isMockApi ? mock.mockCollections : real.realCollections;
export const favoriteService = isMockApi ? mock.mockFavorites : real.realFavorites;
export const searchService = isMockApi ? mock.mockSearch : real.realSearch;
export const assistantService = isMockApi ? mock.mockAssistant : real.realAssistant;
export { ApiError } from './client';
