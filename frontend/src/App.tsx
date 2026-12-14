import { Provider } from 'react-redux'
import { BrowserRouter } from 'react-router-dom'
import { AppRouter } from './routes/AppRouter'
import { store } from './store'
import { ErrorBoundary } from './components/ui/ErrorBoundary'
import { ToastProvider } from './components/ui/ToastProvider'

export function App() {
  return (
    <Provider store={store}>
      <BrowserRouter>
        <ErrorBoundary>
          <ToastProvider>
            <AppRouter />
          </ToastProvider>
        </ErrorBoundary>
      </BrowserRouter>
    </Provider>
  )
}

export default App
