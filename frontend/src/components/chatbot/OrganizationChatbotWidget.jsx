import React from 'react';
import { useTranslation } from 'react-i18next';
import organizationChatbotService from '../../services/organizationChatbotService';
import RoleChatbotWidget from './RoleChatbotWidget';

const OrganizationChatbotWidget = () => {
  const { t } = useTranslation();

  const defaultSuggestions = [
    t('org.chatbot.suggestions.q1'),
    t('org.chatbot.suggestions.q2'),
    t('org.chatbot.suggestions.q3'),
    t('org.chatbot.suggestions.q4'),
    t('org.chatbot.suggestions.q5'),
    t('org.chatbot.suggestions.q6'),
  ];

  return (
    <RoleChatbotWidget
      service={organizationChatbotService}
      title={t('chatbot.title')}
      subtitle={t('org.chatbot.subtitle')}
      welcomeMessage={t('org.chatbot.welcome')}
      defaultSuggestions={defaultSuggestions}
      placeholder={t('org.chatbot.placeholder')}
    />
  );
};

export default OrganizationChatbotWidget;
