<#
.SYNOPSIS
  Mint a valid local HS256 JWT for the vecv-snop API.

.DESCRIPTION
  The application is a pure OAuth2 resource server: it VALIDATES bearer tokens
  but never issues them. This script signs one out-of-band with the same
  key the app decodes with (app.auth.jwt-secret), so local demos (Postman,
  curl, frontend) can authenticate.

  Claims produced:
    sub               user id
    name              display name
    dealer_member_id  dealer identity used for authorization (must match the
                      {dealerId} path segment you call)
    roles             granted as ROLE_* (default: ROLE_DEALER)
    iat / exp         issued-at / expiry (seconds since epoch, UTC)

.EXAMPLE
  .\jwt-token.ps1
  .\jwt-token.ps1 -DealerId D-DLR-KHANNA
  .\jwt-token.ps1 -TtlMinutes 5 -Quiet

  # use it:
  curl http://localhost:8080/dealers/D-DLR-SHARMA/cycles/RUN-AUG-DOM/summary -H "Authorization: Bearer <token>"
#>
[CmdletBinding()]
param(
    # must equal the {dealerId} path segment you are calling
    [string]$DealerId = "D-DLR-SHARMA",
    [string]$Sub      = "U-D-GG",
    [string]$Name     = "Gaurav G",
    [string]$Roles    = "DEALER",
    # app.auth.jwt-secret (env wins, same fallback as application.yml)
    [string]$SecretB64 = $(if ($env:JWT_SECRET) { $env:JWT_SECRET } else { "dmVjdi1zbm9wLWRlbW8tc2lnbmluZy1rZXktMzItYnl0ZXMhIQ==" }),
    [int]$TtlMinutes   = 60,
    # print only the token (no header/example lines)
    [switch]$Quiet
)

$ErrorActionPreference = "Stop"

# decode the same way SecurityConfig.jwtDecoder does: base64, else raw UTF-8
try   { $key = [Convert]::FromBase64String($SecretB64.Trim()) }
catch { $key = [Text.Encoding]::UTF8.GetBytes($SecretB64) }

function ConvertTo-Base64Url([byte[]]$bytes) {
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

$now  = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$exp  = $now + ($TtlMinutes * 60)

$header = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes('{"alg":"HS256","typ":"JWT"}'))
# escape backslashes/quotes in free-text claims
function Escape([string]$s) { $s.Replace('\', '\\').Replace('"', '\"') }
$payloadJson = '{"sub":"' + (Escape $Sub) + '","name":"' + (Escape $Name) +
    '","dealer_member_id":"' + (Escape $DealerId) + '","roles":["' + (Escape $Roles) +
    '"],"iat":' + $now + ',"exp":' + $exp + '}'
$payload = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes($payloadJson))

$hmac = New-Object System.Security.Cryptography.HMACSHA256
$hmac.Key = $key
$signature = ConvertTo-Base64Url ($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes("$header.$payload")))
$hmac.Dispose()

$token = "$header.$payload.$signature"

if ($Quiet) { Write-Output $token; exit 0 }

$expiresLocal = [DateTimeOffset]::FromUnixTimeSeconds($exp).ToLocalTime()
Write-Output "Bearer token (HS256, expires $expiresLocal, dealer=$DealerId, roles=$Roles):"
Write-Output ""
Write-Output $token
Write-Output ""
Write-Output "Example:"
Write-Output "  curl http://localhost:8080/dealers/$DealerId/cycles/RUN-AUG-DOM/summary ``"
Write-Output "    -H `"Authorization: Bearer $token`""
