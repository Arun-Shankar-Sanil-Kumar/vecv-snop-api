### Boring-tech allow-list

Enforced on package.json writes by deps-guard.ts. Each project gets a few
innovation tokens — adding anything here spends one. Add a package only with
a one-line reason, after checking maintenance, security, license, and runtime
support. Exact version pins required (no ^ ~ * x ranges, no `latest`/`next`).

#### Allowed packages
- typescript
- better-sqlite3
- zod
- pino
- vitest
- express
- dotenv
- react — UI runtime required by the researched react-three-fiber stack (DECISIONS.md "Browser 3D stack"); MIT, actively maintained.
- react-dom — react's web renderer; same evidence line.
- three — WebGL renderer; research note "Web Bridge…" (mature, MIT, ROS-ecosystem standard).
- @react-three/fiber — React renderer for three; DECISIONS.md browser-3D-stack pick; MIT.
- @foxglove/ws-protocol — official Foxglove WS client; speaks the verified foxglove.sdk.v1 subprotocol (RC9 note).
- urdf-loader — NASA JPL open-source URDF→three loader; research note "Web Bridge…".
- vite — dev server + build tool for web/; tooling-only, no runtime footprint; MIT.
- @vitejs/plugin-react — vite's React JSX/fast-refresh plugin; tooling-only.
- @types/react — TS declarations for react (dev-only).
- @types/react-dom — TS declarations for react-dom (dev-only).
- @types/three — TS declarations for three (dev-only; used only if the pinned three lacks bundled declarations — coder checks at install).
- @foxglove/rosmsg2-serialization — official Foxglove ROS2 CDR MessageReader; subscribe-side decode for the bridge's cdr-only channels (notes/memory/task002-cdr-encoding-discovery); MIT, same vendor as @foxglove/ws-protocol.
- @foxglove/message-definition — official Foxglove .msg parser (ros2 mode); turns the channel's advertised schema text into the definitions MessageReader needs; MIT, same evidence line.
- @foxglove/rosmsg — official Foxglove .msg text parser exporting parse(str, {ros2:true}) — the parser the plan attributed to message-definition actually lives here (message-definition 0.5.0 is types-only); same vendor/evidence line, MIT.

#### Rules of use
- Solve it with the existing stack first.
- Pin exact versions. Reproducibility over convenience.
- Deprecate before delete; additive changes by default.
- Removing a package is free and encouraged. Every dependency is a liability.
