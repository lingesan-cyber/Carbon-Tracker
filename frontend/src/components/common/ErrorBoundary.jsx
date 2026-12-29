import React from 'react';
import { AlertTriangle, RotateCcw } from 'lucide-react';
import Button from './Button';
import i18n from '../../i18n/i18n';

class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null };
  }

  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }

  componentDidCatch(error, errorInfo) {
    if (import.meta.env.DEV) {
      console.error('App ErrorBoundary caught an error:', error, errorInfo);
    }
  }

  handleReset = () => {
    this.setState({ hasError: false, error: null });
    window.location.reload();
  };

  render() {
    if (this.state.hasError) {
      return (
        <div className="min-h-[50vh] flex flex-col items-center justify-center p-6 text-center">
          <div className="w-14 h-14 rounded-2xl bg-rose-50 text-rose-600 flex items-center justify-center mb-4 border border-rose-200">
            <AlertTriangle className="w-7 h-7" />
          </div>
          <h2 className="text-lg font-bold text-slate-900 mb-1">
            {i18n.t('common.somethingWentWrong')}
          </h2>
          <p className="text-xs text-slate-500 max-w-md mb-5 leading-relaxed">
            {import.meta.env.DEV && this.state.error?.message
              ? this.state.error.message
              : i18n.t('common.unexpectedError')}
          </p>
          <Button
            variant="primary"
            size="sm"
            onClick={this.handleReset}
            icon={RotateCcw}
          >
            {i18n.t('common.refreshPage')}
          </Button>
        </div>
      );
    }

    return this.props.children;
  }
}

export default ErrorBoundary;
