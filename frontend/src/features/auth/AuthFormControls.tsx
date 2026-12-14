import { useState } from 'react'
import { Check, Eye, EyeOff, Loader2, Lock } from 'lucide-react'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'
import { evaluatePasswordStrength } from './passwordStrength'

interface PasswordInputProps {
  id: string
  value: string
  onChange: (value: string) => void
  placeholder?: string
  autoComplete?: string
  required?: boolean
  minLength?: number
  describedBy?: string
  invalid?: boolean
}

export function PasswordInput({
  id,
  value,
  onChange,
  placeholder = '••••••••',
  autoComplete,
  required = true,
  minLength,
  describedBy,
  invalid,
}: PasswordInputProps) {
  const [visible, setVisible] = useState(false)

  return (
    <div className="relative">
      <Lock
        className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
        aria-hidden={true}
      />
      <input
        id={id}
        type={visible ? 'text' : 'password'}
        required={required}
        minLength={minLength}
        autoComplete={autoComplete}
        aria-invalid={invalid}
        aria-describedby={describedBy}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="w-full pl-9 pr-11 py-2.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
      />
      <button
        type="button"
        onClick={() => setVisible((v) => !v)}
        aria-label={visible ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
        aria-pressed={visible}
        className="absolute right-1.5 top-1/2 -translate-y-1/2 w-8 h-8 rounded-md flex items-center justify-center text-[#6B5848] hover:text-[#2C1E16] hover:bg-[#EFE6D5] cursor-pointer"
      >
        {visible ? <EyeOff className="w-4 h-4" aria-hidden={true} /> : <Eye className="w-4 h-4" aria-hidden={true} />}
      </button>
    </div>
  )
}

export function PasswordStrengthMeter({
  password,
  id,
}: {
  password: string
  id?: string
}) {
  const result = evaluatePasswordStrength(password)
  if (password.length === 0) return null

  const barColors: Record<number, string> = {
    1: 'bg-[#B91C1C]',
    2: 'bg-[#D97706]',
    3: 'bg-[#65A30D]',
    4: 'bg-[#3F6212]',
  }

  const labelColors: Record<number, string> = {
    1: 'text-[#B91C1C]',
    2: 'text-[#B45309]',
    3: 'text-[#3F6212]',
    4: 'text-[#3F6212]',
  }

  return (
    <div id={id} className="mt-2 space-y-1.5" aria-live="polite">
      <div className="grid grid-cols-4 gap-1.5" aria-hidden={true}>
        {[1, 2, 3, 4].map((step) => (
          <div
            key={step}
            className={`h-1.5 rounded-full transition-colors ${
              result.score >= step ? barColors[result.score] : 'bg-[#E6DAC6]'
            }`}
          />
        ))}
      </div>
      <div className="flex flex-wrap items-center justify-between gap-2 text-[11px]">
        <span className={`font-semibold ${labelColors[result.score]}`}>{result.label}</span>
        <div className="flex items-center gap-2 text-[#6B5848]">
          <RuleChip ok={result.rules.minLength} label="≥8 ký tự" />
          <RuleChip ok={result.rules.hasUpper} label="Hoa" />
          <RuleChip ok={result.rules.hasLower} label="Thường" />
          <RuleChip ok={result.rules.hasDigit} label="Số" />
        </div>
      </div>
    </div>
  )
}

function RuleChip({ ok, label }: { ok: boolean; label: string }) {
  return (
    <span className={`inline-flex items-center gap-0.5 ${ok ? 'text-[#3F6212] font-semibold' : ''}`}>
      {ok && <Check className="w-3 h-3" aria-hidden={true} />}
      {label}
    </span>
  )
}

export function GoogleContinueButton({
  onClick,
  loading = false,
}: {
  onClick: () => void
  loading?: boolean
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={loading}
      className="w-full inline-flex items-center justify-center gap-2.5 px-4 py-2.5 rounded-lg bg-[#FFFDF8] hover:bg-[#FAF5EB] text-[#2C1E16] border border-[#CBB697] text-sm font-medium shadow-xs transition-colors cursor-pointer disabled:opacity-60 disabled:cursor-not-allowed"
    >
      {loading ? (
        <Loader2 className="w-4 h-4 animate-spin text-[#6B5848]" aria-hidden={true} />
      ) : (
        <svg className="w-4 h-4 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
          <path
            fill="#4285F4"
            d="M23.745 12.27c0-.7-.06-1.4-.19-2.07H12v4.51h6.6c-.29 1.52-1.14 2.82-2.4 3.68v3.05h3.88c2.27-2.09 3.665-5.17 3.665-9.17Z"
          />
          <path
            fill="#34A853"
            d="M12 24c3.24 0 5.95-1.08 7.93-2.91l-3.88-3.05c-1.08.72-2.45 1.16-4.05 1.16-3.12 0-5.77-2.11-6.72-4.96H1.29v3.14C3.26 21.3 7.31 24 12 24Z"
          />
          <path
            fill="#FBBC05"
            d="M5.28 14.24c-.24-.72-.38-1.49-.38-2.24s.14-1.52.38-2.24V6.62H1.29C.47 8.24 0 10.06 0 12s.47 3.76 1.29 5.38l3.99-3.14Z"
          />
          <path
            fill="#EA4335"
            d="M12 4.75c1.77 0 3.35.61 4.6 1.8l3.42-3.42C17.95 1.19 15.24 0 12 0 7.31 0 3.26 2.7 1.29 6.62l3.99 3.14c.95-2.85 3.6-4.96 6.72-4.96Z"
          />
        </svg>
      )}
      <span>Tiếp tục với Google</span>
    </button>
  )
}

export function AuthSubmitButton({
  loading,
  idleLabel,
  loadingLabel,
  disabled,
}: {
  loading: boolean
  idleLabel: string
  loadingLabel: string
  disabled?: boolean
}) {
  return (
    <WoodyButton
      type="submit"
      variant="primary"
      size="lg"
      className="w-full"
      disabled={loading || disabled}
    >
      {loading && <Loader2 className="w-4 h-4 animate-spin" aria-hidden={true} />}
      <span>{loading ? loadingLabel : idleLabel}</span>
    </WoodyButton>
  )
}
