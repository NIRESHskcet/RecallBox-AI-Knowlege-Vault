import { Route, Routes } from 'react-router-dom';
import { AppLayout } from '@/components/layout/AppLayout';
import { AuthPage } from '@/pages/auth/AuthPage';
import { AuthCallbackPage } from '@/pages/auth/AuthCallbackPage';
import { LandingPage } from '@/pages/landing/LandingPage';
import { HomePage } from '@/pages/dashboard/HomePage';
import { ResourceDetailPage } from '@/pages/resources/ResourceDetailPage';
import { CollectionsPage } from '@/pages/collections/CollectionsPage';
import { FavoritesPage } from '@/pages/favorites/FavoritesPage';
import { SearchPage } from '@/pages/search/SearchPage';
import { AssistantPage } from '@/pages/assistant/AssistantPage';
import { ProfilePage } from '@/pages/profile/ProfilePage';
import { SettingsPage } from '@/pages/settings/SettingsPage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { ProtectedRoute, PublicOnlyRoute } from './ProtectedRoute';

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route element={<PublicOnlyRoute />}>
        <Route path="/login" element={<AuthPage mode="login" />} />
        <Route path="/register" element={<AuthPage mode="register" />} />
      </Route>
      <Route path="/auth/callback" element={<AuthCallbackPage />} />
      <Route path="/app" element={<ProtectedRoute />}>
        <Route element={<AppLayout />}>
          <Route index element={<HomePage />} />
          <Route path="resources/:id" element={<ResourceDetailPage />} />
          <Route path="collections" element={<CollectionsPage />} />
          <Route path="collections/:collectionId" element={<CollectionsPage />} />
          <Route path="favorites" element={<FavoritesPage />} />
          <Route path="search" element={<SearchPage />} />
          <Route path="assistant" element={<AssistantPage />} />
          <Route path="profile" element={<ProfilePage />} />
          <Route path="settings" element={<SettingsPage />} />
        </Route>
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
