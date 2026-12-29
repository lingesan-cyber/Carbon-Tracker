import React, { useState } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import Sidebar from './Sidebar';
import Navbar from './Navbar';
import ActivityFormModal from '../activities/ActivityFormModal';
import ErrorBoundary from '../common/ErrorBoundary';
import CarbonChatbotWidget from '../chatbot/CarbonChatbotWidget';
import { useNotification } from '../../context/NotificationContext';

const Layout = () => {
  const { t } = useTranslation();
  const location = useLocation();
  const isNotificationsPage = location.pathname.startsWith('/notifications');
  const [isMobileOpen, setIsMobileOpen] = useState(false);
  const [isAddActivityOpen, setIsAddActivityOpen] = useState(false);
  const { showNotification } = useNotification();

  const handleActivityAdded = () => {
    setIsAddActivityOpen(false);
    showNotification(t('notifications.activityLogged'), 'success');
    // Dispatch a custom event to tell child views to refresh their queries if needed
    window.dispatchEvent(new CustomEvent('carbon:activity-updated'));
  };

  return (
    <div className="min-h-screen bg-slate-50 flex">
      {/* Sidebar navigation */}
      <Sidebar isMobileOpen={isMobileOpen} setIsMobileOpen={setIsMobileOpen} />

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0 lg:pl-72 transition-all duration-300">
        <Navbar
          onOpenSidebar={() => setIsMobileOpen(true)}
          onQuickAddActivity={() => setIsAddActivityOpen(true)}
        />

        <main
          className={`flex-1 w-full animate-fade-in ${
            isNotificationsPage
              ? 'max-w-none p-4 sm:p-6'
              : 'p-4 sm:p-6 lg:p-8 max-w-7xl mx-auto'
          }`}
        >
          <ErrorBoundary>
            <Outlet />
          </ErrorBoundary>
        </main>
      </div>

      {/* Global Quick Add Activity Modal */}
      {isAddActivityOpen && (
        <ActivityFormModal
          isOpen={isAddActivityOpen}
          onClose={() => setIsAddActivityOpen(false)}
          onSuccess={handleActivityAdded}
        />
      )}

      {/* Personal Carbon AI Assistant (Individual User routes only) */}
      <CarbonChatbotWidget />
    </div>
  );
};

export default Layout;
