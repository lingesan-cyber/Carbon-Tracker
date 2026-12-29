import React, { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import adminChatbotService from '../../services/adminChatbotService';
import RoleChatbotWidget from './RoleChatbotWidget';

const AdminChatbotWidget = () => {
  const { t } = useTranslation();

  const defaultSuggestions = useMemo(
    () => [
      t('admin.chatbot.suggestions.activeUsers'),
      t('admin.chatbot.suggestions.orgStatus'),
      t('admin.chatbot.suggestions.totalEmissions'),
      t('admin.chatbot.suggestions.monthComparison'),
      t('admin.chatbot.suggestions.openTickets'),
      t('admin.chatbot.suggestions.platformSummary'),
    ],
    [t]
  );

  return (
    <RoleChatbotWidget
      service={adminChatbotService}
      title={t('admin.chatbot.title')}
      subtitle={t('admin.chatbot.subtitle')}
      welcomeMessage={t('admin.chatbot.welcome')}
      defaultSuggestions={defaultSuggestions}
      placeholder={t('admin.chatbot.placeholder')}
    />
  );
};

export default AdminChatbotWidget;
