import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router'

export function NotFound() {
  return (
    <article className="page" aria-labelledby="page-title">
      <header className="page-head">
        <p className="page-route">
          <span className="page-route-main">STAR://ERROR</span>
          <span aria-hidden="true"> /// </span>
          <span className="page-route-sub">SIGNAL LOST</span>
        </p>
        <h1 id="page-title" className="page-title">
          404
          <span className="page-cursor" aria-hidden="true" />
        </h1>
        <p className="page-lead">This route does not exist on the local terminal. The link may be old, or the address may have a typo.</p>
      </header>
      <div className="page-back">
        <Link to="/" className="page-back-link">
          <ArrowLeft size={14} aria-hidden="true" /> BACK TO TERMINAL
        </Link>
        <span className="page-back-hint" aria-hidden="true">
          PRESS ESC
        </span>
      </div>
    </article>
  )
}
