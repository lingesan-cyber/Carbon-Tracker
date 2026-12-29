import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Download } from 'lucide-react'

const PWAInstallButton = () => {
    const { t } = useTranslation()
    const [installPrompt, setInstallPrompt] = useState(null)
    const [isInstalled, setIsInstalled] = useState(false)

    useEffect(() => {
        const handleBeforeInstallPrompt = (event) => {
            event.preventDefault()
            setInstallPrompt(event)
        }

        const handleAppInstalled = () => {
            setIsInstalled(true)
            setInstallPrompt(null)
        }

        if (window.matchMedia('(display-mode: standalone)').matches) {
            setIsInstalled(true)
        }

        window.addEventListener('beforeinstallprompt', handleBeforeInstallPrompt)
        window.addEventListener('appinstalled', handleAppInstalled)

        return () => {
            window.removeEventListener('beforeinstallprompt', handleBeforeInstallPrompt)
            window.removeEventListener('appinstalled', handleAppInstalled)
        }
    }, [])

    const handleInstall = async () => {
        if (!installPrompt) return

        await installPrompt.prompt()
        const result = await installPrompt.userChoice

        if (result.outcome === 'accepted') {
            setInstallPrompt(null)
        }
    }

    if (isInstalled || !installPrompt) return null

    return (
        <button
            onClick={handleInstall}
            className="inline-flex items-center gap-2 rounded-lg bg-green-700 px-4 py-2 text-sm font-semibold text-white shadow-md transition hover:bg-green-800"
        >
            <Download size={18} />
            {t('pwa.installApp')}
        </button>
    )
}

export default PWAInstallButton