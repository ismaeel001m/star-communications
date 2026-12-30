import { Hono } from 'hono'

// The Worker in front of the static site. It only answers a health check and
// hands everything else to the built SPA assets. No accounts, no database,
// no message relay.
type Env = {
  ASSETS: Fetcher
}

const app = new Hono<{ Bindings: Env }>()

app.get('/api/health', (c) => c.json({ ok: true, service: 'star-communications-site' }))

app.all('/api/*', (c) => c.json({ error: 'Not found' }, 404))

app.all('*', (c) => c.env.ASSETS.fetch(c.req.raw))

export default app
