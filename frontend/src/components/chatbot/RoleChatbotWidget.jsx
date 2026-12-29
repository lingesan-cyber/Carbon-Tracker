import React, { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  Leaf,
  Loader2,
  Minus,
  RotateCcw,
  Send,
  Sparkles,
  X,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import {
  buildConversationHistory,
  MAX_USER_MESSAGE_CHARS,
} from '../../services/chatbotHistoryUtils';

const renderInlineFormatting = (text) => {
  if (!text) return null;
  const segments = text.split(/(\*\*[^*]+\*\*|`[^`]+`)/g);
  return segments.map((part, idx) => {
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return (
        <strong key={idx} className="font-bold text-slate-900">
          {part.slice(2, -2)}
        </strong>
      );
    }
    if (part.startsWith('`') && part.endsWith('`') && part.length > 2) {
      return (
        <code key={idx} className="rounded bg-slate-100 px-1.5 py-0.5 font-mono text-xs text-emerald-800">
          {part.slice(1, -1)}
        </code>
      );
    }
    return <React.Fragment key={idx}>{part}</React.Fragment>;
  });
};

const SafeMarkdownText = ({ content }) => {
  if (!content) return null;
  const lines = String(content).split('\n');
  const blocks = [];
  let listType = null;
  let listItems = [];

  const flushList = () => {
    if (listItems.length > 0) {
      blocks.push({ type: listType, items: listItems });
      listItems = [];
      listType = null;
    }
  };

  for (const rawLine of lines) {
    const trimmed = rawLine.trim();
    const bulletMatch = trimmed.match(/^[-*•]\s+(.+)$/);
    const numberedMatch = trimmed.match(/^\d+[.)]\s+(.+)$/);

    if (bulletMatch) {
      if (listType && listType !== 'ul') flushList();
      listType = 'ul';
      listItems.push(bulletMatch[1]);
    } else if (numberedMatch) {
      if (listType && listType !== 'ol') flushList();
      listType = 'ol';
      listItems.push(numberedMatch[1]);
    } else {
      flushList();
      if (trimmed) {
        blocks.push({ type: 'p', text: trimmed });
      }
    }
  }
  flushList();

  return (
    <div className="space-y-2 text-[13.5px] leading-relaxed">
      {blocks.map((block, index) => {
        if (block.type === 'ul') {
          return (
            <ul key={index} className="list-disc space-y-1 pl-4 text-slate-700">
              {block.items.map((item, idx) => (
                <li key={idx}>{renderInlineFormatting(item)}</li>
              ))}
            </ul>
          );
        }
        if (block.type === 'ol') {
          return (
            <ol key={index} className="list-decimal space-y-1 pl-4 text-slate-700">
              {block.items.map((item, idx) => (
                <li key={idx}>{renderInlineFormatting(item)}</li>
              ))}
            </ol>
          );
        }
        return (
          <p key={index} className="whitespace-pre-wrap">
            {renderInlineFormatting(block.text)}
          </p>
        );
      })}
    </div>
  );
};

/**
 * Shared floating AI Assistant widget content parameterized by role-specific service and copy.
 */
const RoleChatbotWidgetContent = ({
  service,
  title,
  subtitle,
  welcomeMessage = '',
  defaultSuggestions = [],
  placeholder,
  unavailableErrorMessage,
}) => {
  const { t, i18n } = useTranslation();
  const resolvedSubtitle = subtitle ?? t('chatbot.subtitle');
  const resolvedPlaceholder = placeholder ?? t('chatbot.placeholder');
  const resolvedUnavailableError = unavailableErrorMessage ?? t('chatbot.errors.unavailable');
  const [isOpen, setIsOpen] = useState(false);
  const [available, setAvailable] = useState(true);
  const [remoteSuggestions, setRemoteSuggestions] = useState(null);
  const [messages, setMessages] = useState([]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);

  const suggestions = remoteSuggestions ?? defaultSuggestions;
  const messagesEndRef = useRef(null);
  const inputRef = useRef(null);

  useEffect(() => {
    let active = true;
    if (!service?.getStatus) return undefined;

    service
      .getStatus()
      .then((res) => {
        if (!active || !res) return;
        setAvailable(Boolean(res.available));
        if (Array.isArray(res.suggestions) && res.suggestions.length > 0) {
          setRemoteSuggestions(res.suggestions);
        }
      })
      .catch(() => {
        // Leave default starter suggestions if status check fails silently
      });
    return () => {
      active = false;
    };
  }, [service]);

  useEffect(() => {
    if (isOpen) {
      messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
    }
  }, [isOpen, messages, sending]);

  useEffect(() => {
    if (isOpen) {
      const timer = setTimeout(() => inputRef.current?.focus(), 120);
      return () => clearTimeout(timer);
    }
    return undefined;
  }, [isOpen]);

  const sendPrompt = async (rawText, retryMessageId = null) => {
    const text = (rawText || '').trim();
    if (!text || sending || !service?.sendMessage) return;

    if (text.length > MAX_USER_MESSAGE_CHARS) {
      setMessages((prev) => [
        ...prev,
        {
          id: `e-${Date.now()}`,
          role: 'assistant',
          content: t('chatbot.errors.messageTooLong', {
            max: MAX_USER_MESSAGE_CHARS,
            defaultValue: `Message must not exceed ${MAX_USER_MESSAGE_CHARS} characters. Please shorten your question.`,
          }),
          isError: true,
          retryPrompt: null,
        },
      ]);
      return;
    }

    const retryTarget = retryMessageId
      ? messages.find((m) => m.id === retryMessageId)
      : null;
    const activeUserMsgId = retryMessageId
      ? retryTarget?.retryUserMsgId || null
      : `u-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`;

    const historySnapshot = buildConversationHistory(messages, [
      retryMessageId,
      activeUserMsgId,
    ]);

    if (!retryMessageId) {
      setMessages((prev) => [
        ...prev,
        { id: activeUserMsgId, role: 'user', content: text, failed: false },
      ]);
      setInput('');
    } else {
      setMessages((prev) =>
        prev
          .filter((m) => m.id !== retryMessageId)
          .map((m) => (m.id === activeUserMsgId ? { ...m, failed: false } : m))
      );
    }

    setSending(true);
    try {
      const langCode = i18n.language ? i18n.language.split('-')[0] : 'en';
      const response = await service.sendMessage({
        message: text,
        history: historySnapshot,
        language: langCode,
      });

      if (typeof response?.aiAvailable === 'boolean') {
        setAvailable(response.aiAvailable);
      }
      if (Array.isArray(response?.suggestions) && response.suggestions.length > 0) {
        setRemoteSuggestions(response.suggestions);
      }

      const hasError = Boolean(response?.errorCode);
      setMessages((prev) => [
        ...prev.map((m) =>
          m.id === activeUserMsgId ? { ...m, failed: hasError } : m
        ),
        {
          id: `${hasError ? 'e' : 'a'}-${Date.now()}`,
          role: 'assistant',
          content:
            response?.reply ||
            t('common.error', { defaultValue: 'Something went wrong.' }),
          isError: hasError,
          retryPrompt: hasError ? text : null,
          retryUserMsgId: hasError ? activeUserMsgId : null,
        },
      ]);
    } catch (err) {
      const errData = err.response?.data;
      const errMsg =
        errData?.reply ||
        errData?.message ||
        t('chatbot.errors.unavailable', {
          defaultValue: resolvedUnavailableError,
        });
      if (typeof errData?.aiAvailable === 'boolean') {
        setAvailable(errData.aiAvailable);
      }
      setMessages((prev) => [
        ...prev.map((m) =>
          m.id === activeUserMsgId ? { ...m, failed: true } : m
        ),
        {
          id: `e-${Date.now()}`,
          role: 'assistant',
          content: errMsg,
          isError: true,
          retryPrompt: text,
          retryUserMsgId: activeUserMsgId,
        },
      ]);
    } finally {
      setSending(false);
      setTimeout(() => inputRef.current?.focus(), 0);
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    sendPrompt(input);
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      sendPrompt(input);
    }
  };

  const handleClearConversation = () => {
    if (sending) return;
    setMessages([]);
    setInput('');
  };

  const resolvedTitle = title || t('chatbot.title', { defaultValue: 'Carbon AI Assistant' });

  return (
    <>
      {/* Floating Bottom-Right Launcher */}
      {!isOpen && (
        <div className="fixed bottom-5 right-5 z-40 group">
          <div className="pointer-events-none absolute bottom-full right-0 mb-2 hidden whitespace-nowrap rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white opacity-0 shadow-lg transition-opacity duration-200 group-hover:opacity-100 sm:block">
            {resolvedTitle}
          </div>
          <button
            type="button"
            onClick={() => setIsOpen(true)}
            title={resolvedTitle}
            aria-label={resolvedTitle}
            className="flex h-14 w-14 cursor-pointer items-center justify-center rounded-2xl bg-gradient-to-tr from-forest-950 via-emerald-700 to-emerald-500 text-white shadow-xl ring-2 ring-emerald-400/40 transition-all duration-200 hover:scale-105 hover:shadow-emerald-500/30 active:scale-95"
          >
            <Leaf className="h-6 w-6 -rotate-12" />
            <span
              className={`absolute -right-0.5 -top-0.5 h-3.5 w-3.5 rounded-full border-2 border-white ${
                available ? 'bg-emerald-400' : 'bg-amber-400'
              }`}
            />
          </button>
        </div>
      )}

      {/* Expandable Chat Panel */}
      {isOpen && (
        <section
          aria-label={resolvedTitle}
          className="fixed inset-0 z-50 flex h-[100dvh] w-full flex-col overflow-hidden bg-white shadow-2xl animate-fade-in sm:inset-auto sm:bottom-5 sm:right-5 sm:h-[76vh] sm:max-h-[680px] sm:w-[440px] sm:rounded-2xl sm:border sm:border-emerald-200/80"
        >
          {/* Header */}
          <div className="flex items-center justify-between gap-3 bg-gradient-to-r from-forest-950 via-emerald-900 to-emerald-800 px-4 py-3.5 text-white">
            <div className="flex items-center gap-3 min-w-0">
              <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-xl bg-emerald-500/25 ring-1 ring-emerald-400/40">
                <Leaf className="h-5 w-5 -rotate-12 text-emerald-300" />
              </div>
              <div className="min-w-0">
                <div className="flex items-center gap-2">
                  <h2 className="truncate text-sm font-extrabold tracking-tight">
                    {resolvedTitle}
                  </h2>
                  <span
                    className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold ${
                      available
                        ? 'bg-emerald-500/25 text-emerald-200'
                        : 'bg-amber-500/25 text-amber-200'
                    }`}
                  >
                    <span
                      className={`h-1.5 w-1.5 rounded-full ${
                        available ? 'bg-emerald-300' : 'bg-amber-300'
                      }`}
                    />
                    {available
                      ? t('chatbot.online', { defaultValue: 'Ready' })
                      : t('chatbot.unavailableBadge', { defaultValue: 'Setup Needed' })}
                  </span>
                </div>
                <p className="truncate text-[11px] text-emerald-100/80">
                  {resolvedSubtitle}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-1 flex-shrink-0">
              {messages.length > 0 && (
                <button
                  type="button"
                  onClick={handleClearConversation}
                  disabled={sending}
                  title={t('chatbot.clear', { defaultValue: 'Clear conversation' })}
                  aria-label={t('chatbot.clear', { defaultValue: 'Clear conversation' })}
                  className="rounded-lg p-1.5 text-emerald-200 transition-colors hover:bg-emerald-800/70 hover:text-white disabled:opacity-50"
                >
                  <RotateCcw className="h-4 w-4" />
                </button>
              )}
              <button
                type="button"
                onClick={() => setIsOpen(false)}
                title={t('chatbot.minimize', { defaultValue: 'Minimize' })}
                aria-label={t('chatbot.minimize', { defaultValue: 'Minimize' })}
                className="rounded-lg p-1.5 text-emerald-200 transition-colors hover:bg-emerald-800/70 hover:text-white"
              >
                <Minus className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => setIsOpen(false)}
                title={t('common.close', { defaultValue: 'Close' })}
                aria-label={t('common.close', { defaultValue: 'Close' })}
                className="rounded-lg p-1.5 text-emerald-200 transition-colors hover:bg-emerald-800/70 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          </div>

          {/* Scrollable Message History */}
          <div className="flex-1 overflow-y-auto bg-slate-50/70 p-4 space-y-4">
            {/* Welcome Card */}
            {messages.length === 0 && (
              <div className="space-y-4 animate-fade-in">
                <div className="flex items-start gap-2.5">
                  <div className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-xl bg-emerald-100 text-emerald-700 border border-emerald-200">
                    <Leaf className="h-4 w-4 -rotate-12" />
                  </div>
                  <div className="rounded-2xl rounded-tl-sm border border-slate-200 bg-white p-3.5 text-[13.5px] leading-relaxed text-slate-700 shadow-sm">
                    {welcomeMessage}
                  </div>
                </div>

                {suggestions.length > 0 && (
                  <div className="space-y-2 pl-10">
                    <p className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-500">
                      <Sparkles className="h-3.5 w-3.5 text-emerald-600" />
                      {t('chatbot.suggestedQuestions', { defaultValue: 'Suggested Questions' })}
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {suggestions.map((q) => (
                        <button
                          key={q}
                          type="button"
                          disabled={sending}
                          onClick={() => sendPrompt(q)}
                          className="cursor-pointer rounded-xl border border-emerald-200 bg-white px-3 py-2 text-left text-xs font-semibold text-emerald-800 shadow-sm transition-colors hover:border-emerald-400 hover:bg-emerald-50 disabled:opacity-50"
                        >
                          {q}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Chat Messages */}
            {messages.map((msg) =>
              msg.role === 'user' ? (
                <div key={msg.id} className="flex justify-end">
                  <div className="max-w-[85%] rounded-2xl rounded-tr-sm bg-emerald-600 px-3.5 py-2.5 text-[13.5px] font-medium leading-relaxed text-white shadow-sm whitespace-pre-wrap">
                    {msg.content}
                  </div>
                </div>
              ) : (
                <div key={msg.id} className="flex items-start gap-2.5">
                  <div
                    className={`flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-xl border ${
                      msg.isError
                        ? 'border-rose-200 bg-rose-50 text-rose-600'
                        : 'border-emerald-200 bg-emerald-100 text-emerald-700'
                    }`}
                  >
                    {msg.isError ? <AlertCircle className="h-4 w-4" /> : <Leaf className="h-4 w-4 -rotate-12" />}
                  </div>
                  <div
                    className={`max-w-[85%] rounded-2xl rounded-tl-sm border p-3.5 shadow-sm ${
                      msg.isError
                        ? 'border-rose-200 bg-rose-50/90 text-rose-800'
                        : 'border-slate-200 bg-white text-slate-700'
                    }`}
                  >
                    {msg.isError ? (
                      <div className="space-y-2 text-xs">
                        <p className="font-medium leading-relaxed">{msg.content}</p>
                        {msg.retryPrompt && (
                          <button
                            type="button"
                            disabled={sending}
                            onClick={() => sendPrompt(msg.retryPrompt, msg.id)}
                            className="inline-flex cursor-pointer items-center gap-1 rounded-lg border border-rose-300 bg-white px-2.5 py-1 font-semibold text-rose-700 hover:bg-rose-100 disabled:opacity-50"
                          >
                            <RotateCcw className="h-3 w-3" />
                            {t('chatbot.retry', { defaultValue: 'Retry' })}
                          </button>
                        )}
                      </div>
                    ) : (
                      <SafeMarkdownText content={msg.content} />
                    )}
                  </div>
                </div>
              )
            )}

            {/* Typing Indicator */}
            {sending && (
              <div className="flex items-start gap-2.5">
                <div className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-xl border border-emerald-200 bg-emerald-100 text-emerald-700">
                  <Leaf className="h-4 w-4 -rotate-12" />
                </div>
                <div className="inline-flex items-center gap-2 rounded-2xl rounded-tl-sm border border-slate-200 bg-white px-3.5 py-2.5 text-xs font-medium text-slate-500 shadow-sm">
                  <Loader2 className="h-3.5 w-3.5 animate-spin text-emerald-600" />
                  <span>{t('chatbot.thinking', { defaultValue: 'Thinking...' })}</span>
                </div>
              </div>
            )}

            <div ref={messagesEndRef} />
          </div>

          {/* Fixed Input Bar with Mobile Safe Area */}
          <form
            onSubmit={handleSubmit}
            className="border-t border-slate-200 bg-white p-3 pb-[max(0.75rem,env(safe-area-inset-bottom))]"
          >
            <div className="flex items-end gap-2 rounded-xl border border-slate-300 bg-slate-50 p-1.5 focus-within:border-emerald-500 focus-within:bg-white focus-within:ring-2 focus-within:ring-emerald-500/20">
              <textarea
                ref={inputRef}
                rows={1}
                maxLength={MAX_USER_MESSAGE_CHARS}
                value={input}
                onChange={(e) => setInput(e.target.value)}
                onKeyDown={handleKeyDown}
                disabled={sending}
                placeholder={resolvedPlaceholder}
                className="max-h-28 min-h-[38px] flex-1 resize-none bg-transparent px-2 py-1.5 text-sm text-slate-800 placeholder-slate-400 focus:outline-none disabled:opacity-60"
              />
              <button
                type="submit"
                disabled={sending || !input.trim()}
                aria-label={t('chatbot.send', { defaultValue: 'Send message' })}
                className="flex h-9 w-9 flex-shrink-0 cursor-pointer items-center justify-center rounded-lg bg-emerald-600 text-white shadow-sm transition-colors hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {sending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-4 w-4" />}
              </button>
            </div>
            <p className="mt-1.5 px-1 text-[10px] text-slate-400">
              {t('chatbot.inputHint', {
                defaultValue: 'Enter to send · Shift + Enter for new line',
              })}
            </p>
          </form>
        </section>
      )}
    </>
  );
};

const RoleChatbotWidget = (props) => {
  const { user } = useAuth();
  const userIdentity = user
    ? `${user.role || ''}:${user.id || user.email || ''}`
    : 'anonymous';
  return <RoleChatbotWidgetContent key={userIdentity} {...props} />;
};

export default RoleChatbotWidget;
