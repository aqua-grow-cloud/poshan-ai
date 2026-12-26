import { qrModules } from './qr'
import { workText } from './words'

const QUIET_ZONE = 4

/** A code for the camera or a hand scanner. Always black on white, also in the dark theme. */
export function QrCode({ value, className = 'size-24' }: { value: string; className?: string }) {
  const modules = qrModules(value)
  const size = modules.length + QUIET_ZONE * 2
  const dark = modules
    .flatMap((row, y) => row.map((isDark, x) => (isDark ? `M${x + QUIET_ZONE} ${y + QUIET_ZONE}h1v1h-1z` : '')))
    .join('')
  return (
    <svg role="img" aria-label={workText.code(value)} viewBox={`0 0 ${size} ${size}`} className={className}>
      <rect width={size} height={size} fill="#fff" />
      <path d={dark} fill="#000" shapeRendering="crispEdges" />
    </svg>
  )
}
