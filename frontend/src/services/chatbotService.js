import api from './api';

export const MAX_USER_MESSAGE_CHARS = 1000;
const MAX_FRONTEND_HISTORY_TURNS = 16;
const MAX_ASSISTANT_TURN_CHARS = 1100;
const MAX_OLDER_TURN_CHARS = 320;
const MAX_TOTAL_HISTORY_CHARS = 7000;
const CONDENSED_MARKER = '\n...[details condensed]...';
const KEY_FACT_LINE_RE = /(\d|\*\*|%|\bkg\b|\btonnes?\b|^\s*[-*•#])/i;

const truncateAtBoundary = (text, maxChars) => {
  const trimmed = String(text || '').trim();
  if (trimmed.length <= maxChars) return trimmed;
  if (maxChars <= 4) return trimmed.slice(0, Math.max(0, maxChars));

  const limit = maxChars - 3;
  let split = trimmed.lastIndexOf('\n', limit);
  if (split < limit / 2) {
    split = trimmed.lastIndexOf(' ', limit);
  }
  if (split < limit / 2) {
    split = limit;
  }
  return `${trimmed.slice(0, split).trim()}...`;
};

export const condenseAssistantMessage = (content, maxChars = MAX_ASSISTANT_TURN_CHARS) => {
  const trimmed = String(content || '').trim();
  if (trimmed.length <= maxChars) return trimmed;
  if (maxChars <= 40) return truncateAtBoundary(trimmed, maxChars);

  const lines = trimmed
    .split(/\r?\n+/)
    .map((l) => l.trim())
    .filter(Boolean);

  if (lines.length <= 1) {
    return truncateAtBoundary(trimmed, maxChars);
  }

  const usableBudget = Math.max(80, maxChars - CONDENSED_MARKER.length);
  const openingBudget = Math.max(120, Math.floor(usableBudget * 0.55));
  const tailBudget = Math.max(80, Math.floor(usableBudget * 0.25));

  const openingLines = [];
  let openingUsed = 0;
  let idx = 0;
  while (idx < lines.length) {
    const line = lines[idx];
    const addedLen = openingLines.length === 0 ? line.length : line.length + 1;
    if (openingUsed + addedLen > openingBudget) {
      if (openingLines.length === 0) {
        const fitted = truncateAtBoundary(line, openingBudget);
        openingLines.push(fitted);
        openingUsed = fitted.length;
        idx += 1;
      }
      break;
    }
    openingLines.push(line);
    openingUsed += addedLen;
    idx += 1;
  }

  const tailLines = [];
  let tailUsed = 0;
  let tailStart = lines.length;
  for (let i = lines.length - 1; i >= idx && tailLines.length < 2; i -= 1) {
    const line = lines[i];
    const addedLen = tailLines.length === 0 ? line.length : line.length + 1;
    if (tailUsed + addedLen > tailBudget) break;
    tailLines.unshift(line);
    tailUsed += addedLen;
    tailStart = i;
  }

  const middleBudget = usableBudget - openingUsed - tailUsed;
  const middleHighlights = [];
  let middleUsed = 0;
  for (let i = idx; i < tailStart && middleBudget > 40; i += 1) {
    const line = lines[i];
    if (!KEY_FACT_LINE_RE.test(line)) continue;
    const candidate = line.length > 180 ? truncateAtBoundary(line, 180) : line;
    const addedLen = middleHighlights.length === 0 ? candidate.length : candidate.length + 1;
    if (middleUsed + addedLen > middleBudget) break;
    middleHighlights.push(candidate);
    middleUsed += addedLen;
  }

  const omittedLines = idx < tailStart && middleHighlights.length < tailStart - idx;
  const parts = [openingLines.join('\n')];
  if (omittedLines) parts.push(CONDENSED_MARKER.trimStart());
  if (middleHighlights.length > 0) parts.push(middleHighlights.join('\n'));
  if (tailLines.length > 0) parts.push(tailLines.join('\n'));

  const result = parts.join('\n').trim();
  return result.length <= maxChars ? result : truncateAtBoundary(result, maxChars);
};

export const buildConversationHistory = (messages = [], excludeIds = []) => {
  const excluded = new Set((excludeIds || []).filter(Boolean));
  const validTurns = (messages || [])
    .filter(
      (m) =>
        m &&
        !m.isError &&
        !m.failed &&
        !excluded.has(m.id) &&
        (m.role === 'user' || m.role === 'assistant') &&
        typeof m.content === 'string' &&
        m.content.trim().length > 0
    )
    .slice(-MAX_FRONTEND_HISTORY_TURNS);

  const normalized = [];
  for (const turn of validTurns) {
    const content =
      turn.role === 'assistant'
        ? condenseAssistantMessage(turn.content, MAX_ASSISTANT_TURN_CHARS)
        : truncateAtBoundary(turn.content, MAX_USER_MESSAGE_CHARS);
    if (!content) continue;

    const prev = normalized[normalized.length - 1];
    if (prev && prev.role === turn.role) {
      const merged = `${prev.content}\n${content}`;
      prev.content =
        turn.role === 'assistant'
          ? condenseAssistantMessage(merged, MAX_ASSISTANT_TURN_CHARS)
          : truncateAtBoundary(merged, MAX_USER_MESSAGE_CHARS);
    } else {
      normalized.push({ role: turn.role, content });
    }
  }

  // Enforce total payload character budget while keeping the most recent turns intact
  const selected = [];
  let totalChars = 0;
  for (let i = normalized.length - 1; i >= 0; i -= 1) {
    let turn = normalized[i];
    if (totalChars + turn.content.length > MAX_TOTAL_HISTORY_CHARS) {
      const remaining = MAX_TOTAL_HISTORY_CHARS - totalChars;
      if (remaining < 160) break;
      const limit = Math.min(remaining, MAX_OLDER_TURN_CHARS);
      const compact =
        turn.role === 'assistant'
          ? condenseAssistantMessage(turn.content, limit)
          : truncateAtBoundary(turn.content, limit);
      if (!compact) break;
      turn = { role: turn.role, content: compact };
    }
    selected.unshift(turn);
    totalChars += turn.content.length;
  }

  return selected;
};

export const chatbotService = {
  async getStatus() {
    const { data } = await api.get('/user/chatbot/status');
    return data;
  },

  async sendMessage({ message, history = [], language = 'en' }) {
    const { data } = await api.post(
      '/user/chatbot/message',
      { message, history, language },
      { timeout: 30000 }
    );
    return data;
  },
};

export default chatbotService;
