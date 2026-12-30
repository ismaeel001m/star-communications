import { brand } from '../data/content'
import { cx } from '../hooks/cx'
import { Logo } from './Logo'

/** The official logo on a dark plate, with a soft phosphor glow. */
export function BrandMark({ className, decorative = true }: { className?: string; decorative?: boolean }) {
  return (
    <span className={cx('brand-mark', className)}>
      <Logo decorative={decorative} className="brand-mark-img" />
      {decorative && <span className="sr-only">{brand.name}</span>}
    </span>
  )
}
