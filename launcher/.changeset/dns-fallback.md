---
default: patch
---

# Downloads work on networks with broken DNS

If your DNS server can't look up Mojang's download servers, the launcher now retries the lookup over HTTPS through Cloudflare and Google. This fixes the "Some files could not be downloaded" error for many users behind unreliable or filtering resolvers.
