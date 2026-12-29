import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { RefreshCw, X } from 'lucide-react'
import { registerSW } from 'virtual:pwa-register'

const PWAUpdatePrompt = () => {
    const { t } = useTranslation()
    const [needRefresh, setNeedRefresh] = useState(false)
    const [offlineReady, setOfflineReady] = useState(false)
    const [updateSW, setUpdateSW] = useState(null)

    useEffect(() => {
        if (import.meta.env.DEV) {
            if ('serviceWorker' in navigator) {
                navigator.serviceWorker.getRegistrations().then((registrations) => {
                    registrations.forEach((registration) => {
                        registration.unregister()
                    })
                }).catch(() => {
                    // Ignore cleanup errors in unsupported environments
                })
            }
            return
        }

        const update = registerSW({
            immediate: true,

            onNeedRefresh() {
                setNeedRefresh(true)
            },

            onOfflineReady() {
                setOfflineReady(true)
            },
        })

        setUpdateSW(() => update)
    }, [])

    const handleUpdate = async () => {
        if (updateSW) {
            await updateSW(true)
        }
    }

    if (!needRefresh && !offlineReady) return null

    return (
        <div className="fixed bottom-20 right-5 z-[9999] w-[calc(100%-40px)] max-w-sm rounded-xl border border-green-200 bg-white p-4 shadow-2xl">
            <div className="flex items-start gap-3">
                <div className="rounded-lg bg-green-100 p-2 text-green-700">
                    <RefreshCw size={22} />
                </div>

                <div className="flex-1">
                    <h3 className="font-semibold text-gray-900">
                        {needRefresh ? t('pwa.updateAvailableTitle') : t('pwa.offlineReadyTitle')}
                    </h3>

                    <p className="mt-1 text-sm text-gray-600">
                        {needRefresh
                            ? t('pwa.updateAvailableDesc')
                            : t('pwa.offlineReadyDesc')}
                    </p>

                    {needRefresh && (
                        <button
                            onClick={handleUpdate}
                            className="mt-3 rounded-lg bg-green-700 px-4 py-2 text-sm font-medium text-white hover:bg-green-800"
                        >
                            {t('pwa.updateNow')}
                        </button>
                    )}
                </div>

                <button
                    onClick={() => {
                        setNeedRefresh(false)
                        setOfflineReady(false)
                    }}
                    className="text-gray-500 hover:text-gray-800"
                    aria-label={t('pwa.closeNotification')}
                >
                    <X size={18} />
                </button>
            </div>
        </div>
    )
}

export default PWAUpdatePrompt