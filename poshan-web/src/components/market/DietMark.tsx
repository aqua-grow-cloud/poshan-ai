import type { Diet } from '@/components/words/words'
import { dietMark } from './food'
import { useMarket } from './useFormats'

const GREEN = '#0a7d2c'
const BROWN = '#8b4513'

type DietMarkProps = { diets: readonly Diet[]; market?: string; className?: string }

/**
 * The mark every meal carries where the country asks for it: a green dot for vegetarian food, a brown triangle for all
 * other. Its proportions keep to India's smallest sizes on every label of at least 6 mm. Always on white.
 */
export function DietMark({ diets, market, className = 'size-4' }: DietMarkProps) {
  const mark = dietMark(useMarket(market), diets)
  if (!mark) {
    return null
  }
  const vegetarian = diets.includes('VEGETARIAN')
  const color = vegetarian ? GREEN : BROWN
  return (
    <svg role="img" aria-label={mark} viewBox="0 0 24 24" className={`inline-block shrink-0 ${className}`}>
      <rect x="1" y="1" width="22" height="22" fill="#fff" stroke={color} strokeWidth="2" />
      {vegetarian ? <circle cx="12" cy="12" r="6" fill={color} /> : <path d="M12 5.5 19 17.6H5Z" fill={color} />}
    </svg>
  )
}
