# Security — vecv-snop-api

## Model

**Stateless OAuth2 Resource Server with HS256 JWT bearer tokens, plus a first-party login endpoint.** The API validates tokens on every request and **issues** short-lived tokens (10 min, `app.auth.token-ttl-minutes`) via **`POST /login`** (username + BCrypt password against `app_user`). The PowerShell helper (`jwt-token.ps1`) still mints out-of-band demo tokens with any TTL.

There is **no** session, no cookies, no CSRF protection (disabled), no refresh tokens, no introspection endpoint, no JWK rotation (single symmetric secret), and **no rate limiting / lockout on `/login`**.

---

## Configuration (`SecurityConfig`)

- `@EnableWebSecurity` + `@EnableMethodSecurity` (method security available but **no `@PreAuthorize` annotations are used** — authorization is done in service code).
- `SessionCreationPolicy.STATELESS`.
- CSRF disabled.
- Filter chain:
  - **PermitAll:** `/login`, `/actuator/health`, `/actuator/info`, `/error`.
  - **Any other request:** authenticated (JWT).
- `PasswordEncoder` bean: `BCryptPasswordEncoder` (used by `TokenService`).
- Custom `AuthenticationEntryPoint` (401) and `AccessDeniedHandler` (403) write a JSON `ApiError`-shaped body:
  ```json
  { "errorCode": "ERR_UNAUTHENTICATED"|"ERR_FORBIDDEN",
    "category": "AUTHENTICATION"|"AUTHORIZATION",
    "retryable": false,
    "message": "...",
    "requestId": "<uuid>" }
  ```
  with header `X-Request-Id`.

### JWT decoding

`JwtDecoder` bean: `NimbusJwtDecoder` with `SecretKeySpec(HmacSHA256)` from `app.auth.jwt-secret` (key bytes from shared `config/JwtSecretKey`):
- If the secret parses as Base64 → decoded bytes; else raw UTF-8 bytes.
- Default secret (demo): `dmVjdi1zbm9wLWRlbW8tc2lnbmluZy1rZXktMzItYnl0ZXMhIQ==` → `vev-snop-demo-signing-key-32-bytes!!`.
- **No audience/issuer/expiry customization** — standard `exp`/`iat` validation by Nimbus applies (60s default clock skew).

### Authorities mapping

`JwtAuthenticationConverter` reads the `roles` claim:
- Collection claim → each value prefixed `ROLE_` if not already → `SimpleGrantedAuthority`.
- Missing/non-collection → fallback single authority **`ROLE_DEALER`**.

---

## Login (`POST /login`) — token issuance

The only permitAll business endpoint. Body `{username, password}`; `username` = `app_user.user_id`.

1. Look up `AppUser` by user id; reject (401 `ERR_INVALID_CREDENTIALS`, identical for every failure mode — unknown user, wrong password, `is_active=false`, null `password_hash`) unless BCrypt `password_hash` matches.
2. Build claims: `sub`, `name`, `roles` = role **codes** via `user_role` (role id) → `role.code` (e.g. `R-DLR` → `DEALER`; fallback `["DEALER"]` when none).
3. `dealer_member_id` claim is set **only** when the id parsed from `app_user.anchor_member_scope` (text before `" ("`) resolves to a `DimensionMember` with level `LVL-DOM-DEAL`. Admins/CSMs/planners therefore keep a **null** dealer claim (required for the admin bypass below).
4. Sign HS256 with the same secret (`TokenService` + `config/JwtSecretKey`); `exp = iat + app.auth.token-ttl-minutes` (default 10, backend-only — never accepted from the request).

Demo credentials (seeded by `db/auth-seed.sql`, BCrypt; plaintext documented in README): `U-D-GG`/`Demo@222`, `U-D-DL`/`Demo@333`, `U-D-PN`/`Demo@444`, `U-ADM`/`Demo@111`, … (17 users, full table in README).

---

## Authorization rules (application level)

### 1. Dealer scope (primary rule) — `IdentityService.authorize(jwt, dealerId)`

Called by **every** business endpoint before logic:

| Condition | Result |
|---|---|
| JWT claim `dealer_member_id` == path `{dealerId}` | ✅ allowed |
| Claim absent **AND** `roles` contains `SNOP_ADMIN` or `ADMIN` | ✅ allowed (cross-dealer admin) |
| Otherwise | ❌ 403 `ERR_DEALER_SCOPE` ("token is bound to dealer X and cannot act on dealer Y") |

Notes:
- Dealer tokens can never touch another dealer's data.
- Admins must omit the dealer claim (a claim mismatch fails even for admins — the admin bypass only applies when the claim is null).
- `CurrentUser` endpoint (`/users/me`) does not call authorize — any authenticated user can read their own profile.

### 2. Task/step scoping

`CycleContextService.resolve` requires a `workflow_task` with `task_scope_level = "Dealer"` and `scope_dim1_member = dealerId` for the cycle — a dealer cannot operate on cycles where they have no task (404 `ERR_TASK_NOT_FOUND`). Inactive dealers → 404 `ERR_DEALER_INACTIVE`.

### 3. Temporal / state guards

Writes additionally require: run OPEN, task OPEN, now ≤ cutoff end-of-day (Asia/Kolkata), bucket editable & unlocked (see Services.md). These are business guards, not authn/authz.

### 4. Role catalog (seed only, not enforced at runtime)

`role` table: DEALER, CSM, RSM, VH, ISO, PPC, ADMIN with `role_permission` rows (ENTER/VIEW/APPROVE/ADMIN × measure). The JWT `roles` claim carries role names (e.g. `DEALER`), and `role_permission` is **not consulted** by the API today — a future RBAC phase would join these.

---

## JWT claims contract

| Claim | Type | Meaning |
|---|---|---|
| `sub` | string | User id (e.g. `U-D-GG`) → `CurrentUser.userId` |
| `name` | string | Display name |
| `dealer_member_id` | string | Dealer `dimension_member.member_id` (e.g. `D-DLR-SHARMA`) — **the authorization binding**; absent for admin/CSM tokens |
| `roles` | array[string] | Role **codes** (e.g. `DEALER`) → `ROLE_*` authorities (default ROLE_DEALER) |
| `iat`, `exp` | number | Standard times (seconds); `POST /login` tokens expire after `app.auth.token-ttl-minutes` (10) |

Example token mint: `POST /login {"username":"U-D-GG","password":"Demo@222"}` or `jwt-token.ps1 -DealerId D-DLR-KHANNA` (defaults: sub U-D-GG, roles DEALER, TTL 60 min, secret from env or repo default).

---

## Threat-model notes / gaps for AI

- **Symmetric shared secret in repo** — rotate via `JWT_SECRET` env; consider switching to RS256/JWKS for production.
- **`POST /login` is public and unthrottled** — no rate limiting/lockout (brute-force exposure) and demo usernames/passwords are committed in `auth-seed.sql`/README. Acceptable for demo/internal; add throttling + real credentials (or an external IdP) before production exposure.
- **No per-endpoint role checks** — any authenticated dealer (or admin) can hit any dealer-scoped route; fine-grained step/measure permissions live in DB but are unused.
- **No rate limiting, no CORS configuration** (default same-origin; a browser frontend on another origin would need a `CorsRegistry` addition).
- **`app.auth.dealer-header` (X-Dealer-Id)** is configured but **unused** — header-based dealer impersonation is not possible in the current code path.
- Idempotency keys are client-supplied and only stored in memory — replay across restart possible.
- All error bodies avoid leaking stack traces (generic `ERR_INTERNAL` for unexpected exceptions; logged server-side only).
