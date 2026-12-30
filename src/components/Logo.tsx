import { brand } from '../data/content'
import { cx } from '../hooks/cx'

type Props = {
  className?: string
  /** Decorative logos (next to a text label) are hidden from screen readers. */
  decorative?: boolean
  eager?: boolean
}

/**
 * The official STAR COMMUNICATIONS logo.
 * Always the original artwork as one image, never redrawn. Aspect ratio is
 * kept with object-fit: contain; the near-black artwork sits on a dark plate.
 */
export function Logo({ className, decorative = false, eager = false }: Props) {
  return (
    <img
      src={brand.logo}
      alt={decorative ? '' : `${brand.name} logo`}
      aria-hidden={decorative || undefined}
      width={1024}
      height={1024}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
      draggable={false}
      className={cx('star-logo', className)}
    />
  )
}
