# app-on-tap

Home service that builds a small Android app on request.

- Order server: `powershell -File scripts\order-server.ps1` on port 8770
- Build order app: `powershell -File scripts\build-order-app.ps1`
- Check: start the order server and confirm it listens; do not call the model unless the task needs a real order
- Secrets stay in `.env`. Do not commit the keystore or passwords
