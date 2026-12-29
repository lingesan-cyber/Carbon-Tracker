import api from './api';
import {
  buildConversationHistory,
  MAX_USER_MESSAGE_CHARS,
} from './chatbotHistoryUtils';

export { buildConversationHistory, MAX_USER_MESSAGE_CHARS };

export const organizationChatbotService = {
  async getStatus() {
    const { data } = await api.get('/org/chatbot/status');
    return data;
  },

  async sendMessage({ message, history = [], language = 'en' }) {
    const { data } = await api.post(
      '/org/chatbot/message',
      { message, history, language },
      { timeout: 30000 }
    );
    return data;
  },
};

export default organizationChatbotService;
