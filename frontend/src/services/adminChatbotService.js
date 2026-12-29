import api from './api';
import {
  buildConversationHistory,
  MAX_USER_MESSAGE_CHARS,
} from './chatbotHistoryUtils';

export { buildConversationHistory, MAX_USER_MESSAGE_CHARS };

export const adminChatbotService = {
  async getStatus() {
    const { data } = await api.get('/admin/chatbot/status');
    return data;
  },

  async sendMessage({ message, history = [], language = 'en' }) {
    const { data } = await api.post(
      '/admin/chatbot/message',
      { message, history, language },
      { timeout: 30000 }
    );
    return data;
  },
};

export default adminChatbotService;
