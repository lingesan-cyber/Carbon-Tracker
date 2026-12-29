import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Wifi, WifiOff } from 'lucide-react';

const NetworkStatus = () => {
  const { t } = useTranslation();
  const [isOnline, setIsOnline] = useState(navigator.onLine);
  const [showOnline, setShowOnline] = useState(false);
  const timerRef = useRef(null);

  useEffect(() => {
    const clearTimer = () => {
      if (timerRef.current) {
        clearTimeout(timerRef.current);
        timerRef.current = null;
      }
    };

    const handleOnline = () => {
      clearTimer();
      setIsOnline(true);
      setShowOnline(true);
      timerRef.current = setTimeout(() => {
        setShowOnline(false);
        timerRef.current = null;
      }, 3000);
    };

    const handleOffline = () => {
      clearTimer();
      setIsOnline(false);
      setShowOnline(false);
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);

    return () => {
      clearTimer();
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  if (isOnline && !showOnline) return null;

  return (
    <div
      className={`fixed bottom-5 left-1/2 z-[9999] -translate-x-1/2 flex items-center gap-2 rounded-full px-5 py-3 text-sm font-medium text-white shadow-lg ${
        isOnline ? 'bg-green-600' : 'bg-red-600'
      }`}
      role="status"
      aria-live="polite"
    >
      {isOnline ? <Wifi size={18} /> : <WifiOff size={18} />}
      <span>
        {isOnline
          ? t('common.backOnline', { defaultValue: 'Back Online!' })
          : t('common.offline', { defaultValue: "You're Offline" })}
      </span>
    </div>
  );
};

export default NetworkStatus;
